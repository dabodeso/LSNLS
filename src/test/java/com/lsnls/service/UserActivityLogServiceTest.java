package com.lsnls.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UserActivityLogServiceTest {

    @TempDir
    Path tempDir;

    private UserActivityLogService service;

    @BeforeEach
    void setUp() {
        service = new UserActivityLogService();
        ReflectionTestUtils.setField(service, "enabled", true);
        ReflectionTestUtils.setField(service, "directory", tempDir.toString());
        ReflectionTestUtils.setField(service, "maxBodyChars", 200);
        service.init();
    }

    @Test
    void append_creaFicheroPorUsuarioConResumen() throws Exception {
        service.append("admin", "GET", "/api/preguntas?page=0", 200, 12L,
                "{\"content\":[]}", null);

        Path logFile = tempDir.resolve("admin.log");
        assertTrue(Files.exists(logFile));
        String content = Files.readString(logFile, StandardCharsets.UTF_8);
        assertTrue(content.contains("GET /api/preguntas?page=0"));
        assertTrue(content.contains("status=200"));
        assertTrue(content.contains("response={\"content\":[]}"));
    }

    @Test
    void redactSensitive_ocultaPasswordYToken() {
        String json = "{\"password\":\"secreto\",\"token\":\"abc.def\",\"ok\":true}";
        String redacted = service.redactSensitive(json);
        assertFalse(redacted.contains("secreto"));
        assertFalse(redacted.contains("abc.def"));
        assertTrue(redacted.contains("\"***\""));
        assertTrue(redacted.contains("\"ok\":true"));
    }

    @Test
    void sanitizeUsername_evitaPathTraversal() {
        String safe = service.sanitizeUsername("../etc/passwd");
        assertFalse(safe.contains("/"));
        assertFalse(safe.contains(".."));
    }
}
