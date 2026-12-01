import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { catchError, of } from 'rxjs';
import { StatusEvent } from '../../models/status-event';
import { ApplicationService } from '../../services/application.service';
import { STATUS_LABEL, eventTime } from '../../utils/format';

type EventFilter = 'ALL' | 'PROBLEMS' | 'RECOVERIES';

@Component({
  selector: 'app-events',
  standalone: true,
  imports: [CommonModule],
  template: `
    <div class="page-head">
      <div>
        <h1>Events</h1>
        <p>Every status change in the last 7 days.</p>
      </div>
      <div class="seg" role="group" aria-label="Filter events">
        <button [class.on]="filter === 'ALL'" (click)="filter = 'ALL'">All</button>
        <button [class.on]="filter === 'PROBLEMS'" (click)="filter = 'PROBLEMS'">Problems</button>
        <button [class.on]="filter === 'RECOVERIES'" (click)="filter = 'RECOVERIES'">Recoveries</button>
      </div>
    </div>
    <div class="card">
      <ul class="list">
        @for (event of visible; track event.id) {
          <li>
            <span [class]="'dot ' + event.newStatus"></span>
            <div class="grow">
              <div><b>{{ event.applicationName }}</b>: {{ event.oldStatus === 'UNKNOWN' ? 'first check' : label[event.oldStatus] }} → <span [class]="'pill ' + event.newStatus">{{ label[event.newStatus] }}</span></div>
              @if (event.detail) { <div class="detail">{{ event.detail }}</div> }
            </div>
            <span class="time">{{ time(event.occurredAt) }}</span>
          </li>
        } @empty {
          <li class="muted">{{ events === null ? 'Loading…' : 'No status changes in this period.' }}</li>
        }
      </ul>
    </div>
  `
})
export class EventsComponent implements OnInit {

  readonly label = STATUS_LABEL;
  events: StatusEvent[] | null = null;
  filter: EventFilter = 'ALL';

  constructor(private applicationService: ApplicationService) { }

  ngOnInit(): void {
    this.applicationService.getRecentEvents(168, 500).pipe(catchError(() => of([])))
      .subscribe(events => this.events = events);
  }

  get visible(): StatusEvent[] {
    return (this.events ?? []).filter(e =>
      this.filter === 'ALL'
      || (this.filter === 'PROBLEMS' ? e.newStatus === 'DEGRADED' || e.newStatus === 'STOPPED' : e.newStatus === 'RUNNING'));
  }

  time(iso: string): string {
    return eventTime(iso);
  }
}
