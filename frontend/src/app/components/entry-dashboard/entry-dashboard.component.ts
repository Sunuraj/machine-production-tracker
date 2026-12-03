import { Component, EventEmitter, Input, OnChanges, OnInit, Output, SimpleChanges, ViewChild } from '@angular/core';
import { FormBuilder, FormGroup, Validators } from '@angular/forms';
import {
  ALLOWED_MACHINES,
  DashboardSection,
  EntryRequest,
  MachineSummary,
  ProductionEntry
} from '../../models/production-entry.model';
import { ProductionEntryService } from '../../services/production-entry.service';
import { EntryFormComponent } from '../entry-form/entry-form.component';

interface ToastItem {
  id: number;
  type: 'success' | 'error' | 'info';
  text: string;
}

@Component({
  selector: 'app-entry-dashboard',
  templateUrl: './entry-dashboard.component.html',
  styleUrls: ['./entry-dashboard.component.css']
})
export class EntryDashboardComponent implements OnInit, OnChanges {

  @Input() activeSection: DashboardSection = 'overview';
  @Input() externalSearch = '';
  @Output() sectionChange = new EventEmitter<DashboardSection>();

  @ViewChild(EntryFormComponent) entryFormComponent?: EntryFormComponent;

  readonly machines = ALLOWED_MACHINES;
  readonly maxDateRangeDays = 14;

  filterForm!: FormGroup;
  allEntries: ProductionEntry[] = [];
  searchTerm = '';
  hourFilter: number | null = null;
  hourSortAsc = true;

  editingEntry: ProductionEntry | null = null;
  drawerViewOnly = false;
  entryModalOpen = false;
  pendingDeleteEntry: ProductionEntry | null = null;

  loading = false;
  submitting = false;
  deletingId: string | null = null;

  listError: string | null = null;
  formError: string | null = null;
  successMessage: string | null = null;
  toasts: ToastItem[] = [];
  private toastCounter = 0;

  constructor(
    private fb: FormBuilder,
    private productionEntryService: ProductionEntryService
  ) { }

  ngOnInit(): void {
    const today = this.getTodayIsoDate();
    this.filterForm = this.fb.group({
      machineId: ['ALL', [Validators.required]],
      startDate: [today, [Validators.required, Validators.pattern(/^\d{4}-\d{2}-\d{2}$/)]],
      endDate: [today, [Validators.required, Validators.pattern(/^\d{4}-\d{2}-\d{2}$/)]]
    });

    this.loadEntries();
  }

  ngOnChanges(changes: SimpleChanges): void {
    if (changes['externalSearch']) {
      this.searchTerm = this.externalSearch || '';
    }
  }

  get pageTitle(): string {
    switch (this.activeSection) {
      case 'production-log':
        return 'Production Log';
      case 'machine-monitoring':
        return 'Machine Monitoring';
      case 'analytics':
        return 'Production Analytics';
      case 'reports':
        return 'Production Reports';
      default:
        return 'Production Overview';
    }
  }

  get currentFormattedDate(): string {
    return new Intl.DateTimeFormat('en-US', {
      weekday: 'long',
      year: 'numeric',
      month: 'long',
      day: 'numeric'
    }).format(new Date());
  }

  get selectedMachineFilter(): string {
    return this.filterForm?.get('machineId')?.value || 'ALL';
  }

  get selectedMachineLabel(): string {
    return this.selectedMachineFilter === 'ALL' ? 'All Machines (IMM-01 – IMM-03)' : this.selectedMachineFilter;
  }

  get selectedStartDate(): string {
    return this.filterForm?.get('startDate')?.value || this.getTodayIsoDate();
  }

  get selectedEndDate(): string {
    return this.filterForm?.get('endDate')?.value || this.selectedStartDate;
  }

  get defaultFormMachine(): string {
    return this.selectedMachineFilter === 'ALL' ? 'IMM-01' : this.selectedMachineFilter;
  }

  get filteredEntries(): ProductionEntry[] {
    const machineFilter = this.selectedMachineFilter;
    const machineScoped = machineFilter === 'ALL'
      ? this.allEntries
      : this.allEntries.filter(e => e.machineId === machineFilter);

    return this.sortEntries(machineScoped);
  }

