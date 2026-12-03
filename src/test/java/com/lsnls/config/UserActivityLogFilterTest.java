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
}
