package com.tracker.repository;

import com.tracker.model.ProductionEntry;

import java.util.List;
import java.util.Optional;

/**
 * Persistence contract for production entries.
 */
public interface ProductionRepository {

    void create(ProductionEntry entry);

    Optional<ProductionEntry> findById(String entryId);

    List<ProductionEntry> findByMachineAndDate(String machineId, String shiftDate);

    void update(ProductionEntry existingEntry, ProductionEntry updatedEntry);

    void delete(ProductionEntry entry);
}
