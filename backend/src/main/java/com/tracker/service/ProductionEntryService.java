package com.tracker.service;

import com.tracker.exception.NotFoundException;
import com.tracker.exception.ValidationException;
import com.tracker.model.EntryRequest;
import com.tracker.model.MachineId;
import com.tracker.model.ProductionEntry;
import com.tracker.repository.ProductionRepository;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Service layer responsible for business validation and orchestrating production entry operations.
 */
public class ProductionEntryService {

    private static final Pattern ISO_DATE_PATTERN = Pattern.compile("^\\d{4}-\\d{2}-\\d{2}$");
    private static final DateTimeFormatter STRICT_DATE_FORMATTER = DateTimeFormatter
            .ofPattern("uuuu-MM-dd")
            .withResolverStyle(ResolverStyle.STRICT);

    private final ProductionRepository repository;

    public ProductionEntryService(ProductionRepository repository) {
        this.repository = repository;
    }

    public ProductionEntry createEntry(EntryRequest request) {
        validateEntryRequest(request);

        ProductionEntry entry = new ProductionEntry(
                UUID.randomUUID().toString(),
                request.getMachineId(),
                request.getShiftDate(),
                request.getHour(),
                request.getProducedQty(),
                request.getRejectedQty()
        );
        repository.create(entry);
        return entry;
    }

    public List<ProductionEntry> getEntries(String machineId, String shiftDate) {
        List<String> errors = new ArrayList<>();
        validateMachineId(machineId, errors);
        validateShiftDate(shiftDate, "date", errors);

        if (!errors.isEmpty()) {
            throw new ValidationException(String.join(" ", errors), errors);
        }
        return repository.findByMachineAndDate(machineId, shiftDate);
    }

    public ProductionEntry updateEntry(String entryId, EntryRequest request) {
        if (entryId == null || entryId.isBlank()) {
            throw new ValidationException("entryId path parameter is required.");
        }
        validateEntryRequest(request);

        ProductionEntry existing = repository.findById(entryId)
                .orElseThrow(() -> new NotFoundException("Production entry not found: " + entryId));

        ProductionEntry updated = new ProductionEntry(
                existing.getEntryId(),
                request.getMachineId(),
                request.getShiftDate(),
                request.getHour(),
                request.getProducedQty(),
                request.getRejectedQty()
        );
        repository.update(existing, updated);
        return updated;
    }

    public void deleteEntry(String entryId) {
        if (entryId == null || entryId.isBlank()) {
            throw new ValidationException("entryId path parameter is required.");
        }

        ProductionEntry existing = repository.findById(entryId)
                .orElseThrow(() -> new NotFoundException("Production entry not found: " + entryId));

        repository.delete(existing);
    }

    private void validateEntryRequest(EntryRequest request) {
        if (request == null) {
            throw new ValidationException("Request body is required.");
        }

        List<String> errors = new ArrayList<>();
        validateMachineId(request.getMachineId(), errors);
        validateShiftDate(request.getShiftDate(), "shiftDate", errors);

        if (request.getHour() == null) {
            errors.add("hour is required.");
        } else if (request.getHour() < 0 || request.getHour() > 23) {
            errors.add("hour must be between 0 and 23.");
        }

        if (request.getProducedQty() == null) {
            errors.add("producedQty is required.");
        } else if (request.getProducedQty() < 0) {
            errors.add("producedQty must be zero or greater.");
        }

        if (request.getRejectedQty() == null) {
            errors.add("rejectedQty is required.");
        } else if (request.getRejectedQty() < 0) {
            errors.add("rejectedQty must be zero or greater.");
        }

        if (request.getProducedQty() != null
                && request.getRejectedQty() != null
                && request.getProducedQty() >= 0
                && request.getRejectedQty() >= 0
                && request.getRejectedQty() > request.getProducedQty()) {
            errors.add("rejectedQty must not be greater than producedQty.");
        }

        if (!errors.isEmpty()) {
            throw new ValidationException(String.join(" ", errors), errors);
        }
    }

    private void validateMachineId(String machineId, List<String> errors) {
        if (machineId == null || machineId.isBlank()) {
            errors.add("machineId is required.");
        } else if (!MachineId.isValid(machineId)) {
            errors.add("machineId must be one of: " + String.join(", ", MachineId.allowedCodes()) + ".");
        }
    }

    private void validateShiftDate(String dateValue, String fieldName, List<String> errors) {
        if (dateValue == null || dateValue.isBlank()) {
            errors.add(fieldName + " is required.");
            return;
        }
        if (!ISO_DATE_PATTERN.matcher(dateValue).matches()) {
            errors.add(fieldName + " must follow YYYY-MM-DD format.");
            return;
        }
        try {
            LocalDate.parse(dateValue, STRICT_DATE_FORMATTER);
        } catch (DateTimeParseException ex) {
            errors.add(fieldName + " must be a valid calendar date in YYYY-MM-DD format.");
        }
    }
}
