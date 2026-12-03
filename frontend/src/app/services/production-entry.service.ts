import { Injectable } from '@angular/core';
import { HttpClient, HttpErrorResponse, HttpParams } from '@angular/common/http';
import { forkJoin, Observable, of, throwError } from 'rxjs';
import { catchError, map } from 'rxjs/operators';
import { environment } from '../../environments/environment';
import { ApiErrorResponse, EntryRequest, ProductionEntry } from '../models/production-entry.model';

@Injectable({
  providedIn: 'root'
})
export class ProductionEntryService {

  private readonly entriesUrl = `${environment.apiBaseUrl}/entries`;

  constructor(private http: HttpClient) { }

  getEntries(machineId: string, date: string): Observable<ProductionEntry[]> {
    const params = new HttpParams()
      .set('machineId', machineId)
      .set('date', date);

    return this.http.get<ProductionEntry[]>(this.entriesUrl, { params })
      .pipe(catchError(err => this.handleError(err)));
  }

  getEntriesForMachinesAndDates(machines: readonly string[], dates: string[]): Observable<ProductionEntry[]> {
    if (machines.length === 0 || dates.length === 0) {
      return of([]);
    }

    const requests: Observable<ProductionEntry[]>[] = [];
    for (const machineId of machines) {
      for (const date of dates) {
        requests.push(this.getEntries(machineId, date));
      }
    }

    return forkJoin(requests).pipe(
      map(results => results.reduce((acc, list) => acc.concat(list), []))
    );
  }

  createEntry(request: EntryRequest): Observable<ProductionEntry> {
    return this.http.post<ProductionEntry>(this.entriesUrl, request)
      .pipe(catchError(err => this.handleError(err)));
  }

  updateEntry(entryId: string, request: EntryRequest): Observable<ProductionEntry> {
    return this.http.put<ProductionEntry>(`${this.entriesUrl}/${encodeURIComponent(entryId)}`, request)
      .pipe(catchError(err => this.handleError(err)));
  }

  deleteEntry(entryId: string): Observable<{ message: string; entryId: string }> {
    return this.http.delete<{ message: string; entryId: string }>(`${this.entriesUrl}/${encodeURIComponent(entryId)}`)
      .pipe(catchError(err => this.handleError(err)));
  }

  private handleError(error: HttpErrorResponse): Observable<never> {
    let message = 'Unable to reach the backend server. Please verify the Java server is running on port 8080.';

    if (error.error && typeof error.error === 'object') {
      const apiError = error.error as ApiErrorResponse;
      if (apiError.message) {
        message = apiError.message;
      } else if (Array.isArray(apiError.details) && apiError.details.length > 0) {
        message = apiError.details.join(' ');
      }
    } else if (typeof error.error === 'string' && error.error.trim().length > 0) {
      message = error.error;
    } else if (error.status !== 0 && error.message) {
      message = error.message;
    }

    const prefix = error.status ? `HTTP ${error.status}: ` : '';
    return throwError(new Error(`${prefix}${message}`));
  }
}
