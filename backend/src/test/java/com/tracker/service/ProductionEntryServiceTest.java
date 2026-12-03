package com.tracker.service;

import com.tracker.exception.ConflictException;
import com.tracker.exception.NotFoundException;
import com.tracker.exception.ValidationException;
import com.tracker.model.EntryRequest;
import com.tracker.model.ProductionEntry;
import com.tracker.repository.ProductionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProductionEntryServiceTest {

    @Mock
    private ProductionRepository repository;

    private ProductionEntryService service;

    @BeforeEach
    void setUp() {
        service = new ProductionEntryService(repository);
    }

    @Test
    void createEntry_validRequest_generatesUuidAndSaves() {
        EntryRequest request = new EntryRequest("IMM-01", "2026-12-03", 10, 500, 12);

        ProductionEntry created = service.createEntry(request);

        assertNotNull(created.getEntryId());
        assertDoesNotThrow(() -> UUID.fromString(created.getEntryId()));
        assertEquals("IMM-01", created.getMachineId());
        assertEquals("2026-12-03", created.getShiftDate());
        assertEquals(10, created.getHour());
        assertEquals(500, created.getProducedQty());
        assertEquals(12, created.getRejectedQty());
        verify(repository).create(created);
    }

    @Test
    void createEntry_zeroQuantitiesAndBoundaryHours_allowed() {
        EntryRequest hourZero = new EntryRequest("IMM-02", "2026-12-03", 0, 0, 0);
        EntryRequest hourTwentyThree = new EntryRequest("IMM-03", "2026-12-03", 23, 100, 100);

        ProductionEntry e1 = service.createEntry(hourZero);
        ProductionEntry e2 = service.createEntry(hourTwentyThree);

        assertEquals(0, e1.getHour());
        assertEquals(0, e1.getProducedQty());
        assertEquals(0, e1.getAcceptedQty());
        assertEquals(0.0, e1.getRejectPercentage());
        assertEquals(23, e2.getHour());
        assertEquals(100, e2.getRejectedQty());
        assertEquals(0, e2.getAcceptedQty());
        assertEquals(100.0, e2.getRejectPercentage());
        verify(repository, times(2)).create(any(ProductionEntry.class));
    }

    @Test
    void createEntry_rejectedGreaterThanProduced_throwsValidationException() {
        EntryRequest request = new EntryRequest("IMM-01", "2026-12-03", 8, 50, 51);

        ValidationException ex = assertThrows(ValidationException.class, () -> service.createEntry(request));
        assertTrue(ex.getMessage().contains("rejectedQty must not be greater than producedQty"));
        verifyNoInteractions(repository);
    }

    @Test
    void createEntry_invalidMachineId_throwsValidationException() {
        EntryRequest request = new EntryRequest("IMM-04", "2026-12-03", 8, 100, 5);

        ValidationException ex = assertThrows(ValidationException.class, () -> service.createEntry(request));
        assertTrue(ex.getMessage().contains("machineId must be one of"));
        verifyNoInteractions(repository);
    }

    @Test
    void createEntry_invalidHour_throwsValidationException() {
        EntryRequest negativeHour = new EntryRequest("IMM-01", "2026-12-03", -1, 100, 5);
        EntryRequest tooHighHour = new EntryRequest("IMM-01", "2026-12-03", 24, 100, 5);

        assertThrows(ValidationException.class, () -> service.createEntry(negativeHour));
        assertThrows(ValidationException.class, () -> service.createEntry(tooHighHour));
        verifyNoInteractions(repository);
    }

    @Test
    void createEntry_negativeQuantities_throwsValidationException() {
        EntryRequest negProduced = new EntryRequest("IMM-01", "2026-12-03", 5, -1, 0);
        EntryRequest negRejected = new EntryRequest("IMM-01", "2026-12-03", 5, 10, -2);

        assertThrows(ValidationException.class, () -> service.createEntry(negProduced));
        assertThrows(ValidationException.class, () -> service.createEntry(negRejected));
        verifyNoInteractions(repository);
    }

    @Test
    void createEntry_invalidDateFormatOrCalendarDate_throwsValidationException() {
        EntryRequest wrongFormat = new EntryRequest("IMM-01", "12/03/2026", 5, 10, 0);
        EntryRequest impossibleDate = new EntryRequest("IMM-01", "2026-02-30", 5, 10, 0);
        EntryRequest missingDate = new EntryRequest("IMM-01", "", 5, 10, 0);

        assertThrows(ValidationException.class, () -> service.createEntry(wrongFormat));
        assertThrows(ValidationException.class, () -> service.createEntry(impossibleDate));
        assertThrows(ValidationException.class, () -> service.createEntry(missingDate));
        verifyNoInteractions(repository);
    }

    @Test
    void createEntry_missingRequiredFields_throwsValidationException() {
        EntryRequest empty = new EntryRequest(null, null, null, null, null);

        ValidationException ex = assertThrows(ValidationException.class, () -> service.createEntry(empty));
        assertEquals(5, ex.getDetails().size());
        verifyNoInteractions(repository);
    }

    @Test
    void createEntry_duplicateSlot_propagatesConflictException() {
        EntryRequest request = new EntryRequest("IMM-01", "2026-12-03", 10, 500, 12);
        doThrow(new ConflictException("Duplicate slot")).when(repository).create(any());

        assertThrows(ConflictException.class, () -> service.createEntry(request));
    }

    @Test
    void getEntries_validParams_returnsRepositoryEntries() {
        List<ProductionEntry> expected = List.of(
                new ProductionEntry("id-1", "IMM-01", "2026-12-03", 8, 200, 4),
                new ProductionEntry("id-2", "IMM-01", "2026-12-03", 10, 300, 5)
        );
        when(repository.findByMachineAndDate("IMM-01", "2026-12-03")).thenReturn(expected);

        List<ProductionEntry> actual = service.getEntries("IMM-01", "2026-12-03");

        assertEquals(2, actual.size());
        verify(repository).findByMachineAndDate("IMM-01", "2026-12-03");
    }

    @Test
    void getEntries_missingParams_throwsValidationException() {
        assertThrows(ValidationException.class, () -> service.getEntries(null, "2026-12-03"));
        assertThrows(ValidationException.class, () -> service.getEntries("IMM-01", null));
        verifyNoInteractions(repository);
    }

    @Test
    void updateEntry_existingEntry_updatesFullEntry() {
        ProductionEntry existing = new ProductionEntry("entry-123", "IMM-01", "2026-12-03", 10, 500, 12);
        EntryRequest request = new EntryRequest("IMM-02", "2026-12-04", 11, 600, 10);
        when(repository.findById("entry-123")).thenReturn(Optional.of(existing));

        ProductionEntry result = service.updateEntry("entry-123", request);

        ArgumentCaptor<ProductionEntry> updatedCaptor = ArgumentCaptor.forClass(ProductionEntry.class);
        verify(repository).update(eq(existing), updatedCaptor.capture());

        ProductionEntry saved = updatedCaptor.getValue();
        assertEquals("entry-123", saved.getEntryId());
        assertEquals("IMM-02", saved.getMachineId());
        assertEquals("2026-12-04", saved.getShiftDate());
        assertEquals(11, saved.getHour());
        assertEquals(600, saved.getProducedQty());
        assertEquals(10, saved.getRejectedQty());
        assertEquals(saved.getMachineId(), result.getMachineId());
    }

    @Test
    void updateEntry_missingEntry_throwsNotFoundException() {
        EntryRequest request = new EntryRequest("IMM-01", "2026-12-03", 10, 500, 12);
        when(repository.findById("missing-id")).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class, () -> service.updateEntry("missing-id", request));
        verify(repository, never()).update(any(), any());
    }

    @Test
    void deleteEntry_existingEntry_deletesEntry() {
        ProductionEntry existing = new ProductionEntry("entry-123", "IMM-01", "2026-12-03", 10, 500, 12);
        when(repository.findById("entry-123")).thenReturn(Optional.of(existing));

        service.deleteEntry("entry-123");

        verify(repository).delete(existing);
    }

    @Test
    void deleteEntry_missingEntry_throwsNotFoundException() {
        when(repository.findById("missing-id")).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class, () -> service.deleteEntry("missing-id"));
        verify(repository, never()).delete(any());
    }
}