  get searchedEntries(): ProductionEntry[] {
    let list = this.filteredEntries;
    if (this.hourFilter !== null) {
      list = list.filter(entry => entry.hour === this.hourFilter);
    }

    const term = this.searchTerm.trim().toLowerCase();
    if (!term) {
      return list;
    }
    return list.filter(entry =>
      entry.machineId.toLowerCase().includes(term) ||
      entry.shiftDate.toLowerCase().includes(term) ||
      String(entry.hour).includes(term) ||
      this.formatHour(entry.hour).toLowerCase().includes(term)
    );
  }

  get totalProduced(): number {
    return this.filteredEntries.reduce((sum, entry) => sum + entry.producedQty, 0);
  }

  get totalRejected(): number {
    return this.filteredEntries.reduce((sum, entry) => sum + entry.rejectedQty, 0);
  }

  get totalAccepted(): number {
    return this.totalProduced - this.totalRejected;
  }

  get totalGood(): number {
    return this.totalAccepted;
  }

  get efficiencyPercent(): string {
    if (this.totalProduced === 0) {
      return '0.0';
    }
    return ((this.totalAccepted / this.totalProduced) * 100).toFixed(1);
  }

  get rejectRatePercent(): string {
    if (this.totalProduced === 0) {
      return '0.0';
    }
    return ((this.totalRejected / this.totalProduced) * 100).toFixed(1);
  }

  get machineSummaries(): MachineSummary[] {
    const dayCount = Math.max(1, this.buildDateRangeList(this.selectedStartDate, this.selectedEndDate).length);
    const totalPossibleHours = dayCount * 24;

    return this.machines.map(machineId => {
      const items = this.allEntries.filter(e => e.machineId === machineId);
      const producedQty = items.reduce((s, e) => s + e.producedQty, 0);
      const rejectedQty = items.reduce((s, e) => s + e.rejectedQty, 0);
      const acceptedQty = producedQty - rejectedQty;
      const loggedHours = items.length;
      const efficiencyPercent = producedQty === 0 ? 0 : Number(((acceptedQty / producedQty) * 100).toFixed(1));
      const rejectPercent = producedQty === 0 ? 0 : Number(((rejectedQty / producedQty) * 100).toFixed(1));
      const coveragePercent = Math.min(100, Math.round((loggedHours / totalPossibleHours) * 100));

      return {
        machineId,
        producedQty,
        acceptedQty,
        rejectedQty,
        loggedHours,
        efficiencyPercent,
        rejectPercent,
        coveragePercent
      };
    });
  }

  get showOverviewSection(): boolean {
    return this.activeSection === 'overview';
  }

  get showMachineMonitoringSection(): boolean {
    return this.activeSection === 'overview' || this.activeSection === 'machine-monitoring';
  }

  get showAnalyticsSection(): boolean {
    return this.activeSection === 'overview' || this.activeSection === 'analytics';
  }

  get showLogSection(): boolean {
    return this.activeSection === 'overview' || this.activeSection === 'production-log';
  }

  get showReportsSection(): boolean {
    return this.activeSection === 'reports';
  }

  loadEntries(): void {
    if (this.filterForm.invalid) {
      this.filterForm.markAllAsTouched();
      return;
    }

    const dates = this.buildDateRangeList(this.selectedStartDate, this.selectedEndDate);
    if (dates.length === 0) {
      this.listError = 'Start date must be on or before end date.';
      this.allEntries = [];
      return;
    }
    if (dates.length > this.maxDateRangeDays) {
      this.listError = `Date range cannot exceed ${this.maxDateRangeDays} days.`;
      return;
    }

    this.loading = true;
    this.listError = null;

    this.productionEntryService.getEntriesForMachinesAndDates(this.machines, dates).subscribe({
      next: entries => {
        this.allEntries = entries;
        this.loading = false;
      },
      error: (err: Error) => {
        this.allEntries = [];
        this.listError = err.message;
        this.loading = false;
        this.pushToast('error', err.message);
      }
    });
  }

  setMachineFilter(machineId: string): void {
    this.filterForm.patchValue({ machineId });
    this.listError = null;
  }

  selectMachineCard(machineId: string): void {
    const nextValue = this.selectedMachineFilter === machineId ? 'ALL' : machineId;
    this.setMachineFilter(nextValue);
  }

