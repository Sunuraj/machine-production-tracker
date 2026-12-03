package com.tracker.repository;

import com.tracker.config.DynamoDbClientFactory;
import com.tracker.config.DynamoDbTableSetup;
import com.tracker.exception.ConflictException;
import com.tracker.model.ProductionEntry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration tests running against DynamoDB Local on http://localhost:8000.
 */
@Tag("integration")
class DynamoDbProductionRepositoryIT {

    private static DynamoDbClient client;
    private DynamoDbProductionRepository repository;
    private final List<ProductionEntry> createdForCleanup = new ArrayList<>();

    @BeforeAll
    static void initClient() {
        client = DynamoDbClientFactory.createLocalClient();
        DynamoDbTableSetup.ensureTableExists(client);
    }

    @BeforeEach
    void setUp() {
        repository = new DynamoDbProductionRepository(client);
    }

    @AfterEach
    void cleanUp() {
        for (ProductionEntry entry : createdForCleanup) {
            repository.findById(entry.getEntryId()).ifPresent(repository::delete);
        }
        createdForCleanup.clear();
    }

    @Test
    void createQueryUpdateAndDeleteLifecycle() {
        String testDate = "2099-01-15";
        ProductionEntry hour14 = new ProductionEntry(UUID.randomUUID().toString(), "IMM-01", testDate, 14, 400, 10);
        ProductionEntry hour06 = new ProductionEntry(UUID.randomUUID().toString(), "IMM-01", testDate, 6, 300, 5);
        createdForCleanup.add(hour14);
        createdForCleanup.add(hour06);

        repository.create(hour14);
        repository.create(hour06);

        // Duplicate slot must fail with ConflictException
        ProductionEntry duplicate = new ProductionEntry(UUID.randomUUID().toString(), "IMM-01", testDate, 14, 100, 0);
        assertThrows(ConflictException.class, () -> repository.create(duplicate));

        // Query via MachineDateIndex must return items sorted ascending by hour and exclude lock items
        List<ProductionEntry> queried = repository.findByMachineAndDate("IMM-01", testDate);
        assertEquals(2, queried.size());
        assertEquals(6, queried.get(0).getHour());
        assertEquals(14, queried.get(1).getHour());

        // Moving hour06 onto hour14 must fail with ConflictException
        ProductionEntry collideMove = new ProductionEntry(hour06.getEntryId(), "IMM-01", testDate, 14, 350, 7);
        assertThrows(ConflictException.class, () -> repository.update(hour06, collideMove));

        // Moving hour06 to free slot hour09 must succeed and release hour06
        ProductionEntry validMove = new ProductionEntry(hour06.getEntryId(), "IMM-02", testDate, 9, 350, 7);
        repository.update(hour06, validMove);
        createdForCleanup.add(validMove);

        Optional<ProductionEntry> reloaded = repository.findById(hour06.getEntryId());
        assertTrue(reloaded.isPresent());
        assertEquals("IMM-02", reloaded.get().getMachineId());
        assertEquals(9, reloaded.get().getHour());

        // Same-slot update preserves slot lock and updates quantities
        ProductionEntry sameSlotUpdate = new ProductionEntry(validMove.getEntryId(), "IMM-02", testDate, 9, 400, 12);
        repository.update(validMove, sameSlotUpdate);
        Optional<ProductionEntry> afterSameSlot = repository.findById(validMove.getEntryId());
        assertTrue(afterSameSlot.isPresent());
        assertEquals(400, afterSameSlot.get().getProducedQty());
        assertEquals(12, afterSameSlot.get().getRejectedQty());

        // Missing entry lookup returns empty
        assertTrue(repository.findById("non-existent-entry-id").isEmpty());

        // Re-creating at old slot (IMM-01, testDate, 6) must now succeed
        ProductionEntry reusedSlot = new ProductionEntry(UUID.randomUUID().toString(), "IMM-01", testDate, 6, 250, 2);
        createdForCleanup.add(reusedSlot);
        repository.create(reusedSlot);

        // Delete removes both entry and lock, allowing recreation
        repository.delete(reusedSlot);
        assertTrue(repository.findById(reusedSlot.getEntryId()).isEmpty());

        ProductionEntry recreated = new ProductionEntry(UUID.randomUUID().toString(), "IMM-01", testDate, 6, 260, 3);
        createdForCleanup.add(recreated);
        assertDoesNotThrow(() -> repository.create(recreated));
    }
}
