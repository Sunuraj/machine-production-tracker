package com.tracker.config;

import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeDefinition;
import software.amazon.awssdk.services.dynamodb.model.BillingMode;
import software.amazon.awssdk.services.dynamodb.model.CreateTableRequest;
import software.amazon.awssdk.services.dynamodb.model.DescribeTableRequest;
import software.amazon.awssdk.services.dynamodb.model.GlobalSecondaryIndex;
import software.amazon.awssdk.services.dynamodb.model.KeySchemaElement;
import software.amazon.awssdk.services.dynamodb.model.KeyType;
import software.amazon.awssdk.services.dynamodb.model.Projection;
import software.amazon.awssdk.services.dynamodb.model.ProjectionType;
import software.amazon.awssdk.services.dynamodb.model.ResourceNotFoundException;
import software.amazon.awssdk.services.dynamodb.model.ScalarAttributeType;

/**
 * Ensures the ProductionEntries table and MachineDateIndex GSI exist in DynamoDB Local.
 * Leaves the existing table untouched if it has already been created (e.g., via NoSQL Workbench).
 */
public final class DynamoDbTableSetup {

    public static final String TABLE_NAME = "ProductionEntries";
    public static final String GSI_MACHINE_DATE_INDEX = "MachineDateIndex";

    private DynamoDbTableSetup() {
    }

    /**
     * Checks whether ProductionEntries exists and creates it only if missing.
     */
    public static void ensureTableExists(DynamoDbClient dynamoDbClient) {
        try {
            dynamoDbClient.describeTable(DescribeTableRequest.builder()
                    .tableName(TABLE_NAME)
                    .build());
        } catch (ResourceNotFoundException ex) {
            createTable(dynamoDbClient);
        }
    }

    private static void createTable(DynamoDbClient dynamoDbClient) {
        CreateTableRequest request = CreateTableRequest.builder()
                .tableName(TABLE_NAME)
                .attributeDefinitions(
                        AttributeDefinition.builder().attributeName("PK").attributeType(ScalarAttributeType.S).build(),
                        AttributeDefinition.builder().attributeName("SK").attributeType(ScalarAttributeType.S).build(),
                        AttributeDefinition.builder().attributeName("machineDate").attributeType(ScalarAttributeType.S).build(),
                        AttributeDefinition.builder().attributeName("hour").attributeType(ScalarAttributeType.N).build()
                )
                .keySchema(
                        KeySchemaElement.builder().attributeName("PK").keyType(KeyType.HASH).build(),
                        KeySchemaElement.builder().attributeName("SK").keyType(KeyType.RANGE).build()
                )
                .globalSecondaryIndexes(
                        GlobalSecondaryIndex.builder()
                                .indexName(GSI_MACHINE_DATE_INDEX)
                                .keySchema(
                                        KeySchemaElement.builder().attributeName("machineDate").keyType(KeyType.HASH).build(),
                                        KeySchemaElement.builder().attributeName("hour").keyType(KeyType.RANGE).build()
                                )
                                .projection(Projection.builder().projectionType(ProjectionType.ALL).build())
                                .build()
                )
                .billingMode(BillingMode.PAY_PER_REQUEST)
                .build();

        dynamoDbClient.createTable(request);
        dynamoDbClient.waiter().waitUntilTableExists(DescribeTableRequest.builder()
                .tableName(TABLE_NAME)
                .build());
    }
}
