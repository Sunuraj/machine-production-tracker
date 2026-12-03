package com.tracker.repository;

import com.tracker.config.DynamoDbTableSetup;
import com.tracker.exception.ConflictException;
import com.tracker.exception.NotFoundException;
import com.tracker.model.ProductionEntry;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.CancellationReason;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.Delete;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.GetItemResponse;
import software.amazon.awssdk.services.dynamodb.model.Put;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * DynamoDB implementation of {@link ProductionRepository} using GetItem, Query, and TransactWriteItems.
 * Never uses DynamoDB Scan.
 */
public class DynamoDbProductionRepository implements ProductionRepository {

    private static final String TABLE_NAME = DynamoDbTableSetup.TABLE_NAME;
    private static final String GSI_NAME = DynamoDbTableSetup.GSI_MACHINE_DATE_INDEX;

    private static final String ATTR_PK = "PK";
    private static final String ATTR_SK = "SK";
    private static final String ATTR_ENTRY_ID = "entryId";
    private static final String ATTR_MACHINE_ID = "machineId";
    private static final String ATTR_SHIFT_DATE = "shiftDate";
    private static final String ATTR_HOUR = "hour";
    private static final String ATTR_MACHINE_DATE = "machineDate";
    private static final String ATTR_PRODUCED_QTY = "producedQty";
    private static final String ATTR_REJECTED_QTY = "rejectedQty";

    private static final String SK_METADATA = "METADATA";
    private static final String SK_LOCK = "LOCK";
    private static final String CONDITIONAL_CHECK_FAILED = "ConditionalCheckFailed";

    private final DynamoDbClient dynamoDbClient;

    public DynamoDbProductionRepository(DynamoDbClient dynamoDbClient) {
        this.dynamoDbClient = dynamoDbClient;
    }

    @Override
    public void create(ProductionEntry entry) {
        Map<String, AttributeValue> lockItem = buildSlotLockItem(entry);
        Map<String, AttributeValue> entryItem = buildEntryItem(entry);

        TransactWriteItemsRequest request = TransactWriteItemsRequest.builder()
                .transactItems(
                        TransactWriteItem.builder()
                                .put(Put.builder()
                                        .tableName(TABLE_NAME)
                                        .item(lockItem)
                                        .conditionExpression("attribute_not_exists(PK)")
                                        .build())
                                .build(),
                        TransactWriteItem.builder()
                                .put(Put.builder()
                                        .tableName(TABLE_NAME)
                                        .item(entryItem)
                                        .conditionExpression("attribute_not_exists(PK)")
                                        .build())
                                .build()
                )
                .build();

        try {
            dynamoDbClient.transactWriteItems(request);
        } catch (TransactionCanceledException ex) {
            if (hasReason(ex, 0, CONDITIONAL_CHECK_FAILED)) {
                throw duplicateSlotException(entry);
            }
            throw ex;
        }
    }

