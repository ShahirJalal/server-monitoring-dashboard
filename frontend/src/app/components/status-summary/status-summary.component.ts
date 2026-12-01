import { Component, Input, computed, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { Application, Status, UptimeSummary } from '../../models/application';

interface StatusSlice {
  status: Status;
  label: string;
  count: number;
  percent: number;
}

const ORDER: { status: Status; label: string }[] = [
  { status: 'RUNNING', label: 'Running' },
  { status: 'DEGRADED', label: 'Degraded' },
  { status: 'STOPPED', label: 'Stopped' },
  { status: 'UNKNOWN', label: 'Unknown' },
];

@Component({
  selector: 'app-status-summary',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './status-summary.component.html',
  styleUrl: './status-summary.component.css'
})
export class StatusSummaryComponent {

  private applicationsSignal = signal<Application[]>([]);
  private uptimeSignal = signal<UptimeSummary[]>([]);

  @Input()
  set applications(value: Application[]) {
    this.applicationsSignal.set(value ?? []);
  }

  @Input()
  set uptime(value: UptimeSummary[]) {
    this.uptimeSignal.set(value ?? []);
  }

  total = computed(() => this.applicationsSignal().length);

  private countOf(status: Status): number {
    return this.applicationsSignal().filter(app => app.status === status).length;
  }

  running = computed(() => this.countOf('RUNNING'));
  degraded = computed(() => this.countOf('DEGRADED'));
  stopped = computed(() => this.countOf('STOPPED'));
  unknown = computed(() => this.countOf('UNKNOWN'));

  /** Mean 7-day uptime across apps that have any history; null if none do. */
  averageUptime = computed<number | null>(() => {
    const values = this.uptimeSignal()
      .map(u => u.uptimePercent7d)
      .filter((v): v is number => v != null);
    return values.length === 0 ? null : values.reduce((a, b) => a + b, 0) / values.length;
  });

  /** Drives the segmented proportion bar + legend, in a fixed status order. */
  slices = computed<StatusSlice[]>(() => {
    const total = this.total();
    return ORDER
      .map(({ status, label }) => {
        const count = this.countOf(status);
        return { status, label, count, percent: total === 0 ? 0 : (count / total) * 100 };
      })
      .filter(slice => slice.count > 0);
  });
}
