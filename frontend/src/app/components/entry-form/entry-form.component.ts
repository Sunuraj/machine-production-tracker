import { Component, EventEmitter, Input, OnChanges, OnInit, Output, SimpleChanges } from '@angular/core';
import { AbstractControl, FormBuilder, FormGroup, ValidationErrors, Validators } from '@angular/forms';
import { ALLOWED_MACHINES, EntryRequest, ProductionEntry } from '../../models/production-entry.model';

function integerValidator(control: AbstractControl): ValidationErrors | null {
  const val = control.value;
  if (val === null || val === undefined || String(val).trim() === '') {
    return null;
  }
  const parsed = Number(val);
  return Number.isInteger(parsed) ? null : { notInteger: true };
}

function rejectedNotGreaterThanProducedValidator(group: AbstractControl): ValidationErrors | null {
  const producedCtrl = group.get('producedQty');
  const rejectedCtrl = group.get('rejectedQty');
  if (!producedCtrl || !rejectedCtrl) {
    return null;
  }
  const produced = producedCtrl.value;
  const rejected = rejectedCtrl.value;
  if (produced === null || produced === '' || rejected === null || rejected === '') {
    return null;
  }
  return Number(rejected) > Number(produced) ? { rejectedExceedsProduced: true } : null;
}

@Component({
  selector: 'app-entry-form',
  templateUrl: './entry-form.component.html',
  styleUrls: ['./entry-form.component.css']
})
export class EntryFormComponent implements OnInit, OnChanges {

  @Input() editingEntry: ProductionEntry | null = null;
  @Input() viewOnly = false;
  @Input() defaultMachineId = 'IMM-01';
  @Input() defaultShiftDate = '';
  @Input() submitting = false;
  @Input() serverError: string | null = null;

  @Output() saveEntry = new EventEmitter<{ entryId: string | null; payload: EntryRequest }>();
  @Output() cancelEdit = new EventEmitter<void>();
  @Output() clearServerError = new EventEmitter<void>();
  @Output() switchToEdit = new EventEmitter<void>();

  readonly machines = ALLOWED_MACHINES;
  readonly hours = Array.from({ length: 24 }, (_, i) => i);

  entryForm!: FormGroup;

  constructor(private fb: FormBuilder) { }

  ngOnInit(): void {
    const initialMachine = this.machines.includes(this.defaultMachineId) ? this.defaultMachineId : 'IMM-01';
    this.entryForm = this.fb.group({
      machineId: [initialMachine, [Validators.required]],
      shiftDate: [this.defaultShiftDate, [Validators.required, Validators.pattern(/^\d{4}-\d{2}-\d{2}$/)]],
      hour: [0, [Validators.required, Validators.min(0), Validators.max(23), integerValidator]],
      producedQty: [0, [Validators.required, Validators.min(0), integerValidator]],
      rejectedQty: [0, [Validators.required, Validators.min(0), integerValidator]]
    }, { validators: rejectedNotGreaterThanProducedValidator });

    if (this.editingEntry) {
      this.patchFromEditingEntry(this.editingEntry);
    }
    this.syncDisabledState();
  }

  ngOnChanges(changes: SimpleChanges): void {
    if (!this.entryForm) {
      return;
    }

    if (changes['editingEntry']) {
      if (this.editingEntry) {
        this.patchFromEditingEntry(this.editingEntry);
      } else {
        this.resetToDefaults();
      }
    } else if (!this.editingEntry && (changes['defaultMachineId'] || changes['defaultShiftDate'])) {
      const targetMachine = this.machines.includes(this.defaultMachineId) ? this.defaultMachineId : 'IMM-01';
      this.entryForm.patchValue({
        machineId: targetMachine,
        shiftDate: this.defaultShiftDate
      });
    }

    if (changes['viewOnly']) {
      this.syncDisabledState();
    }
  }

  get isEditMode(): boolean {
    return this.editingEntry !== null && !this.viewOnly;
  }

  get drawerTitle(): string {
    if (this.viewOnly) {
      return 'Production Entry Details';
    }
    return this.editingEntry ? 'Update Production Entry' : 'Add Production Entry';
  }

  get liveAcceptedPreview(): number {
    if (!this.entryForm) {
      return 0;
    }
    const raw = this.entryForm.getRawValue();
    const produced = Number(raw.producedQty ?? 0);
    const rejected = Number(raw.rejectedQty ?? 0);
    return Math.max(0, produced - rejected);
  }

  get liveRejectPercentPreview(): string {
    if (!this.entryForm) {
      return '0.0';
    }
    const raw = this.entryForm.getRawValue();
    const produced = Number(raw.producedQty ?? 0);
    const rejected = Number(raw.rejectedQty ?? 0);
    if (produced <= 0) {
      return '0.0';
    }
    return ((rejected / produced) * 100).toFixed(1);
  }

  selectMachineChip(machineId: string): void {
    if (this.viewOnly) {
      return;
    }
    this.entryForm.patchValue({ machineId });
  }

  machineBadgeCode(machineId: string): string {
    return machineId.replace('IMM-0', 'M');
  }

  onSubmit(): void {
    if (this.viewOnly) {
      return;
    }
    if (this.entryForm.invalid) {
      this.entryForm.markAllAsTouched();
      return;
    }

    const raw = this.entryForm.getRawValue();
    const payload: EntryRequest = {
      machineId: raw.machineId,
      shiftDate: raw.shiftDate,
      hour: Number(raw.hour),
      producedQty: Number(raw.producedQty),
      rejectedQty: Number(raw.rejectedQty)
    };

    this.saveEntry.emit({
      entryId: this.editingEntry ? this.editingEntry.entryId : null,
      payload
    });
  }

  onCancel(): void {
    this.resetToDefaults();
    this.cancelEdit.emit();
  }

  onClearForm(): void {
    this.resetToDefaults();
    this.clearServerError.emit();
  }

  onSwitchToEdit(): void {
    this.switchToEdit.emit();
  }

  resetToDefaults(): void {
    const targetMachine = this.machines.includes(this.defaultMachineId) ? this.defaultMachineId : 'IMM-01';
    this.entryForm.reset({
      machineId: targetMachine,
      shiftDate: this.defaultShiftDate,
      hour: 0,
      producedQty: 0,
      rejectedQty: 0
    });
    this.entryForm.markAsPristine();
    this.entryForm.markAsUntouched();
  }

  formatHourLabel(hour: number): string {
    const padded = hour < 10 ? `0${hour}` : `${hour}`;
    return `${padded}:00 (Hour ${hour})`;
  }

  hasError(controlName: string, errorCode: string): boolean {
    const control = this.entryForm.get(controlName);
    return !!(control && control.touched && control.hasError(errorCode));
  }

  private patchFromEditingEntry(entry: ProductionEntry): void {
    this.entryForm.patchValue({
      machineId: entry.machineId,
      shiftDate: entry.shiftDate,
      hour: entry.hour,
      producedQty: entry.producedQty,
      rejectedQty: entry.rejectedQty
    });
    this.entryForm.markAsPristine();
    this.entryForm.markAsUntouched();
  }

  private syncDisabledState(): void {
    if (!this.entryForm) {
      return;
    }
    if (this.viewOnly) {
      this.entryForm.disable({ emitEvent: false });
    } else {
      this.entryForm.enable({ emitEvent: false });
    }
  }
}
