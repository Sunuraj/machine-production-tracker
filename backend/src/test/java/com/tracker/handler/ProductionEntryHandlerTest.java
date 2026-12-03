package com.tracker.handler;

import com.amazonaws.services.lambda.runtime.events.APIGatewayProxyRequestEvent;
import com.amazonaws.services.lambda.runtime.events.APIGatewayProxyResponseEvent;
import com.fasterxml.jackson.databind.JsonNode;
import com.tracker.config.JsonMapper;
import com.tracker.exception.ConflictException;
import com.tracker.exception.NotFoundException;
import com.tracker.exception.ValidationException;
import com.tracker.model.ProductionEntry;
import com.tracker.server.LocalLambdaContext;
import com.tracker.service.ProductionEntryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProductionEntryHandlerTest {

    @Mock
    private ProductionEntryService service;

    private ProductionEntryHandler handler;
    private LocalLambdaContext context;

    @BeforeEach
    void setUp() {
        handler = new ProductionEntryHandler(service);
        context = new LocalLambdaContext("test-request-id");
    }

    @Test
    void postEntries_returns201WithCreatedEntry() throws Exception {
        ProductionEntry created = new ProductionEntry("uuid-1", "IMM-01", "2026-12-03", 10, 500, 12);
        when(service.createEntry(any())).thenReturn(created);

        APIGatewayProxyRequestEvent event = new APIGatewayProxyRequestEvent()
                .withHttpMethod("POST")
                .withPath("/entries")
                .withBody("{\"machineId\":\"IMM-01\",\"shiftDate\":\"2026-12-03\",\"hour\":10,\"producedQty\":500,\"rejectedQty\":12}");

        APIGatewayProxyResponseEvent response = handler.handleRequest(event, context);

        assertEquals(201, response.getStatusCode());
        JsonNode json = JsonMapper.getInstance().readTree(response.getBody());
        assertEquals("uuid-1", json.get("entryId").asText());
        assertEquals(500, json.get("producedQty").asInt());
        assertEquals(488, json.get("acceptedQty").asInt());
        assertEquals(2.4, json.get("rejectPercentage").asDouble(), 0.01);
    }

    @Test
    void getEntries_returns200WithEntryList() throws Exception {
        when(service.getEntries("IMM-01", "2026-12-03")).thenReturn(List.of(
                new ProductionEntry("uuid-1", "IMM-01", "2026-12-03", 8, 250, 5)
        ));

        APIGatewayProxyRequestEvent event = new APIGatewayProxyRequestEvent()
                .withHttpMethod("GET")
                .withPath("/entries")
                .withQueryStringParameters(Map.of("machineId", "IMM-01", "date", "2026-12-03"));

        APIGatewayProxyResponseEvent response = handler.handleRequest(event, context);

        assertEquals(200, response.getStatusCode());
        JsonNode json = JsonMapper.getInstance().readTree(response.getBody());
        assertTrue(json.isArray());
        assertEquals(1, json.size());
        assertEquals("uuid-1", json.get(0).get("entryId").asText());
    }

    @Test
    void putEntries_returns200WithUpdatedEntry() throws Exception {
        ProductionEntry updated = new ProductionEntry("uuid-1", "IMM-02", "2026-12-03", 11, 450, 8);
        when(service.updateEntry(eq("uuid-1"), any())).thenReturn(updated);

        APIGatewayProxyRequestEvent event = new APIGatewayProxyRequestEvent()
                .withHttpMethod("PUT")
                .withPath("/entries/uuid-1")
                .withPathParameters(Map.of("entryId", "uuid-1"))
                .withBody("{\"machineId\":\"IMM-02\",\"shiftDate\":\"2026-12-03\",\"hour\":11,\"producedQty\":450,\"rejectedQty\":8}");

        APIGatewayProxyResponseEvent response = handler.handleRequest(event, context);

        assertEquals(200, response.getStatusCode());
        JsonNode json = JsonMapper.getInstance().readTree(response.getBody());
        assertEquals("IMM-02", json.get("machineId").asText());
        assertEquals(11, json.get("hour").asInt());
    }

    @Test
    void deleteEntries_returns200() throws Exception {
        doNothing().when(service).deleteEntry("uuid-1");

        APIGatewayProxyRequestEvent event = new APIGatewayProxyRequestEvent()
                .withHttpMethod("DELETE")
                .withPath("/entries/uuid-1")
                .withPathParameters(Map.of("entryId", "uuid-1"));

        APIGatewayProxyResponseEvent response = handler.handleRequest(event, context);

        assertEquals(200, response.getStatusCode());
        JsonNode json = JsonMapper.getInstance().readTree(response.getBody());
        assertEquals("uuid-1", json.get("entryId").asText());
    }

    @Test
    void malformedJson_returns400() {
        APIGatewayProxyRequestEvent event = new APIGatewayProxyRequestEvent()
                .withHttpMethod("POST")
                .withPath("/entries")
                .withBody("{invalid-json");

        APIGatewayProxyResponseEvent response = handler.handleRequest(event, context);

        assertEquals(400, response.getStatusCode());
        assertTrue(response.getBody().contains("Invalid JSON"));
    }

    @Test
    void decimalQuantity_returns400() {
        APIGatewayProxyRequestEvent event = new APIGatewayProxyRequestEvent()
                .withHttpMethod("POST")
                .withPath("/entries")
                .withBody("{\"machineId\":\"IMM-01\",\"shiftDate\":\"2026-12-03\",\"hour\":9,\"producedQty\":10.5,\"rejectedQty\":1}");

        APIGatewayProxyResponseEvent response = handler.handleRequest(event, context);

        assertEquals(400, response.getStatusCode());
        assertTrue(response.getBody().contains("Invalid JSON"));
        verifyNoInteractions(service);
    }

    @Test
    void validationException_returns400() {
        when(service.createEntry(any())).thenThrow(new ValidationException("rejectedQty must not be greater than producedQty."));

        APIGatewayProxyRequestEvent event = new APIGatewayProxyRequestEvent()
                .withHttpMethod("POST")
                .withPath("/entries")
                .withBody("{}");

        APIGatewayProxyResponseEvent response = handler.handleRequest(event, context);

        assertEquals(400, response.getStatusCode());
        assertTrue(response.getBody().contains("rejectedQty must not be greater than producedQty"));
    }

    @Test
    void notFoundException_returns404() {
        doThrow(new NotFoundException("Entry not found")).when(service).deleteEntry("missing");

        APIGatewayProxyRequestEvent event = new APIGatewayProxyRequestEvent()
                .withHttpMethod("DELETE")
                .withPath("/entries/missing")
                .withPathParameters(Map.of("entryId", "missing"));

        APIGatewayProxyResponseEvent response = handler.handleRequest(event, context);

        assertEquals(404, response.getStatusCode());
        assertTrue(response.getBody().contains("Entry not found"));
    }

    @Test
    void conflictException_returns409() {
        when(service.createEntry(any())).thenThrow(new ConflictException("Duplicate slot"));

        APIGatewayProxyRequestEvent event = new APIGatewayProxyRequestEvent()
                .withHttpMethod("POST")
                .withPath("/entries")
                .withBody("{}");

        APIGatewayProxyResponseEvent response = handler.handleRequest(event, context);

        assertEquals(409, response.getStatusCode());
        assertTrue(response.getBody().contains("Duplicate slot"));
    }

    @Test
    void unexpectedException_returns500() {
        when(service.getEntries(any(), any())).thenThrow(new RuntimeException("Database connection failed"));

        APIGatewayProxyRequestEvent event = new APIGatewayProxyRequestEvent()
                .withHttpMethod("GET")
                .withPath("/entries")
                .withQueryStringParameters(Map.of("machineId", "IMM-01", "date", "2026-12-03"));

        APIGatewayProxyResponseEvent response = handler.handleRequest(event, context);

        assertEquals(500, response.getStatusCode());
        assertTrue(response.getBody().contains("unexpected server error"));
    }
}
