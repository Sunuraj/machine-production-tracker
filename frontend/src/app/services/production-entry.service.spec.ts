import { TestBed } from '@angular/core/testing';
import { HttpClientTestingModule, HttpTestingController } from '@angular/common/http/testing';
import { ProductionEntryService } from './production-entry.service';
import { environment } from '../../environments/environment';
import { EntryRequest, ProductionEntry } from '../models/production-entry.model';

describe('ProductionEntryService', () => {
  let service: ProductionEntryService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [HttpClientTestingModule]
    });
    service = TestBed.inject(ProductionEntryService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('should fetch entries by machineId and date', () => {
    const mockEntries: ProductionEntry[] = [
      { entryId: '1', machineId: 'IMM-01', shiftDate: '2026-12-03', hour: 8, producedQty: 100, rejectedQty: 2 }
    ];

    service.getEntries('IMM-01', '2026-12-03').subscribe(entries => {
      expect(entries.length).toBe(1);
      expect(entries[0].entryId).toBe('1');
    });

    const req = httpMock.expectOne(`${environment.apiBaseUrl}/entries?machineId=IMM-01&date=2026-12-03`);
    expect(req.request.method).toBe('GET');
    req.flush(mockEntries);
  });

  it('should fetch entries across machines and dates using getEntriesForMachinesAndDates', () => {
    service.getEntriesForMachinesAndDates(['IMM-01', 'IMM-02'], ['2026-12-03']).subscribe(entries => {
      expect(entries.length).toBe(2);
    });

    const req1 = httpMock.expectOne(`${environment.apiBaseUrl}/entries?machineId=IMM-01&date=2026-12-03`);
    const req2 = httpMock.expectOne(`${environment.apiBaseUrl}/entries?machineId=IMM-02&date=2026-12-03`);
    req1.flush([{ entryId: '1', machineId: 'IMM-01', shiftDate: '2026-12-03', hour: 8, producedQty: 100, rejectedQty: 2 }]);
    req2.flush([{ entryId: '2', machineId: 'IMM-02', shiftDate: '2026-12-03', hour: 9, producedQty: 120, rejectedQty: 4 }]);
  });

  it('should create an entry via POST', () => {
    const payload: EntryRequest = {
      machineId: 'IMM-01',
      shiftDate: '2026-12-03',
      hour: 9,
      producedQty: 100,
      rejectedQty: 5
    };
    const created: ProductionEntry = { entryId: 'uuid-1', ...payload };

    service.createEntry(payload).subscribe(result => {
      expect(result.entryId).toBe('uuid-1');
    });

    const req = httpMock.expectOne(`${environment.apiBaseUrl}/entries`);
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual(payload);
    req.flush(created, { status: 201, statusText: 'Created' });
  });

  it('should update an entry via PUT', () => {
    const payload: EntryRequest = {
      machineId: 'IMM-02',
      shiftDate: '2026-12-03',
      hour: 10,
      producedQty: 200,
      rejectedQty: 10
    };
    const updated: ProductionEntry = { entryId: 'uuid-1', ...payload };

    service.updateEntry('uuid-1', payload).subscribe(result => {
      expect(result.machineId).toBe('IMM-02');
    });

    const req = httpMock.expectOne(`${environment.apiBaseUrl}/entries/uuid-1`);
    expect(req.request.method).toBe('PUT');
    expect(req.request.body).toEqual(payload);
    req.flush(updated);
  });

  it('should delete an entry via DELETE', () => {
    service.deleteEntry('uuid-1').subscribe(result => {
      expect(result.entryId).toBe('uuid-1');
    });

    const req = httpMock.expectOne(`${environment.apiBaseUrl}/entries/uuid-1`);
    expect(req.request.method).toBe('DELETE');
    req.flush({ message: 'Production entry deleted successfully.', entryId: 'uuid-1' });
  });

  it('should surface backend JSON error messages', () => {
    const payload: EntryRequest = {
      machineId: 'IMM-01',
      shiftDate: '2026-12-03',
      hour: 10,
      producedQty: 500,
      rejectedQty: 12
    };

    service.createEntry(payload).subscribe({
      next: () => fail('Expected error'),
      error: (err: Error) => {
        expect(err.message).toContain('HTTP 409');
        expect(err.message).toContain('already exists');
      }
    });

    const req = httpMock.expectOne(`${environment.apiBaseUrl}/entries`);
    expect(req.request.method).toBe('POST');
    req.flush(
      { status: 409, error: 'Conflict', message: 'An entry already exists for machine IMM-01 on 2026-12-03 at hour 10.' },
      { status: 409, statusText: 'Conflict' }
    );
  });
});
