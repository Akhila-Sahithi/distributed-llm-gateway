package com.akhila.llmgateway.requestid;

import static org.junit.jupiter.api.Assertions.*;

import jakarta.servlet.ServletException;
import java.io.IOException;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RequestIdFilterTest {

    private final RequestIdFilter filter = new RequestIdFilter();

    @AfterEach
    void cleanUp() {
        RequestIdContext.clear();
    }

    @Test
    void shouldGenerateRequestIdWhenHeaderIsMissing() throws Exception {
        var request = new MockHttpServletRequest();
        var response = new MockHttpServletResponse();

        filter.doFilter(request, response, (req, res) -> {
            String requestId = RequestIdContext.get();

            assertNotNull(requestId);
            assertDoesNotThrow(() -> UUID.fromString(requestId));
            assertEquals(requestId, response.getHeader("X-Request-ID"));
        });

        assertNull(RequestIdContext.get());
    }

    @Test
    void shouldPreserveValidRequestId() throws Exception {
        String expectedId = UUID.randomUUID().toString();

        var request = new MockHttpServletRequest();
        request.addHeader("X-Request-ID", expectedId);

        var response = new MockHttpServletResponse();

        filter.doFilter(request, response, (req, res) -> assertEquals(expectedId, RequestIdContext.get()));

        assertEquals(expectedId, response.getHeader("X-Request-ID"));
    }

    @Test
    void shouldGenerateNewIdWhenHeaderIsInvalid() throws Exception {
        var request = new MockHttpServletRequest();
        request.addHeader("X-Request-ID", "invalid-id");

        var response = new MockHttpServletResponse();

        filter.doFilter(request, response, (req, res) -> {
            String requestId = RequestIdContext.get();

            assertNotNull(requestId);
            assertNotEquals("invalid-id", requestId);
            assertDoesNotThrow(() -> UUID.fromString(requestId));
        });
    }

    @Test
    void shouldClearRequestIdAfterRequestCompletes() throws Exception {
        var request = new MockHttpServletRequest();
        var response = new MockHttpServletResponse();

        filter.doFilter(request, response, (req, res) -> assertNotNull(RequestIdContext.get()));

        assertNull(RequestIdContext.get());
    }

    @Test
    void shouldClearRequestIdWhenRequestProcessingFails() {
        var request = new MockHttpServletRequest();
        var response = new MockHttpServletResponse();

        assertThrows(ServletException.class, () -> filter.doFilter(request, response, (req, res) -> {
            throw new ServletException("Test failure");
        }));

        assertNull(RequestIdContext.get());
    }
}
