package com.tracker.handler;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import com.amazonaws.services.lambda.runtime.events.APIGatewayProxyRequestEvent;
import com.amazonaws.services.lambda.runtime.events.APIGatewayProxyResponseEvent;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.tracker.config.DynamoDbClientFactory;
import com.tracker.config.DynamoDbTableSetup;
import com.tracker.config.JsonMapper;
import com.tracker.exception.ConflictException;
import com.tracker.exception.NotFoundException;
import com.tracker.exception.ValidationException;
import com.tracker.model.EntryRequest;
import com.tracker.model.ErrorResponse;
import com.tracker.model.ProductionEntry;
import com.tracker.repository.DynamoDbProductionRepository;
import com.tracker.service.ProductionEntryService;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * AWS Lambda handler for Machine Production Tracker REST endpoints.
 */
public class ProductionEntryHandler implements RequestHandler<APIGatewayProxyRequestEvent, APIGatewayProxyResponseEvent> {

    private static final Map<String, String> DEFAULT_HEADERS = Map.of(
            "Content-Type", "application/json",
            "Access-Control-Allow-Origin", "*",
            "Access-Control-Allow-Methods", "GET, POST, PUT, DELETE, OPTIONS",
            "Access-Control-Allow-Headers", "Content-Type, Authorization"
    );

    private final ProductionEntryService service;

    public ProductionEntryHandler() {
        DynamoDbClient client = DynamoDbClientFactory.createLocalClient();
        DynamoDbTableSetup.ensureTableExists(client);
        this.service = new ProductionEntryService(new DynamoDbProductionRepository(client));
    }

    public ProductionEntryHandler(ProductionEntryService service) {
        this.service = service;
    }

    @Override
    public APIGatewayProxyResponseEvent handleRequest(APIGatewayProxyRequestEvent request, Context context) {
        if (request == null) {
            return errorResponse(400, "Bad Request", "Request event is missing.");
        }

        String method = request.getHttpMethod() == null ? "" : request.getHttpMethod().toUpperCase();
        if ("OPTIONS".equals(method)) {
            return new APIGatewayProxyResponseEvent()
                    .withStatusCode(204)
                    .withHeaders(DEFAULT_HEADERS)
                    .withBody("");
        }

        try {
            String entryId = extractEntryId(request);

            return switch (method) {
                case "POST" -> handleCreate(request, entryId);
                case "GET" -> handleGet(request, entryId);
                case "PUT" -> handleUpdate(request, entryId);
                case "DELETE" -> handleDelete(entryId);
                default -> errorResponse(404, "Not Found", "Unsupported route: " + method);
            };
        } catch (JsonProcessingException ex) {
            return errorResponse(400, "Bad Request", "Invalid JSON request body: " + ex.getOriginalMessage());
        } catch (ValidationException ex) {
            return new APIGatewayProxyResponseEvent()
                    .withStatusCode(400)
                    .withHeaders(DEFAULT_HEADERS)
                    .withBody(JsonMapper.toJson(new ErrorResponse(400, "Bad Request", ex.getMessage(), ex.getDetails())));
        } catch (NotFoundException ex) {
            return errorResponse(404, "Not Found", ex.getMessage());
        } catch (ConflictException ex) {
            return errorResponse(409, "Conflict", ex.getMessage());
        } catch (Exception ex) {
            if (context != null && context.getLogger() != null) {
                context.getLogger().log("Unexpected error: " + ex.getMessage());
            }
            return errorResponse(500, "Internal Server Error", "An unexpected server error occurred.");
        }
    }

    private APIGatewayProxyResponseEvent handleCreate(APIGatewayProxyRequestEvent request, String entryId)
            throws JsonProcessingException {
        if (entryId != null) {
            return errorResponse(404, "Not Found", "POST is only supported on /entries.");
        }
        EntryRequest payload = parseBody(request.getBody());
        ProductionEntry created = service.createEntry(payload);
        return jsonResponse(201, created);
    }

    private APIGatewayProxyResponseEvent handleGet(APIGatewayProxyRequestEvent request, String entryId) {
        if (entryId != null) {
            return errorResponse(404, "Not Found", "GET by entryId is not supported. Use GET /entries?machineId=...&date=YYYY-MM-DD.");
        }
        Map<String, String> queryParams = request.getQueryStringParameters();
        String machineId = queryParams == null ? null : queryParams.get("machineId");
        String date = queryParams == null ? null : queryParams.get("date");

        List<ProductionEntry> entries = service.getEntries(machineId, date);
        return jsonResponse(200, entries);
    }

    private APIGatewayProxyResponseEvent handleUpdate(APIGatewayProxyRequestEvent request, String entryId)
            throws JsonProcessingException {
        EntryRequest payload = parseBody(request.getBody());
        ProductionEntry updated = service.updateEntry(entryId, payload);
        return jsonResponse(200, updated);
    }

    private APIGatewayProxyResponseEvent handleDelete(String entryId) {
        service.deleteEntry(entryId);
        Map<String, String> body = new HashMap<>();
        body.put("message", "Production entry deleted successfully.");
        body.put("entryId", entryId);
        return jsonResponse(200, body);
    }

    private EntryRequest parseBody(String body) throws JsonProcessingException {
        if (body == null || body.isBlank()) {
            return null;
        }
        return JsonMapper.fromJson(body, EntryRequest.class);
    }

    private String extractEntryId(APIGatewayProxyRequestEvent request) {
        Map<String, String> pathParams = request.getPathParameters();
        if (pathParams != null && pathParams.containsKey("entryId")) {
            String value = pathParams.get("entryId");
            return (value == null || value.isBlank()) ? null : value;
        }
        String path = request.getPath();
        if (path != null && path.startsWith("/entries/")) {
            String remainder = path.substring("/entries/".length());
            if (!remainder.isBlank() && !remainder.contains("/")) {
                return remainder;
            }
        }
        return null;
    }

    private APIGatewayProxyResponseEvent jsonResponse(int statusCode, Object body) {
        return new APIGatewayProxyResponseEvent()
                .withStatusCode(statusCode)
                .withHeaders(DEFAULT_HEADERS)
                .withBody(JsonMapper.toJson(body));
    }

    private APIGatewayProxyResponseEvent errorResponse(int status, String error, String message) {
        return jsonResponse(status, new ErrorResponse(status, error, message));
    }
}
