export const ALLOWED_MACHINES: readonly string[] = ['IMM-01', 'IMM-02', 'IMM-03'];

export type DashboardSection = 'overview' | 'production-log' | 'machine-monitoring' | 'analytics' | 'reports';

export interface ProductionEntry {
  entryId: string;
  machineId: string;
  shiftDate: string;
  hour: number;
  producedQty: number;
  rejectedQty: number;
  acceptedQty?: number;
  rejectPercentage?: number;
}

export interface EntryRequest {
  machineId: string;
  shiftDate: string;
  hour: number;
  producedQty: number;
  rejectedQty: number;
}

export interface ApiErrorResponse {
  status?: number;
  error?: string;
  message?: string;
  details?: string[];
}

export interface MachineSummary {
  machineId: string;
  producedQty: number;
  acceptedQty: number;
  rejectedQty: number;
  loggedHours: number;
  efficiencyPercent: number;
  rejectPercent: number;
  coveragePercent: number;
}
