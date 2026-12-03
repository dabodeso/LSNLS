package com.lsnls.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Escribe un fichero de actividad por usuario ({username}.log) con peticiones API,
 * respuestas resumidas y errores. No registra contraseñas ni tokens en claro.
 */
@Slf4j
@Service
public class UserActivityLogService {

    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS");
    private static final Pattern SENSITIVE_JSON = Pattern.compile(
            "(?i)(\"(?:password|passwordActual|passwordNueva|passwordNueva2|passwordConfirm|"
                    + "currentPassword|newPassword|token|accessToken|refreshToken|secret|"
                    + "authorization|jwt)\"\\s*:\\s*)(\"(?:\\\\.|[^\"\\\\])*\"|[^,}\\]]+)"
    );
    private static final Pattern SENSITIVE_QUERY = Pattern.compile(
            "(?i)([?&])(password|token|access_token|refresh_token|secret|authorization)=([^&]*)"
    );
    private static final Pattern UNSAFE_FILENAME = Pattern.compile("[^a-zA-Z0-9._-]+");

    @Value("${app.user-activity-log.enabled:true}")
    private boolean enabled;

    @Value("${app.user-activity-log.directory:logs/users}")
    private String directory;

    @Value("${app.user-activity-log.max-body-chars:500}")
    private int maxBodyChars;

    private Path logDir;

    @PostConstruct
    void init() {
        if (!enabled) {
            log.info("Log de actividad por usuario desactivado");
            return;
        }
        try {
            logDir = Paths.get(directory).toAbsolutePath().normalize();
            Files.createDirectories(logDir);
            log.info("Log de actividad por usuario en: {}", logDir);
        } catch (IOException e) {
            log.error("No se pudo crear el directorio de logs de usuario {}: {}", directory, e.getMessage());
            enabled = false;
        }
    }

    public boolean isEnabled() {
        return enabled && logDir != null;
    }

    public void append(String username, String method, String pathWithQuery, int status,
                       long durationMs, String responseSummary, String errorMessage) {
        if (!isEnabled() || username == null || username.isBlank()) {
            return;
        }

        String safeUser = sanitizeUsername(username);
        String line = String.format(Locale.ROOT,
                "%s | %s %s | status=%d | duration=%dms%s%s%n",
                LocalDateTime.now().format(TS),
                method,
                redactSensitive(pathWithQuery),
                status,
                durationMs,
                errorMessage != null && !errorMessage.isBlank()
                        ? " | error=" + truncate(redactSensitive(errorMessage), maxBodyChars)
                        : "",
                responseSummary != null && !responseSummary.isBlank()
                        ? " | response=" + truncate(redactSensitive(responseSummary), maxBodyChars)
                        : ""
        );

        Path file = resolveUserFile(safeUser);
        if (file == null) {
            return;
        }

        try {
            Files.writeString(file, line, StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            log.warn("No se pudo escribir log de actividad para {}: {}", safeUser, e.getMessage());
        }
    }

    public String summarizeBody(byte[] body, String contentType) {
        if (body == null || body.length == 0) {
            return "";
        }
        if (contentType != null) {
            String ct = contentType.toLowerCase(Locale.ROOT);
            if (!(ct.contains("json") || ct.contains("text") || ct.contains("xml") || ct.contains("javascript"))) {
                return "[binario " + body.length + " bytes, type=" + contentType + "]";
            }
        }
        String text = new String(body, StandardCharsets.UTF_8).replaceAll("\\s+", " ").trim();
        return truncate(redactSensitive(text), maxBodyChars);
    }

    public String redactSensitive(String input) {
        if (input == null || input.isEmpty()) {
            return input;
        }
        String redacted = SENSITIVE_JSON.matcher(input).replaceAll("$1\"***\"");
        Matcher q = SENSITIVE_QUERY.matcher(redacted);
        StringBuffer sb = new StringBuffer();
        while (q.find()) {
            q.appendReplacement(sb, Matcher.quoteReplacement(q.group(1) + q.group(2) + "=***"));
        }
        q.appendTail(sb);
        return sb.toString();
    }

    String sanitizeUsername(String username) {
        String cleaned = UNSAFE_FILENAME.matcher(username.trim()).replaceAll("_")
                .replace("..", "_");
        while (cleaned.contains("..")) {
            cleaned = cleaned.replace("..", "_");
        }
        if (cleaned.isBlank() || cleaned.equals(".") || cleaned.equals("..")) {
            return "unknown";
        }
        return cleaned;
    }

    private Path resolveUserFile(String safeUser) {
        Path file = logDir.resolve(safeUser + ".log").normalize();
        if (!file.startsWith(logDir)) {
            log.warn("Intento de path traversal en log de usuario: {}", safeUser);
            return null;
        }
        return file;
    }

    private String truncate(String value, int max) {
        if (value == null) {
            return "";
        }
        if (value.length() <= max) {
            return value;
        }
        return value.substring(0, Math.max(0, max)) + "...";
    }
}
