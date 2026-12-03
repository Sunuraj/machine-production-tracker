package com.tracker.server;

import com.amazonaws.services.lambda.runtime.events.APIGatewayProxyRequestEvent;
import com.amazonaws.services.lambda.runtime.events.APIGatewayProxyResponseEvent;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import com.tracker.config.DynamoDbClientFactory;
import com.tracker.config.DynamoDbTableSetup;
import com.tracker.config.JsonMapper;
import com.tracker.handler.ProductionEntryHandler;
import com.tracker.model.ErrorResponse;
import com.tracker.repository.DynamoDbProductionRepository;
import com.tracker.service.ProductionEntryService;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;

/**
 * Lightweight local HTTP server (simulating AWS API Gateway) that forwards
 * requests to {@link ProductionEntryHandler}.
 */
public class LocalHttpServer {

    public static final int DEFAULT_PORT = 8080;

    private final HttpServer server;
    private final ProductionEntryHandler handler;

    public LocalHttpServer(int port, ProductionEntryHandler handler) throws IOException {
        this.handler = handler;
        this.server = HttpServer.create(new InetSocketAddress(port), 0);
        this.server.setExecutor(Executors.newFixedThreadPool(8));
        this.server.createContext("/entries", this::handleEntries);
        this.server.createContext("/", this::handleFallback);
    }

    public static void main(String[] args) throws IOException {
        int port = resolvePort(args);
        DynamoDbClient dynamoDbClient = DynamoDbClientFactory.createLocalClient();
        DynamoDbTableSetup.ensureTableExists(dynamoDbClient);

        ProductionEntryService service = new ProductionEntryService(
                new DynamoDbProductionRepository(dynamoDbClient)
        );
        ProductionEntryHandler handler = new ProductionEntryHandler(service);

        LocalHttpServer localServer = new LocalHttpServer(port, handler);
        localServer.start();

        System.out.println("Machine Production Tracker backend started on http://localhost:" + localServer.getPort());
        System.out.println("Connected to DynamoDB Local at " + DynamoDbClientFactory.DEFAULT_ENDPOINT);

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            localServer.stop();
            dynamoDbClient.close();
        }));
    }

    public void start() {
        server.start();
    }

    public void stop() {
        server.stop(0);
    }

    public int getPort() {
        return server.getAddress().getPort();
    }

    private void handleEntries(HttpExchange exchange) throws IOException {
        try {
            URI uri = exchange.getRequestURI();
            String path = uri.getPath();

            if (!"/entries".equals(path) && !path.matches("^/entries/[^/]+$")) {
                writeJson(exchange, 404, new ErrorResponse(404, "Not Found", "Route not found: " + path));
                return;
            }

            String method = exchange.getRequestMethod().toUpperCase();
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);

            APIGatewayProxyRequestEvent event = new APIGatewayProxyRequestEvent()
                    .withHttpMethod(method)
                    .withPath(path)
                    .withHeaders(flattenHeaders(exchange))
                    .withQueryStringParameters(parseQueryParams(uri.getRawQuery()))
                    .withPathParameters(parsePathParams(path))
                    .withBody(body);

            APIGatewayProxyResponseEvent response = handler.handleRequest(
                    event,
                    new LocalLambdaContext(UUID.randomUUID().toString())
            );

            writeLambdaResponse(exchange, response);
        } catch (Exception ex) {
            writeJson(exchange, 500, new ErrorResponse(500, "Internal Server Error", "An unexpected server error occurred."));
        }
    }

    private void handleFallback(HttpExchange exchange) throws IOException {
        if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
            addCorsHeaders(exchange);
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
            return;
        }
        writeJson(exchange, 404, new ErrorResponse(404, "Not Found", "Route not found: " + exchange.getRequestURI().getPath()));
    }

    private void writeLambdaResponse(HttpExchange exchange, APIGatewayProxyResponseEvent response) throws IOException {
        if (response.getHeaders() != null) {
            response.getHeaders().forEach((k, v) -> exchange.getResponseHeaders().set(k, v));
        } else {
            addCorsHeaders(exchange);
        }

        int status = response.getStatusCode() != null ? response.getStatusCode() : 500;
        String responseBody = response.getBody() == null ? "" : response.getBody();
        byte[] bytes = responseBody.getBytes(StandardCharsets.UTF_8);

        if (status == 204 || bytes.length == 0) {
            exchange.sendResponseHeaders(status, -1);
        } else {
            exchange.sendResponseHeaders(status, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        }
        exchange.close();
    }

    private void writeJson(HttpExchange exchange, int status, Object payload) throws IOException {
        addCorsHeaders(exchange);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        byte[] bytes = JsonMapper.toJson(payload).getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
        exchange.close();
    }

    private static void addCorsHeaders(HttpExchange exchange) {
        exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        exchange.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, PUT, DELETE, OPTIONS");
        exchange.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type, Authorization");
    }

    private static Map<String, String> flattenHeaders(HttpExchange exchange) {
        Map<String, String> headers = new HashMap<>();
        exchange.getRequestHeaders().forEach((key, values) -> {
            if (values != null && !values.isEmpty()) {
                headers.put(key, values.get(0));
            }
        });
        return headers;
    }

    private static Map<String, String> parsePathParams(String path) {
        if (path != null && path.startsWith("/entries/")) {
            String entryId = URLDecoder.decode(path.substring("/entries/".length()), StandardCharsets.UTF_8);
            if (!entryId.isBlank()) {
                return Map.of("entryId", entryId);
            }
        }
        return Map.of();
    }

    private static Map<String, String> parseQueryParams(String rawQuery) {
        Map<String, String> params = new HashMap<>();
        if (rawQuery == null || rawQuery.isBlank()) {
            return params;
        }
        for (String pair : rawQuery.split("&")) {
            int idx = pair.indexOf('=');
            if (idx > 0) {
                String key = URLDecoder.decode(pair.substring(0, idx), StandardCharsets.UTF_8);
                String value = URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8);
                params.put(key, value);
            } else if (!pair.isBlank()) {
                params.put(URLDecoder.decode(pair, StandardCharsets.UTF_8), "");
            }
        }
        return params;
    }

    private static int resolvePort(String[] args) {
        if (args != null && args.length > 0) {
            return Integer.parseInt(args[0]);
        }
        String portEnv = System.getenv("PORT");
        if (portEnv != null && !portEnv.isBlank()) {
            return Integer.parseInt(portEnv);
        }
        return DEFAULT_PORT;
    }
}
