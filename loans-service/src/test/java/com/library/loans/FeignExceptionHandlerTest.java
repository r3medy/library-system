package com.library.loans;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import com.library.loans.client.FeignExceptionHandler;
import com.library.shared.ApiResponse;
import feign.FeignException;
import feign.Request;
import feign.Response;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FeignExceptionHandlerTest {

    private final FeignExceptionHandler handler = new FeignExceptionHandler();

    @Test
    void handle_404DownstreamApiResponse_preservesMessageAndSchema() {
        String body = JsonMapper.shared().writeValueAsString(ApiResponse.fail(404, "Member not found: 99"));
        FeignException ex = feignException(404, body);

        ResponseEntity<ApiResponse<Object>> response = handler.handle(ex);

        assertEquals(404, response.getStatusCode().value());
        assertEquals(404, response.getBody().statusCode());
        assertEquals("Member not found: 99", response.getBody().message());
        assertEquals(Map.of(), response.getBody().data());
        assertEquals(Map.of(), response.getBody().error());
    }

    @Test
    void handle_500Downstream_mapsTo503() {
        FeignException ex = feignException(500, "server error");

        ResponseEntity<ApiResponse<Object>> response = handler.handle(ex);

        assertEquals(503, response.getStatusCode().value());
        assertEquals(503, response.getBody().statusCode());
        assertEquals("Downstream service unavailable", response.getBody().message());
        assertEquals(Map.of(), response.getBody().data());
        assertEquals(Map.of(), response.getBody().error());
    }

    private static FeignException feignException(int status, String body) {
        Request request = Request.create(Request.HttpMethod.GET, "/api/members/99",
                Map.of(), null, StandardCharsets.UTF_8, null);
        Response response = Response.builder()
                .status(status)
                .reason("Error")
                .request(request)
                .headers(Map.of())
                .body(body, StandardCharsets.UTF_8)
                .build();
        return FeignException.errorStatus("MembersClient#getMember(String)", response);
    }
}
