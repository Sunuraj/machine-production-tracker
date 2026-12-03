import { SimpleChange } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ReactiveFormsModule } from '@angular/forms';
import { EntryFormComponent } from './entry-form.component';

describe('EntryFormComponent', () => {
  let component: EntryFormComponent;
  let fixture: ComponentFixture<EntryFormComponent>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      declarations: [EntryFormComponent],
      imports: [ReactiveFormsModule]
    }).compileComponents();
  });

  beforeEach(() => {
    fixture = TestBed.createComponent(EntryFormComponent);
    component = fixture.componentInstance;
    component.defaultMachineId = 'IMM-01';
    component.defaultShiftDate = '2026-12-03';
    fixture.detectChanges();
  });

  it('should be invalid when rejectedQty exceeds producedQty', () => {
    component.entryForm.patchValue({
      machineId: 'IMM-01',
      shiftDate: '2026-12-03',
      hour: 10,
      producedQty: 50,
      rejectedQty: 60
    });

    expect(component.entryForm.invalid).toBeTrue();
    expect(component.entryForm.hasError('rejectedExceedsProduced')).toBeTrue();
  });

  it('should reject negative and decimal quantities', () => {
    component.entryForm.patchValue({
      producedQty: -5,
      rejectedQty: 1.5
    });

    expect(component.entryForm.get('producedQty')?.hasError('min')).toBeTrue();
    expect(component.entryForm.get('rejectedQty')?.hasError('notInteger')).toBeTrue();
    expect(component.entryForm.invalid).toBeTrue();
  });

  it('should reject invalid hour outside 0 to 23', () => {
    component.entryForm.patchValue({ hour: 24 });
    expect(component.entryForm.get('hour')?.hasError('max')).toBeTrue();

    component.entryForm.patchValue({ hour: -1 });
    expect(component.entryForm.get('hour')?.hasError('min')).toBeTrue();
  });

  it('should emit saveEntry when form is valid', () => {
    spyOn(component.saveEntry, 'emit');

    component.entryForm.patchValue({
      machineId: 'IMM-02',
      shiftDate: '2026-12-03',
      hour: 5,
      producedQty: 100,
      rejectedQty: 5
    });
    component.onSubmit();

    expect(component.saveEntry.emit).toHaveBeenCalledWith({
      entryId: null,
      payload: {
        machineId: 'IMM-02',
        shiftDate: '2026-12-03',
        hour: 5,
        producedQty: 100,
        rejectedQty: 5
      }
    });
  });

  it('should populate form in edit mode and emit clearServerError on Clear Form', () => {
    spyOn(component.clearServerError, 'emit');
    spyOn(component.cancelEdit, 'emit');

    const existing = {
      entryId: 'entry-1',
      machineId: 'IMM-03',
      shiftDate: '2026-12-03',
      hour: 14,
      producedQty: 250,
      rejectedQty: 8
    };
    component.editingEntry = existing;
    component.ngOnChanges({
      editingEntry: new SimpleChange(null, existing, false)
    });

    expect(component.isEditMode).toBeTrue();
    expect(component.entryForm.value.machineId).toBe('IMM-03');
    expect(component.entryForm.value.producedQty).toBe(250);

    component.onClearForm();
    expect(component.clearServerError.emit).toHaveBeenCalled();
    expect(component.entryForm.value.producedQty).toBe(0);

    component.onCancel();
    expect(component.cancelEdit.emit).toHaveBeenCalled();
  });
});
