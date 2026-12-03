package com.library.shared;

import java.util.List;
import java.util.Map;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import jakarta.servlet.RequestDispatcher;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SharedComponentsTest {

    private static final JsonMapper JSON = JsonMapper.shared();

    @Test
    void apiResponse_404FailMatchesSingularSchema() throws Exception {
        ApiResponse<Object> response = ApiResponse.fail(404, "Not found");
        Map<String, Object> map = JSON.readValue(JSON.writeValueAsString(response), new TypeReference<>() {});

        assertEquals(List.of("statusCode", "message", "data", "error"), List.copyOf(map.keySet()));
        assertEquals(404, map.get("statusCode"));
        assertEquals("Not found", map.get("message"));
        assertEquals(Map.of(), map.get("data"));
        assertEquals(Map.of(), map.get("error"));
    }

    @Test
    void apiResponse_okUsesDefaultMessageAndEmptyErrorObject() throws Exception {
        ApiResponse<Map<String, String>> response = ApiResponse.ok(200, Map.of("id", "1"));
        Map<String, Object> map = JSON.readValue(JSON.writeValueAsString(response), new TypeReference<>() {});

        assertEquals(List.of("statusCode", "message", "data", "error"), List.copyOf(map.keySet()));
        assertEquals(200, map.get("statusCode"));
        assertEquals("OK", map.get("message"));
        assertEquals(Map.of("id", "1"), map.get("data"));
        assertEquals(Map.of(), map.get("error"));
    }

    @Test
    void globalExceptionHandler_mapsUnmappedRouteTo404() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();
        NoResourceFoundException ex = new NoResourceFoundException(
                org.springframework.http.HttpMethod.GET, "/api/missing", "/api/missing");

        ResponseEntity<ApiResponse<Object>> response = handler.handleNoRoute(ex);

        assertEquals(404, response.getStatusCode().value());
        assertEquals(404, response.getBody().statusCode());
        assertEquals("Not found", response.getBody().message());
        assertEquals(Map.of(), response.getBody().data());
        assertEquals(Map.of(), response.getBody().error());
    }

    @Test
    void globalErrorController_mapsServletErrorToSingularSchema() {
        GlobalErrorController controller = new GlobalErrorController();
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(RequestDispatcher.ERROR_STATUS_CODE, 404);

        ResponseEntity<ApiResponse<Object>> response = controller.handleError(request);

        assertEquals(404, response.getStatusCode().value());
        assertEquals(404, response.getBody().statusCode());
        assertEquals("Not found", response.getBody().message());
        assertEquals(Map.of(), response.getBody().data());
        assertEquals(Map.of(), response.getBody().error());
    }

    @Test
    void securityConfig_writeErrorUsesSingularSchema() throws Exception {
        SecurityConfig config = new SecurityConfig();
        MockHttpServletResponse response = new MockHttpServletResponse();

        config.writeError(response, 401, "Unauthorized");

        assertEquals(401, response.getStatus());
        Map<String, Object> map = JSON.readValue(response.getContentAsString(), new TypeReference<>() {});
        assertEquals(401, map.get("statusCode"));
        assertEquals("Unauthorized", map.get("message"));
        assertEquals(Map.of(), map.get("data"));
        assertEquals(Map.of(), map.get("error"));
        assertFalse(map.containsKey("status"));
    }

    @Test
    void requestLoggingFilter_logsOnlyRequestAndResponseWithColorsAndTiming() throws Exception {
        Logger logger = (Logger) LoggerFactory.getLogger("HTTP_TRAFFIC");
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);

        try {
            RequestLoggingFilter filter = new RequestLoggingFilter();
            MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/books");
            request.setQueryString("title=clean");
            request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer secret");
            MockHttpServletResponse response = new MockHttpServletResponse();
            MockFilterChain chain = new MockFilterChain() {
                @Override
                public void doFilter(jakarta.servlet.ServletRequest req, jakarta.servlet.ServletResponse res) {
                    ((MockHttpServletResponse) res).setStatus(200);
                }
            };

            filter.doFilter(request, response, chain);

            assertEquals(2, appender.list.size());
            String reqLog = appender.list.get(0).getFormattedMessage();
            String resLog = appender.list.get(1).getFormattedMessage();

            assertTrue(reqLog.contains("\u001B[32m→\u001B[0m GET /api/books?title=clean"));
            assertTrue(resLog.contains("\u001B[31m←\u001B[0m GET /api/books?title=clean "));
            assertTrue(resLog.contains("ms (200)"));
            assertFalse(reqLog.contains("secret"));
            assertFalse(resLog.contains("secret"));
        } finally {
            logger.detachAppender(appender);
        }
    }
}
