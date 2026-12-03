import {
  AfterViewInit,
  Component,
  ElementRef,
  Input,
  OnChanges,
  OnDestroy,
  SimpleChanges,
  ViewChild
} from '@angular/core';
import { Chart, registerables } from 'chart.js';
import { MachineSummary, ProductionEntry } from '../../models/production-entry.model';

Chart.register(...registerables);

@Component({
  selector: 'app-production-analytics',
  templateUrl: './production-analytics.component.html',
  styleUrls: ['./production-analytics.component.css']
})
export class ProductionAnalyticsComponent implements AfterViewInit, OnChanges, OnDestroy {

  @Input() filteredEntries: ProductionEntry[] = [];
  @Input() machineSummaries: MachineSummary[] = [];
  @Input() selectedMachineLabel = 'All Machines';

  @ViewChild('hourlyTrendCanvas') hourlyTrendCanvas?: ElementRef<HTMLCanvasElement>;
  @ViewChild('acceptedRejectedCanvas') acceptedRejectedCanvas?: ElementRef<HTMLCanvasElement>;
  @ViewChild('machineComparisonCanvas') machineComparisonCanvas?: ElementRef<HTMLCanvasElement>;
  @ViewChild('rejectionRateCanvas') rejectionRateCanvas?: ElementRef<HTMLCanvasElement>;

  private viewReady = false;
  private charts: Chart[] = [];

  ngAfterViewInit(): void {
    this.viewReady = true;
    this.renderCharts();
  }

  ngOnChanges(changes: SimpleChanges): void {
    if (this.viewReady && (changes['filteredEntries'] || changes['machineSummaries'])) {
      this.renderCharts();
    }
  }

  ngOnDestroy(): void {
    this.destroyCharts();
  }

  get hasFilteredEntries(): boolean {
    return this.filteredEntries.length > 0;
  }

  get hasAnyMachineData(): boolean {
    return this.machineSummaries.some(m => m.producedQty > 0 || m.loggedHours > 0);
  }

  private renderCharts(): void {
    this.destroyCharts();
    this.renderHourlyTrendChart();
    this.renderAcceptedVsRejectedChart();
    this.renderMachineComparisonChart();
    this.renderRejectionRateChart();
  }

  private destroyCharts(): void {
    for (const chart of this.charts) {
      chart.destroy();
    }
    this.charts = [];
  }

  private aggregateByHour(): { labels: string[]; produced: number[]; accepted: number[]; rejectRates: number[] } {
    const byHour = new Map<number, { produced: number; rejected: number }>();
    for (const entry of this.filteredEntries) {
      const current = byHour.get(entry.hour) || { produced: 0, rejected: 0 };
      current.produced += entry.producedQty;
      current.rejected += entry.rejectedQty;
      byHour.set(entry.hour, current);
    }

    const sortedHours = Array.from(byHour.keys()).sort((a, b) => a - b);
    const labels: string[] = [];
    const produced: number[] = [];
    const accepted: number[] = [];
    const rejectRates: number[] = [];

    for (const hr of sortedHours) {
      const agg = byHour.get(hr)!;
      const padded = hr < 10 ? `0${hr}:00` : `${hr}:00`;
      labels.push(padded);
      produced.push(agg.produced);
      accepted.push(agg.produced - agg.rejected);
      const rate = agg.produced === 0 ? 0 : Number(((agg.rejected / agg.produced) * 100).toFixed(2));
      rejectRates.push(rate);
    }

    return { labels, produced, accepted, rejectRates };
  }

  private renderHourlyTrendChart(): void {
    const canvas = this.hourlyTrendCanvas?.nativeElement;
    if (!canvas) {
      return;
    }

    const data = this.aggregateByHour();
    const chart = new Chart(canvas, {
      type: 'line',
      data: {
        labels: data.labels,
        datasets: [
          {
            label: 'Produced Qty',
            data: data.produced,
            borderColor: '#DB222A',
            backgroundColor: 'rgba(219, 34, 42, 0.08)',
            fill: true,
            tension: 0.3,
            borderWidth: 2.5,
            pointRadius: 3
          },
          {
            label: 'Accepted Qty',
            data: data.accepted,
            borderColor: '#10B981',
            backgroundColor: 'rgba(16, 185, 129, 0.08)',
            fill: false,
            tension: 0.3,
            borderWidth: 2,
            pointRadius: 3
          }
        ]
      },
      options: {
        responsive: true,
        maintainAspectRatio: false,
        plugins: {
          legend: { position: 'bottom' }
        },
        scales: {
          y: { beginAtZero: true }
        }
      }
    });
    this.charts.push(chart);
  }

  private renderAcceptedVsRejectedChart(): void {
    const canvas = this.acceptedRejectedCanvas?.nativeElement;
    if (!canvas) {
      return;
    }

    const totalProduced = this.filteredEntries.reduce((s, e) => s + e.producedQty, 0);
    const totalRejected = this.filteredEntries.reduce((s, e) => s + e.rejectedQty, 0);
    const totalAccepted = totalProduced - totalRejected;

    const chart = new Chart(canvas, {
      type: 'doughnut',
      data: {
        labels: ['Accepted Qty', 'Rejected Qty'],
        datasets: [
          {
            data: [totalAccepted, totalRejected],
            backgroundColor: ['#10B981', '#EF4444'],
            borderColor: ['#FFFFFF', '#FFFFFF'],
            borderWidth: 2
          }
        ]
      },
      options: {
        responsive: true,
        maintainAspectRatio: false,
        cutout: '62%',
        plugins: {
          legend: { position: 'bottom' }
        }
      }
    });
    this.charts.push(chart);
  }

  private renderMachineComparisonChart(): void {
    const canvas = this.machineComparisonCanvas?.nativeElement;
    if (!canvas) {
      return;
    }

    const labels = this.machineSummaries.map(m => m.machineId);
    const produced = this.machineSummaries.map(m => m.producedQty);
    const accepted = this.machineSummaries.map(m => m.acceptedQty);
    const rejected = this.machineSummaries.map(m => m.rejectedQty);

    const chart = new Chart(canvas, {
      type: 'bar',
      data: {
        labels,
        datasets: [
          {
            label: 'Produced',
            data: produced,
            backgroundColor: '#3B82F6',
            borderRadius: 4
          },
          {
            label: 'Accepted',
            data: accepted,
            backgroundColor: '#10B981',
            borderRadius: 4
          },
          {
            label: 'Rejected',
            data: rejected,
            backgroundColor: '#EF4444',
            borderRadius: 4
          }
        ]
      },
      options: {
        responsive: true,
        maintainAspectRatio: false,
        plugins: {
          legend: { position: 'bottom' }
        },
        scales: {
          y: { beginAtZero: true }
        }
      }
    });
    this.charts.push(chart);
  }

  private renderRejectionRateChart(): void {
    const canvas = this.rejectionRateCanvas?.nativeElement;
    if (!canvas) {
      return;
    }

    const data = this.aggregateByHour();
    const chart = new Chart(canvas, {
      type: 'bar',
      data: {
        labels: data.labels,
        datasets: [
          {
            label: 'Rejection %',
            data: data.rejectRates,
            backgroundColor: 'rgba(239, 68, 68, 0.8)',
            borderColor: '#DC2626',
            borderWidth: 1,
            borderRadius: 4
          }
        ]
      },
      options: {
        responsive: true,
        maintainAspectRatio: false,
        plugins: {
          legend: { position: 'bottom' }
        },
        scales: {
          y: {
            beginAtZero: true,
            suggestedMax: 10
          }
        }
      }
    });
    this.charts.push(chart);
  }
}