  machineChipCode(machineId: string): string {
    return machineId === 'ALL' ? 'ALL' : machineId.replace('IMM-0', 'M');
  }

  onSearchChange(value: string): void {
    this.searchTerm = value;
  }

  toggleHourSort(): void {
    this.hourSortAsc = !this.hourSortAsc;
  }

  filterByEntryHour(entry: ProductionEntry): void {
    this.hourFilter = this.hourFilter === entry.hour ? null : entry.hour;
    const msg = this.hourFilter === null
      ? 'Cleared hour filter.'
      : `Filtering log by ${this.formatHour(entry.hour)}.`;
    this.pushToast('info', msg);
  }

  clearHourFilter(): void {
    this.hourFilter = null;
  }

  openCreateModal(): void {
    this.editingEntry = null;
    this.drawerViewOnly = false;
    this.formError = null;
    this.entryModalOpen = true;
  }

  onViewEntry(entry: ProductionEntry): void {
    this.formError = null;
    this.editingEntry = { ...entry };
    this.drawerViewOnly = true;
    this.entryModalOpen = true;
  }

  onEditEntry(entry: ProductionEntry): void {
    this.formError = null;
    this.successMessage = null;
    this.editingEntry = { ...entry };
    this.drawerViewOnly = false;
    this.entryModalOpen = true;
  }

  switchDrawerToEdit(): void {
    this.drawerViewOnly = false;
  }

  onCancelEdit(): void {
    this.editingEntry = null;
    this.drawerViewOnly = false;
    this.formError = null;
    this.entryModalOpen = false;
  }

  onClearFormError(): void {
    this.formError = null;
  }

  onSaveEntry(event: { entryId: string | null; payload: EntryRequest }): void {
    this.submitting = true;
    this.formError = null;
    this.successMessage = null;

    if (event.entryId === null) {
      this.productionEntryService.createEntry(event.payload).subscribe({
        next: created => {
          this.submitting = false;
          this.entryModalOpen = false;
          this.successMessage = `Created entry for ${created.machineId} on ${created.shiftDate} (Hour ${created.hour}).`;
          this.pushToast('success', this.successMessage);
          this.entryFormComponent?.resetToDefaults();
          this.syncDatesIfOutsideRange(created.shiftDate);
          this.loadEntries();
        },
        error: (err: Error) => {
          this.submitting = false;
          this.formError = err.message;
          this.pushToast('error', err.message);
        }
      });
    } else {
      this.productionEntryService.updateEntry(event.entryId, event.payload).subscribe({
        next: updated => {
          this.submitting = false;
          this.editingEntry = null;
          this.drawerViewOnly = false;
          this.entryModalOpen = false;
          this.successMessage = `Updated entry for ${updated.machineId} on ${updated.shiftDate} (Hour ${updated.hour}).`;
          this.pushToast('success', this.successMessage);
          this.entryFormComponent?.resetToDefaults();
          this.syncDatesIfOutsideRange(updated.shiftDate);
          this.loadEntries();
        },
        error: (err: Error) => {
          this.submitting = false;
          this.formError = err.message;
          this.pushToast('error', err.message);
        }
      });
    }
  }

  requestDeleteEntry(entry: ProductionEntry): void {
    this.pendingDeleteEntry = entry;
  }

  cancelDelete(): void {
    this.pendingDeleteEntry = null;
  }

  confirmDelete(): void {
    if (!this.pendingDeleteEntry) {
      return;
    }
    const target = this.pendingDeleteEntry;
    this.pendingDeleteEntry = null;
    this.onDeleteEntry(target);
  }

  onDeleteEntry(entry: ProductionEntry): void {
    this.listError = null;
    this.successMessage = null;
    this.deletingId = entry.entryId;

    this.productionEntryService.deleteEntry(entry.entryId).subscribe({
      next: () => {
        this.deletingId = null;
        if (this.editingEntry && this.editingEntry.entryId === entry.entryId) {
          this.editingEntry = null;
          this.entryModalOpen = false;
        }
        this.successMessage = `Deleted entry for ${entry.machineId} on ${entry.shiftDate} (Hour ${entry.hour}).`;
        this.pushToast('success', this.successMessage);
        this.loadEntries();
      },
      error: (err: Error) => {
        this.deletingId = null;
        this.listError = err.message;
        this.pushToast('error', err.message);
      }
    });
  }

