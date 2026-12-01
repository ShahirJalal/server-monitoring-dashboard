import { Component, Input } from '@angular/core';
import { CommonModule } from '@angular/common';
import { StatusEvent } from '../../models/status-event';
import { eventTime } from '../../utils/format';

@Component({
  selector: 'app-recent-events',
  standalone: true,
  imports: [CommonModule],
  template: `
    <div class="card p-3 mb-4">
      <h5>Recent events</h5>
      <div class="text-muted small" *ngIf="events.length === 0">
        No status changes recorded yet.
      </div>
      <ul class="timeline" *ngIf="events.length > 0">
        <li *ngFor="let event of events.slice(0, limit)">
          <time [attr.datetime]="event.occurredAt">{{ time(event.occurredAt) }}</time>
          <span>
            <span class="dot dot-{{ event.newStatus }}"></span>
            <strong>{{ event.applicationName }}</strong> {{ describe(event) }}
            <span class="text-muted small d-block" *ngIf="event.detail">{{ event.detail }}</span>
          </span>
        </li>
      </ul>
    </div>
  `
})
export class RecentEventsComponent {

  @Input() events: StatusEvent[] = [];
  @Input() limit = 8;

  time(iso: string): string {
    return eventTime(iso);
  }

  describe(event: StatusEvent): string {
    const status = event.newStatus.toLowerCase();
    if (event.oldStatus === 'UNKNOWN') return `discovered, ${status}`;
    if (event.newStatus === 'RUNNING') return 'running again';
    return status;
  }
}
