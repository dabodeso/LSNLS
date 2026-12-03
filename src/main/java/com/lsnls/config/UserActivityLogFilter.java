package com.lsnls.config;

import com.lsnls.service.UserActivityLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingRequestWrapper;
import org.springframework.web.util.ContentCachingResponseWrapper;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Locale;
import java.util.Set;

/**
 * Registra llamadas API autenticadas en un fichero por usuario.
 * Debe ejecutarse después del JwtAuthenticationFilter para conocer el username.
 *
 * Importante: no envuelve el body de peticiones multipart. ContentCachingRequestWrapper
 * mantiene abierto el stream y en Windows bloquea los temporales DiskFileItem de Tomcat
 * ("Cannot delete ... upload_....tmp" / "Failed to deleted temporary file used for part").
 */
@Component
@RequiredArgsConstructor
public class UserActivityLogFilter extends OncePerRequestFilter {

    private static final Set<String> SKIP_PREFIXES = Set.of(
            "/css/",
            "/js/",
            "/images/",
            "/uploads/",
            "/.well-known/",
            "/actuator/",
            // Polling de sincronización: muy frecuente y poco útil en el log por usuario
            "/api/sync/"
    );

    private static final Set<String> SKIP_EXACT = Set.of(
            "/",
            "/favicon.ico",
            "/error",
            "/api/auth/login",
            // Renovación periódica del candado de edición (heartbeat)
            "/api/edit-locks/renew"
    );

    private final UserActivityLogService userActivityLogService;

    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
        if (!userActivityLogService.isEnabled()) {
            return true;
        }
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String path = pathOf(request);
        if (!path.startsWith("/api/")) {
            return true;
        }
        if (SKIP_EXACT.contains(path)) {
            return true;
        }
        for (String prefix : SKIP_PREFIXES) {
            if (path.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain
    ) throws ServletException, IOException {
        boolean skipRequestBody = isMultipartOrFileUpload(request);
        HttpServletRequest requestToUse = skipRequestBody
                ? request
                : new ContentCachingRequestWrapper(request, 4096);
        ContentCachingResponseWrapper responseWrapper = new ContentCachingResponseWrapper(response);

        long start = System.currentTimeMillis();
        Exception error = null;
        try {
            filterChain.doFilter(requestToUse, responseWrapper);
        } catch (IOException | ServletException e) {
            error = e;
            throw e;
        } catch (RuntimeException e) {
            error = e;
            throw e;
        } finally {
            try {
                writeLog(requestToUse, responseWrapper, start, error, skipRequestBody);
            } finally {
                responseWrapper.copyBodyToResponse();
            }
        }
    }

    /**
     * Multipart o rutas de subida de fichero: no cachear el body de la request.
     */
    static boolean isMultipartOrFileUpload(HttpServletRequest request) {
        String contentType = request.getContentType();
        if (contentType != null) {
            String normalized = contentType.toLowerCase(Locale.ROOT).trim();
            if (normalized.startsWith(MediaType.MULTIPART_FORM_DATA_VALUE)
                    || normalized.startsWith("multipart/")) {
                return true;
            }
        }
        String path = pathOf(request);
        return path.endsWith("/foto");
    }

    private void writeLog(HttpServletRequest request,
                          ContentCachingResponseWrapper response,
                          long startMs,
                          Exception error,
                          boolean skipRequestBody) {
        String username = currentUsername();
        if (username == null) {
            return;
        }

        String method = request.getMethod();
        String pathWithQuery = buildPathWithQuery(request);
        int status = response.getStatus();
        long duration = System.currentTimeMillis() - startMs;

        String responseSummary = userActivityLogService.summarizeBody(
                response.getContentAsByteArray(),
                response.getContentType()
        );

        String errorMessage = null;
        if (error != null) {
            errorMessage = error.getClass().getSimpleName() + ": " + safeMessage(error);
            if (status < 400) {
                status = 500;
            }
        } else if (status >= 400 && (responseSummary == null || responseSummary.isBlank())) {
            errorMessage = "HTTP " + status;
        }

        // Params clave del body solo en métodos de escritura y de forma resumida/redactada.
        // Nunca leer el body multipart: bloquea temporales en Windows.
        if (isWriteMethod(method)) {
            if (skipRequestBody) {
                pathWithQuery = pathWithQuery + " | body=[multipart]";
            } else if (request instanceof ContentCachingRequestWrapper) {
                ContentCachingRequestWrapper cachingRequest = (ContentCachingRequestWrapper) request;
                String reqBody = userActivityLogService.summarizeBody(
                        cachingRequest.getContentAsByteArray(),
                        cachingRequest.getContentType()
                );
                if (reqBody != null && !reqBody.isBlank()) {
                    pathWithQuery = pathWithQuery + " | body=" + reqBody;
                }
            }
        }

        userActivityLogService.append(username, method, pathWithQuery, status, duration,
                responseSummary, errorMessage);
    }

    private static boolean isWriteMethod(String method) {
        return "POST".equalsIgnoreCase(method)
                || "PUT".equalsIgnoreCase(method)
                || "PATCH".equalsIgnoreCase(method)
                || "DELETE".equalsIgnoreCase(method);
    }

    private static String currentUsername() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            return null;
        }
        String name = auth.getName();
        if (name == null || name.isBlank() || "anonymousUser".equals(name)) {
            return null;
        }
        return name;
    }

    private static String buildPathWithQuery(HttpServletRequest request) {
        String path = pathOf(request);
        String query = request.getQueryString();
        if (query == null || query.isBlank()) {
            return path;
        }
        return path + "?" + query;
    }

    private static String pathOf(HttpServletRequest request) {
        String path = request.getServletPath();
        if (path == null || path.isBlank()) {
            path = request.getRequestURI();
        }
        return path == null ? "" : path;
    }

    private static String safeMessage(Throwable t) {
        String msg = t.getMessage();
        if (msg == null || msg.isBlank()) {
            return "(sin mensaje)";
        }
        // Evitar volcar stacks o JWT sueltos en el mensaje
        return msg.replaceAll("(?i)bearer\\s+[A-Za-z0-9._\\-]+", "Bearer ***");
    }
}