  dismissToast(id: number): void {
    this.toasts = this.toasts.filter(t => t.id !== id);
  }

  exportReportCsv(): void {
    const header = ['Entry ID', 'Machine', 'Shift Date', 'Hour', 'Produced Qty', 'Rejected Qty', 'Accepted Qty', 'Reject %'];
    const rows = this.filteredEntries.map(e => [
      e.entryId,
      e.machineId,
      e.shiftDate,
      String(e.hour),
      String(e.producedQty),
      String(e.rejectedQty),
      String(this.entryAcceptedQty(e)),
      this.entryRejectRate(e)
    ]);

    const csv = [header, ...rows].map(r => r.join(',')).join('\n');
    const blob = new Blob([csv], { type: 'text/csv;charset=utf-8;' });
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = `production-report-${this.selectedStartDate}-to-${this.selectedEndDate}.csv`;
    link.click();
    URL.revokeObjectURL(url);
    this.pushToast('info', 'Exported production CSV report.');
  }

  formatHour(hour: number): string {
    const padded = hour < 10 ? `0${hour}` : `${hour}`;
    return `${padded}:00`;
  }

  entryAcceptedQty(entry: ProductionEntry): number {
    return entry.acceptedQty !== undefined ? entry.acceptedQty : (entry.producedQty - entry.rejectedQty);
  }

  entryRejectRate(entry: ProductionEntry): string {
    if (entry.producedQty === 0) {
      return '0.0';
    }
    return ((entry.rejectedQty / entry.producedQty) * 100).toFixed(1);
  }

  entryQualityStatus(entry: ProductionEntry): { label: string; cssClass: string } {
    if (entry.producedQty === 0) {
      return { label: 'Zero Output', cssClass: 'status-neutral' };
    }
    const rate = (entry.rejectedQty / entry.producedQty) * 100;
    if (rate > 15) {
      return { label: 'High Reject', cssClass: 'status-danger' };
    }
    if (rate > 5) {
      return { label: 'Watch', cssClass: 'status-warning' };
    }
    return { label: 'Healthy', cssClass: 'status-success' };
  }

  private pushToast(type: 'success' | 'error' | 'info', text: string): void {
    const id = ++this.toastCounter;
    this.toasts.push({ id, type, text });
    setTimeout(() => this.dismissToast(id), 4500);
  }

  private sortEntries(entries: ProductionEntry[]): ProductionEntry[] {
    return [...entries].sort((a, b) => {
      const dateCmp = a.shiftDate.localeCompare(b.shiftDate);
      if (dateCmp !== 0) {
        return this.hourSortAsc ? dateCmp : -dateCmp;
      }
      const hourCmp = a.hour - b.hour;
      if (hourCmp !== 0) {
        return this.hourSortAsc ? hourCmp : -hourCmp;
      }
      return a.machineId.localeCompare(b.machineId);
    });
  }

  private syncDatesIfOutsideRange(shiftDate: string): void {
    if (shiftDate < this.selectedStartDate || shiftDate > this.selectedEndDate) {
      this.filterForm.patchValue({
        startDate: shiftDate,
        endDate: shiftDate
      });
    }
  }

  private buildDateRangeList(startIso: string, endIso: string): string[] {
    if (!startIso || !endIso || startIso > endIso) {
      return [];
    }
    const dates: string[] = [];
    const current = new Date(`${startIso}T00:00:00`);
    const end = new Date(`${endIso}T00:00:00`);

    while (current <= end && dates.length <= this.maxDateRangeDays) {
      const y = current.getFullYear();
      const m = String(current.getMonth() + 1).padStart(2, '0');
      const d = String(current.getDate()).padStart(2, '0');
      dates.push(`${y}-${m}-${d}`);
      current.setDate(current.getDate() + 1);
    }
    return dates;
  }

  private getTodayIsoDate(): string {
    const now = new Date();
    const year = now.getFullYear();
    const month = String(now.getMonth() + 1).padStart(2, '0');
    const day = String(now.getDate()).padStart(2, '0');
    return `${year}-${month}-${day}`;
  }
}
