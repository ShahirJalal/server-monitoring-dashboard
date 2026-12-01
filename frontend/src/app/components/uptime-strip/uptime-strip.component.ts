import { Component, Input } from '@angular/core';
import { CommonModule } from '@angular/common';
import { Status } from '../../models/application';

/** 24 hours as 48 half-hour blocks, oldest on the left. Each shows the worst status seen. */
@Component({
  selector: 'app-uptime-strip',
  standalone: true,
  imports: [CommonModule],
  template: `
    <div class="strip" role="img" [attr.aria-label]="ariaLabel">
      <span *ngFor="let bucket of buckets; let i = index"
            [class]="'dot-' + (bucket ?? 'none')"
            [title]="tooltip(bucket, i)"></span>
    </div>
  `,
  styles: `
    .strip { display: flex; gap: 2px; height: 22px; min-width: 150px; }
    .strip span { flex: 1; min-width: 2px; border-radius: 2px; }
    .strip .dot-none { background: var(--track); }
  `
})
export class UptimeStripComponent {

  @Input() buckets: (Status | null)[] = [];

  get ariaLabel(): string {
    const down = this.buckets.filter(b => b === 'STOPPED').length;
    const degraded = this.buckets.filter(b => b === 'DEGRADED').length;
    if (this.buckets.every(b => b === null)) return 'No data for the last 24 hours';
    return `Last 24 hours: ${down} half-hours with downtime, ${degraded} degraded`;
  }

  tooltip(bucket: Status | null, index: number): string {
    const hoursAgo = (this.buckets.length - index) / 2;
    const span = `${hoursAgo}h – ${hoursAgo - 0.5}h ago`;
    return `${span}: ${bucket === null ? 'no data' : bucket.toLowerCase()}`;
  }
}