    @Override
    public Optional<ProductionEntry> findById(String entryId) {
        GetItemResponse response = dynamoDbClient.getItem(GetItemRequest.builder()
                .tableName(TABLE_NAME)
                .key(entryKey(entryId))
                .consistentRead(true)
                .build());

        if (!response.hasItem() || response.item().isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(fromAttributes(response.item()));
    }

    @Override
    public List<ProductionEntry> findByMachineAndDate(String machineId, String shiftDate) {
        String machineDate = machineDateKey(machineId, shiftDate);
        List<ProductionEntry> entries = new ArrayList<>();
        Map<String, AttributeValue> lastKey = null;

        do {
            QueryRequest.Builder queryBuilder = QueryRequest.builder()
                    .tableName(TABLE_NAME)
                    .indexName(GSI_NAME)
                    .keyConditionExpression("machineDate = :md")
                    .expressionAttributeValues(Map.of(":md", AttributeValue.fromS(machineDate)))
                    .scanIndexForward(true);

            if (lastKey != null && !lastKey.isEmpty()) {
                queryBuilder.exclusiveStartKey(lastKey);
            }

            QueryResponse response = dynamoDbClient.query(queryBuilder.build());
            for (Map<String, AttributeValue> item : response.items()) {
                entries.add(fromAttributes(item));
            }
            lastKey = response.hasLastEvaluatedKey() ? response.lastEvaluatedKey() : null;
        } while (lastKey != null && !lastKey.isEmpty());

        return entries;
    }

    @Override
    public void update(ProductionEntry existingEntry, ProductionEntry updatedEntry) {
        String oldSlotPk = slotPk(existingEntry.getMachineId(), existingEntry.getShiftDate(), existingEntry.getHour());
        String newSlotPk = slotPk(updatedEntry.getMachineId(), updatedEntry.getShiftDate(), updatedEntry.getHour());

        if (oldSlotPk.equals(newSlotPk)) {
            updateSameSlot(updatedEntry);
            return;
        }

        TransactWriteItemsRequest request = TransactWriteItemsRequest.builder()
                .transactItems(
                        TransactWriteItem.builder()
                                .delete(Delete.builder()
                                        .tableName(TABLE_NAME)
                                        .key(slotKey(existingEntry))
                                        .conditionExpression("attribute_exists(PK)")
                                        .build())
                                .build(),
                        TransactWriteItem.builder()
                                .put(Put.builder()
                                        .tableName(TABLE_NAME)
                                        .item(buildSlotLockItem(updatedEntry))
                                        .conditionExpression("attribute_not_exists(PK)")
                                        .build())
                                .build(),
                        TransactWriteItem.builder()
                                .put(Put.builder()
                                        .tableName(TABLE_NAME)
                                        .item(buildEntryItem(updatedEntry))
                                        .conditionExpression("attribute_exists(PK)")
                                        .build())
                                .build()
                )
                .build();

        try {
            dynamoDbClient.transactWriteItems(request);
        } catch (TransactionCanceledException ex) {
            if (hasReason(ex, 1, CONDITIONAL_CHECK_FAILED)) {
                throw duplicateSlotException(updatedEntry);
            }
            if (hasReason(ex, 0, CONDITIONAL_CHECK_FAILED) || hasReason(ex, 2, CONDITIONAL_CHECK_FAILED)) {
                throw new NotFoundException("Production entry not found: " + updatedEntry.getEntryId());
            }
            throw ex;
        }
    }

    @Override
    public void delete(ProductionEntry entry) {
        TransactWriteItemsRequest request = TransactWriteItemsRequest.builder()
                .transactItems(
                        TransactWriteItem.builder()
                                .delete(Delete.builder()
                                        .tableName(TABLE_NAME)
                                        .key(entryKey(entry.getEntryId()))
                                        .conditionExpression("attribute_exists(PK)")
                                        .build())
                                .build(),
                        TransactWriteItem.builder()
                                .delete(Delete.builder()
                                        .tableName(TABLE_NAME)
                                        .key(slotKey(entry))
                                        .build())
                                .build()
                )
                .build();

        try {
            dynamoDbClient.transactWriteItems(request);
        } catch (TransactionCanceledException ex) {
            if (hasReason(ex, 0, CONDITIONAL_CHECK_FAILED)) {
                throw new NotFoundException("Production entry not found: " + entry.getEntryId());
            }
            throw ex;
        }
    }

    private void updateSameSlot(ProductionEntry updatedEntry) {
        try {
            dynamoDbClient.putItem(PutItemRequest.builder()
                    .tableName(TABLE_NAME)
                    .item(buildEntryItem(updatedEntry))
                    .conditionExpression("attribute_exists(PK)")
                    .build());
        } catch (ConditionalCheckFailedException ex) {
            throw new NotFoundException("Production entry not found: " + updatedEntry.getEntryId());
        }
    }

    private static Map<String, AttributeValue> buildEntryItem(ProductionEntry entry) {
        Map<String, AttributeValue> item = new HashMap<>();
        item.put(ATTR_PK, AttributeValue.fromS(entryPk(entry.getEntryId())));
        item.put(ATTR_SK, AttributeValue.fromS(SK_METADATA));
        item.put(ATTR_ENTRY_ID, AttributeValue.fromS(entry.getEntryId()));
        item.put(ATTR_MACHINE_ID, AttributeValue.fromS(entry.getMachineId()));
        item.put(ATTR_SHIFT_DATE, AttributeValue.fromS(entry.getShiftDate()));
        item.put(ATTR_HOUR, AttributeValue.fromN(Integer.toString(entry.getHour())));
        item.put(ATTR_MACHINE_DATE, AttributeValue.fromS(machineDateKey(entry.getMachineId(), entry.getShiftDate())));
        item.put(ATTR_PRODUCED_QTY, AttributeValue.fromN(Integer.toString(entry.getProducedQty())));
        item.put(ATTR_REJECTED_QTY, AttributeValue.fromN(Integer.toString(entry.getRejectedQty())));
        return item;
    }

    private static Map<String, AttributeValue> buildSlotLockItem(ProductionEntry entry) {
        // Deliberately omits machineDate and hour so the slot-lock item never appears in MachineDateIndex.
        Map<String, AttributeValue> item = new HashMap<>();
        item.put(ATTR_PK, AttributeValue.fromS(slotPk(entry.getMachineId(), entry.getShiftDate(), entry.getHour())));
        item.put(ATTR_SK, AttributeValue.fromS(SK_LOCK));
        item.put(ATTR_ENTRY_ID, AttributeValue.fromS(entry.getEntryId()));
        return item;
    }

    private static ProductionEntry fromAttributes(Map<String, AttributeValue> item) {
        return new ProductionEntry(
                item.get(ATTR_ENTRY_ID).s(),
                item.get(ATTR_MACHINE_ID).s(),
                item.get(ATTR_SHIFT_DATE).s(),
                Integer.parseInt(item.get(ATTR_HOUR).n()),
                Integer.parseInt(item.get(ATTR_PRODUCED_QTY).n()),
                Integer.parseInt(item.get(ATTR_REJECTED_QTY).n())
        );
    }

    private static Map<String, AttributeValue> entryKey(String entryId) {
        return Map.of(
                ATTR_PK, AttributeValue.fromS(entryPk(entryId)),
                ATTR_SK, AttributeValue.fromS(SK_METADATA)
        );
    }

    private static Map<String, AttributeValue> slotKey(ProductionEntry entry) {
        return Map.of(
                ATTR_PK, AttributeValue.fromS(slotPk(entry.getMachineId(), entry.getShiftDate(), entry.getHour())),
                ATTR_SK, AttributeValue.fromS(SK_LOCK)
        );
    }

    private static String entryPk(String entryId) {
        return "ENTRY#" + entryId;
    }

    private static String slotPk(String machineId, String shiftDate, int hour) {
        return "SLOT#" + machineId + "#" + shiftDate + "#" + hour;
    }

    private static String machineDateKey(String machineId, String shiftDate) {
        return machineId + "#" + shiftDate;
    }

    private static boolean hasReason(TransactionCanceledException ex, int index, String expectedCode) {
        List<CancellationReason> reasons = ex.cancellationReasons();
        return reasons != null
                && index < reasons.size()
                && expectedCode.equals(reasons.get(index).code());
    }

    private static ConflictException duplicateSlotException(ProductionEntry entry) {
        return new ConflictException(String.format(
                "An entry already exists for machine %s on %s at hour %d.",
                entry.getMachineId(), entry.getShiftDate(), entry.getHour()
        ));
    }
}
