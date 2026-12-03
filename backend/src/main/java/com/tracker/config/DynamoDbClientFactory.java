package com.tracker.config;

import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;

import java.net.URI;

/**
 * Factory for creating {@link DynamoDbClient} instances configured for DynamoDB Local.
 */
public final class DynamoDbClientFactory {

    public static final String DEFAULT_ENDPOINT = "http://localhost:8000";
    public static final Region DEFAULT_REGION = Region.US_EAST_1;
    public static final String LOCAL_ACCESS_KEY = "test";
    public static final String LOCAL_SECRET_KEY = "test";

    private DynamoDbClientFactory() {
    }

    /**
     * Creates a DynamoDbClient pointing to DynamoDB Local at http://localhost:8000.
     */
    public static DynamoDbClient createLocalClient() {
        String endpoint = System.getenv("DYNAMODB_ENDPOINT");
        if (endpoint == null || endpoint.isBlank()) {
            endpoint = DEFAULT_ENDPOINT;
        }
        return createLocalClient(endpoint);
    }

    /**
     * Creates a DynamoDbClient pointing to the given DynamoDB endpoint.
     */
    public static DynamoDbClient createLocalClient(String endpoint) {
        return DynamoDbClient.builder()
                .endpointOverride(URI.create(endpoint))
                .region(DEFAULT_REGION)
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(LOCAL_ACCESS_KEY, LOCAL_SECRET_KEY)
                ))
                .build();
    }
}
