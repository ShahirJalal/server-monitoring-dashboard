import { ChangeDetectionStrategy, Component, Input } from '@angular/core';
import { CommonModule } from '@angular/common';
import { Status } from '../../models/application';
import { STATUS_LABEL } from '../../utils/format';

/** 24 hours as 48 half-hour blocks, oldest on the left. Each shows the worst status seen. */
@Component({
  selector: 'app-uptime-strip',
  standalone: true,
  imports: [CommonModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="bars" role="img" [attr.aria-label]="ariaLabel">
      <span *ngFor="let bucket of buckets; let i = index"
            [class]="bucket ? 'b-' + bucket : ''"
            [title]="tooltip(bucket, i)"></span>
    </div>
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
    return `${span}: ${bucket === null ? 'no data' : STATUS_LABEL[bucket]}`;
  }
}
