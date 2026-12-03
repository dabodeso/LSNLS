package com.lsnls.config;

import com.lsnls.service.JwtService;
import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Slf4j
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final UserDetailsService userDetailsService;

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain
    ) throws ServletException, IOException {
        final String path = request.getServletPath();
        final String authHeader = request.getHeader("Authorization");
        // Una sola línea DEBUG por petición; nunca loguear el token/Authorization completo.
        log.debug("JWT filter {} {} authPresent={}", request.getMethod(), path, hasBearer(authHeader));

        // Solo aplicar el filtro a rutas de API
        if (!path.startsWith("/api/")) {
            filterChain.doFilter(request, response);
            return;
        }

        // Si es una ruta pública, permitir sin token
        if ((path.startsWith("/api/auth/") && !path.equals("/api/auth/me") && !path.equals("/api/auth/register")) ||
            isPublicResource(path)) {
            filterChain.doFilter(request, response);
            return;
        }

        // Para páginas HTML protegidas y API endpoints
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            log.warn("Token no proporcionado o inválido para ruta: {}", path);

            // Si es una llamada API (no HTML), responder con 401
            if (!path.endsWith(".html")) {
                response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                response.setContentType("application/json");
                response.getWriter().write("{\"error\":\"Token no proporcionado\"}");
                return;
            }
            // Si es una página HTML, permitir que el auth-guard.js del frontend maneje la redirección
            filterChain.doFilter(request, response);
            return;
        }

        try {
            final String jwt = authHeader.substring(7);
            final String username = jwtService.extractUsername(jwt);

            if (username == null) {
                log.error("No se pudo extraer el username del token (ruta={})", path);
                handleAuthError(response, "Token inválido");
                return;
            }

            if (SecurityContextHolder.getContext().getAuthentication() == null) {
                UserDetails userDetails = this.userDetailsService.loadUserByUsername(username);
                if (!jwtService.isTokenValid(jwt, userDetails)) {
                    log.warn("Token expirado o inválido para usuario: {} (ruta={})", username, path);
                    handleAuthError(response, "Token expirado");
                    return;
                }
                UsernamePasswordAuthenticationToken authToken = new UsernamePasswordAuthenticationToken(
                        userDetails,
                        null,
                        userDetails.getAuthorities()
                );
                authToken.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                SecurityContextHolder.getContext().setAuthentication(authToken);
            }
        } catch (Exception e) {
            log.error("Error al leer el token (ruta={}): {} - {}", path, e.getClass().getSimpleName(), e.getMessage());
            if (!response.isCommitted()) {
                handleAuthError(response, "Token inválido");
            }
            return;
        }

        filterChain.doFilter(request, response);
    }

    private static boolean hasBearer(String authHeader) {
        return authHeader != null && authHeader.startsWith("Bearer ") && authHeader.length() > 7;
    }

    private void handleAuthError(HttpServletResponse response, String message) throws IOException {
        log.warn("Error de autenticación: {}", message);
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json");
        response.getWriter().write("{\"error\":\"Error de autenticación: " + message + "\"}");
    }

    private boolean isPublicResource(String path) {
        return path.equals("/") ||
               path.equals("/index.html") ||
               path.equals("/login.html") ||
               path.equals("/register.html") ||
               path.startsWith("/css/") ||
               path.startsWith("/js/") ||
               path.startsWith("/images/") ||
               path.equals("/favicon.ico") ||
               path.equals("/error");
    }
}
