import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ReactiveFormsModule } from '@angular/forms';
import { of, throwError } from 'rxjs';
import { EntryDashboardComponent } from './entry-dashboard.component';
import { EntryFormComponent } from '../entry-form/entry-form.component';
import { ProductionAnalyticsComponent } from '../production-analytics/production-analytics.component';
import { ProductionEntryService } from '../../services/production-entry.service';
import { ProductionEntry } from '../../models/production-entry.model';

describe('EntryDashboardComponent', () => {
  let component: EntryDashboardComponent;
  let fixture: ComponentFixture<EntryDashboardComponent>;
  let serviceSpy: jasmine.SpyObj<ProductionEntryService>;

  const sampleEntries: ProductionEntry[] = [
    { entryId: 'e-1', machineId: 'IMM-01', shiftDate: '2026-12-03', hour: 10, producedQty: 100, rejectedQty: 5 },
    { entryId: 'e-2', machineId: 'IMM-01', shiftDate: '2026-12-03', hour: 8, producedQty: 200, rejectedQty: 10 },
    { entryId: 'e-3', machineId: 'IMM-02', shiftDate: '2026-12-03', hour: 9, producedQty: 300, rejectedQty: 15 }
  ];

  beforeEach(async () => {
    serviceSpy = jasmine.createSpyObj('ProductionEntryService', [
      'getEntries',
      'getEntriesForMachinesAndDates',
      'createEntry',
      'updateEntry',
      'deleteEntry'
    ]);
    serviceSpy.getEntriesForMachinesAndDates.and.returnValue(of(sampleEntries));

    await TestBed.configureTestingModule({
      declarations: [EntryDashboardComponent, EntryFormComponent, ProductionAnalyticsComponent],
      imports: [ReactiveFormsModule],
      providers: [{ provide: ProductionEntryService, useValue: serviceSpy }]
    }).compileComponents();
  });

  beforeEach(() => {
    fixture = TestBed.createComponent(EntryDashboardComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should sort entries by hour and calculate KPI totals and machine summaries', () => {
    expect(component.filteredEntries.length).toBe(3);
    expect(component.filteredEntries[0].hour).toBe(8);
    expect(component.filteredEntries[1].hour).toBe(9);
    expect(component.filteredEntries[2].hour).toBe(10);

    expect(component.totalProduced).toBe(600);
    expect(component.totalRejected).toBe(30);
    expect(component.totalAccepted).toBe(570);
    expect(component.efficiencyPercent).toBe('95.0');
    expect(component.rejectRatePercent).toBe('5.0');

    const imm01 = component.machineSummaries.find(m => m.machineId === 'IMM-01')!;
    const imm03 = component.machineSummaries.find(m => m.machineId === 'IMM-03')!;
    expect(imm01.producedQty).toBe(300);
    expect(imm01.loggedHours).toBe(2);
    expect(imm03.producedQty).toBe(0);
    expect(imm03.loggedHours).toBe(0);
  });

  it('should handle producedQty = 0 without division errors', () => {
    component.allEntries = [
      { entryId: 'e-zero', machineId: 'IMM-01', shiftDate: '2026-12-03', hour: 0, producedQty: 0, rejectedQty: 0 }
    ];

    expect(component.totalProduced).toBe(0);
    expect(component.totalAccepted).toBe(0);
    expect(component.efficiencyPercent).toBe('0.0');
    expect(component.rejectRatePercent).toBe('0.0');
    expect(component.entryRejectRate(component.allEntries[0])).toBe('0.0');
  });

  it('should create an entry via modal and reload entries', () => {
    const created: ProductionEntry = {
      entryId: 'e-4',
      machineId: 'IMM-01',
      shiftDate: '2026-12-03',
      hour: 11,
      producedQty: 150,
      rejectedQty: 3
    };
    serviceSpy.createEntry.and.returnValue(of(created));

    component.openCreateModal();
    expect(component.entryModalOpen).toBeTrue();

    component.onSaveEntry({
      entryId: null,
      payload: { machineId: 'IMM-01', shiftDate: '2026-12-03', hour: 11, producedQty: 150, rejectedQty: 3 }
    });

    expect(serviceSpy.createEntry).toHaveBeenCalled();
    expect(component.entryModalOpen).toBeFalse();
    expect(component.successMessage).toContain('Created entry');
  });

  it('should edit and update an entry', () => {
    const updated: ProductionEntry = {
      entryId: 'e-1',
      machineId: 'IMM-02',
      shiftDate: '2026-12-03',
      hour: 12,
      producedQty: 120,
      rejectedQty: 2
    };
    serviceSpy.updateEntry.and.returnValue(of(updated));

    component.onEditEntry(sampleEntries[0]);
    expect(component.editingEntry?.entryId).toBe('e-1');
    expect(component.entryModalOpen).toBeTrue();

    component.onSaveEntry({
      entryId: 'e-1',
      payload: { machineId: 'IMM-02', shiftDate: '2026-12-03', hour: 12, producedQty: 120, rejectedQty: 2 }
    });

    expect(serviceSpy.updateEntry).toHaveBeenCalledWith('e-1', jasmine.any(Object));
    expect(component.editingEntry).toBeNull();
    expect(component.entryModalOpen).toBeFalse();
    expect(component.successMessage).toContain('Updated entry');
  });

  it('should confirm before deleting an entry and reload list', () => {
    serviceSpy.deleteEntry.and.returnValue(of({ message: 'Deleted', entryId: 'e-1' }));

    component.requestDeleteEntry(sampleEntries[0]);
    expect(component.pendingDeleteEntry?.entryId).toBe('e-1');

    component.confirmDelete();

    expect(serviceSpy.deleteEntry).toHaveBeenCalledWith('e-1');
    expect(component.pendingDeleteEntry).toBeNull();
    expect(component.successMessage).toContain('Deleted entry');
  });

  it('should display API error and preserve modal + form values on failure', () => {
    serviceSpy.createEntry.and.returnValue(throwError(new Error('HTTP 409: Duplicate slot')));
    component.openCreateModal();
    fixture.detectChanges();

    component.entryFormComponent?.entryForm.patchValue({
      machineId: 'IMM-01',
      shiftDate: '2026-12-03',
      hour: 9,
      producedQty: 400,
      rejectedQty: 15
    });

    component.onSaveEntry({
      entryId: null,
      payload: { machineId: 'IMM-01', shiftDate: '2026-12-03', hour: 9, producedQty: 400, rejectedQty: 15 }
    });

    expect(component.formError).toContain('HTTP 409');
    expect(component.entryModalOpen).toBeTrue();
    expect(component.submitting).toBeFalse();
    expect(component.entryFormComponent?.entryForm.value.producedQty).toBe(400);
  });

  it('should open drawer in view-only mode and switch to edit mode', () => {
    component.onViewEntry(sampleEntries[0]);
    expect(component.entryModalOpen).toBeTrue();
    expect(component.drawerViewOnly).toBeTrue();
    expect(component.editingEntry?.entryId).toBe('e-1');

    component.switchDrawerToEdit();
    expect(component.drawerViewOnly).toBeFalse();
  });
});
