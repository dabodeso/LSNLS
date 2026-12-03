package com.lsnls.config;

import com.lsnls.service.UserActivityLogService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserActivityLogFilterTest {

    @Mock
    private UserActivityLogService userActivityLogService;

    private UserActivityLogFilter filter;

    @BeforeEach
    void setUp() {
        filter = new UserActivityLogFilter(userActivityLogService);
        SecurityContextHolder.clearContext();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void apiAutenticada_registraActividad() throws Exception {
        when(userActivityLogService.isEnabled()).thenReturn(true);
        when(userActivityLogService.summarizeBody(org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any())).thenReturn("{\"ok\":true}");

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("maria", null, Collections.emptyList()));

        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/preguntas");
        req.setServletPath("/api/preguntas");
        req.setQueryString("page=1");
        MockHttpServletResponse res = new MockHttpServletResponse();
        res.setStatus(200);
        res.setContentType("application/json");

        filter.doFilter(req, res, new MockFilterChain());

        ArgumentCaptor<String> pathCaptor = ArgumentCaptor.forClass(String.class);
        verify(userActivityLogService).append(
                eq("maria"),
                eq("GET"),
                pathCaptor.capture(),
                eq(200),
                anyLong(),
                eq("{\"ok\":true}"),
                isNull()
        );
        assertTrue(pathCaptor.getValue().startsWith("/api/preguntas"));
    }

    @Test
    void loginPublico_noRegistra() throws Exception {
        when(userActivityLogService.isEnabled()).thenReturn(true);

        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/auth/login");
        req.setServletPath("/api/auth/login");
        MockHttpServletResponse res = new MockHttpServletResponse();

        filter.doFilter(req, res, new MockFilterChain());

        verify(userActivityLogService, never()).append(
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(),
                anyInt(),
                anyLong(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    void syncPolling_noRegistra() throws Exception {
        when(userActivityLogService.isEnabled()).thenReturn(true);
        authenticateAs("maria");

        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/sync/visible-changes");
        req.setServletPath("/api/sync/visible-changes");
        MockHttpServletResponse res = new MockHttpServletResponse();

        filter.doFilter(req, res, new MockFilterChain());

        verifyNeverAppend();
    }

    @Test
    void editLockRenew_noRegistra() throws Exception {
        when(userActivityLogService.isEnabled()).thenReturn(true);
        authenticateAs("maria");

        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/edit-locks/renew");
        req.setServletPath("/api/edit-locks/renew");
        MockHttpServletResponse res = new MockHttpServletResponse();

        filter.doFilter(req, res, new MockFilterChain());

        verifyNeverAppend();
    }

    @Test
    void editLockAcquire_siRegistra() throws Exception {
        when(userActivityLogService.isEnabled()).thenReturn(true);
        when(userActivityLogService.summarizeBody(org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any())).thenReturn("{\"ok\":true}");
        authenticateAs("maria");

        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/edit-locks/acquire");
        req.setServletPath("/api/edit-locks/acquire");
        req.setContentType("application/json");
        MockHttpServletResponse res = new MockHttpServletResponse();
        res.setStatus(200);
        res.setContentType("application/json");

        filter.doFilter(req, res, new MockFilterChain());

        verify(userActivityLogService).append(
                eq("maria"),
                eq("POST"),
                org.mockito.ArgumentMatchers.contains("/api/edit-locks/acquire"),
                eq(200),
                anyLong(),
                eq("{\"ok\":true}"),
                isNull()
        );
    }

    @Test
    void options_noRegistra() throws Exception {
        when(userActivityLogService.isEnabled()).thenReturn(true);

        MockHttpServletRequest req = new MockHttpServletRequest("OPTIONS", "/api/preguntas");
        req.setServletPath("/api/preguntas");
        MockHttpServletResponse res = new MockHttpServletResponse();

        filter.doFilter(req, res, new MockFilterChain());

        verifyNeverAppend();
    }

    @Test
    void sinAutenticacion_noRegistra() throws Exception {
        when(userActivityLogService.isEnabled()).thenReturn(true);

        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/preguntas");
        req.setServletPath("/api/preguntas");
        MockHttpServletResponse res = new MockHttpServletResponse();

        filter.doFilter(req, res, new MockFilterChain());

        verify(userActivityLogService, never()).append(
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(),
                anyInt(),
                anyLong(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any());
        assertEquals(200, res.getStatus());
    }

    @Test
    void multipartFoto_registraSinLeerBody() throws Exception {
        when(userActivityLogService.isEnabled()).thenReturn(true);
        when(userActivityLogService.summarizeBody(org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any())).thenReturn("{\"url\":\"x.jpg\"}");

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("maria", null, Collections.emptyList()));

        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/concursantes/1243/foto");
        req.setServletPath("/api/concursantes/1243/foto");
        req.setContentType("multipart/form-data; boundary=----WebKitFormBoundary");
        MockHttpServletResponse res = new MockHttpServletResponse();
        res.setStatus(200);
        res.setContentType("application/json");

        filter.doFilter(req, res, new MockFilterChain());

        ArgumentCaptor<String> pathCaptor = ArgumentCaptor.forClass(String.class);
        verify(userActivityLogService).append(
                eq("maria"),
                eq("POST"),
                pathCaptor.capture(),
                eq(200),
                anyLong(),
                eq("{\"url\":\"x.jpg\"}"),
                isNull()
        );
        assertTrue(pathCaptor.getValue().contains("/api/concursantes/1243/foto"));
        assertTrue(pathCaptor.getValue().contains("body=[multipart]"));
        // No debe intentar resumir el body de la request multipart
        verify(userActivityLogService, org.mockito.Mockito.atMostOnce())
                .summarizeBody(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void rutaFotoSinContentType_seTrataComoUpload() {
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/concursantes/1/foto");
        req.setServletPath("/api/concursantes/1/foto");
        assertTrue(UserActivityLogFilter.isMultipartOrFileUpload(req));
    }

    @Test
    void jsonApi_noEsMultipart() {
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/concursantes");
        req.setServletPath("/api/concursantes");
        req.setContentType("application/json");
        assertTrue(!UserActivityLogFilter.isMultipartOrFileUpload(req));
    }

    private void authenticateAs(String username) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(username, null, Collections.emptyList()));
    }

    private void verifyNeverAppend() {
        verify(userActivityLogService, never()).append(
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(),
                anyInt(),
                anyLong(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any());
    }
}
