import { Component, OnDestroy, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Subject, Subscription, catchError, forkJoin, interval, merge, of, startWith, switchMap } from 'rxjs';
import { Application, ApplicationRequest, Status, UptimeSummary } from '../../models/application';
import { StatusEvent } from '../../models/status-event';
import { ApplicationService } from '../../services/application.service';
import { AuthService } from '../../services/auth.service';
import { SystemService } from '../../services/system.service';
import { ToastService } from '../../services/toast.service';
import { eventTime, relativeTime } from '../../utils/format';
import { StatusSummaryComponent } from '../status-summary/status-summary.component';
import { HostMetricsComponent } from '../host-metrics/host-metrics.component';
import { DockerContainersComponent, TrackRequest } from '../docker-containers/docker-containers.component';
import { ApplicationFormComponent } from '../application-form/application-form.component';
import { UptimeStripComponent } from '../uptime-strip/uptime-strip.component';
import { RecentEventsComponent } from '../recent-events/recent-events.component';
import { ServerChecksComponent } from '../server-checks/server-checks.component';

type SortColumn = 'name' | 'status' | 'uptime';

/** Matches the backend's health-check interval; refreshing faster just repeats data. */
const POLL_INTERVAL_MS = 30_000;
/** Matches app.health-check.slow-ms on the backend. */
export const SLOW_RESPONSE_MS = 2000;

/** Worst first, so sorting by status surfaces problems. */
const STATUS_RANK: Record<Status, number> = { STOPPED: 0, DEGRADED: 1, UNKNOWN: 2, RUNNING: 3 };

const EMPTY_STRIP: (Status | null)[] = new Array(48).fill(null);

const NEW_APPLICATION: ApplicationRequest = {
  name: '',
  description: '',
  port: 0,
  checkType: 'HTTP',
  healthPath: '/',
  healthyStatusCodes: ''
};

@Component({
  selector: 'app-application-list',
  standalone: true,
  imports: [
    CommonModule,
    FormsModule,
    RouterLink,
    StatusSummaryComponent,
    HostMetricsComponent,
    DockerContainersComponent,
    ApplicationFormComponent,
    UptimeStripComponent,
    RecentEventsComponent,
    ServerChecksComponent
  ],
  templateUrl: './application-list.component.html',
  styleUrl: './application-list.component.css'
})
export class ApplicationListComponent implements OnInit, OnDestroy {

  readonly slowResponseMs = SLOW_RESPONSE_MS;

  applications: Application[] = [];
  uptime: UptimeSummary[] = [];
  recentEvents: StatusEvent[] = [];
  loading = false;
  errorMessage = '';

  /** null = not known yet (or signed out). */
  alertsEnabled: boolean | null = null;
  sendingTestAlert = false;

  searchTerm = '';
  sortColumn: SortColumn = 'name';
  sortDirection: 'asc' | 'desc' = 'asc';

  expandedId: number | null = null;
  historyEvents: StatusEvent[] = [];
  historyLoading = false;
  checkingId: number | null = null;

  /** Add/edit dialog state. formMode null = closed. */
  formMode: 'add' | 'edit' | null = null;
  formValue: ApplicationRequest = { ...NEW_APPLICATION };
  editingId: number | null = null;
  saving = false;

  /** Ticks every few seconds so "Last check 12s ago" stays current. */
  now = Date.now();

  private refresh$ = new Subject<void>();
  private subscriptions = new Subscription();

  constructor(
    private applicationService: ApplicationService,
    private systemService: SystemService,
    public authService: AuthService,
    private toastService: ToastService
  ) { }

  ngOnInit(): void {

    this.subscriptions.add(
      merge(interval(POLL_INTERVAL_MS), this.refresh$).pipe(
        startWith(0),
        switchMap(() => {
          this.loading = true;
          return forkJoin({
            applications: this.applicationService.getApplications().pipe(catchError(() => of(null))),
            uptime: this.applicationService.getUptime().pipe(catchError(() => of([] as UptimeSummary[]))),
            events: this.applicationService.getRecentEvents().pipe(catchError(() => of([] as StatusEvent[])))
          });
        })
      ).subscribe(({ applications, uptime, events }) => {
        this.loading = false;
        if (applications === null) {
          this.errorMessage = 'Could not load applications. Is the backend running?';
          return;
        }
        this.errorMessage = '';
        this.applications = applications;
        this.uptime = uptime;
        this.recentEvents = events;
      })
    );

    this.subscriptions.add(interval(5000).subscribe(() => this.now = Date.now()));

    // Notification status is admin-only, so (re)check it whenever someone signs in.
    this.subscriptions.add(
      this.authService.currentUser$.pipe(
        switchMap(user => user
          ? this.systemService.getAlertStatus().pipe(catchError(() => of(null)))
          : of(null))
      ).subscribe(status => this.alertsEnabled = status ? status.enabled : null)
    );
  }

  ngOnDestroy(): void {
    this.subscriptions.unsubscribe();
  }

  loadApplications(): void {
    this.refresh$.next();
  }

  // ---- derived view data ----

  get visibleApplications(): Application[] {

    const term = this.searchTerm.trim().toLowerCase();
    const filtered = term
      ? this.applications.filter(app =>
          app.name.toLowerCase().includes(term) ||
          (app.description ?? '').toLowerCase().includes(term))
      : this.applications;

    const direction = this.sortDirection === 'asc' ? 1 : -1;
    return [...filtered].sort((a, b) => direction * this.compare(a, b));
  }

  private compare(a: Application, b: Application): number {
    switch (this.sortColumn) {
      case 'status':
        return STATUS_RANK[a.status] - STATUS_RANK[b.status] || a.name.localeCompare(b.name);
      case 'uptime':
        return (this.uptimeOf(a) ?? -1) - (this.uptimeOf(b) ?? -1) || a.name.localeCompare(b.name);
      default:
        return a.name.localeCompare(b.name);
    }
  }

  sortBy(column: SortColumn): void {
    if (this.sortColumn === column) {
      this.sortDirection = this.sortDirection === 'asc' ? 'desc' : 'asc';
    } else {
      this.sortColumn = column;
      this.sortDirection = 'asc';
    }
  }

  sortIndicator(column: SortColumn): string {
    return this.sortColumn !== column ? '' : this.sortDirection === 'asc' ? '▲' : '▼';
  }

  get trackedPorts(): number[] {
    return this.applications.map(app => app.port);
  }

  /** Most recent check across all apps, for the header. */
  get lastCheckedLabel(): string {
    const latest = this.applications
      .map(app => app.lastCheckedAt)
      .filter((iso): iso is string => !!iso)
      .sort()
      .pop();
    return latest ? `Last check ${relativeTime(latest, this.now)}` : 'Not checked yet';
  }

  stripFor(app: Application): (Status | null)[] {
    return this.uptime.find(u => u.applicationId === app.id)?.last24h ?? EMPTY_STRIP;
  }

  uptimeOf(app: Application): number | null {
    return this.uptime.find(u => u.applicationId === app.id)?.uptimePercent7d ?? null;
  }

  checkLabel(app: Application): string {
    if (app.checkType !== 'HTTP') return 'TCP';
    const codes = app.healthyStatusCodes ? ` → ${app.healthyStatusCodes}` : '';
    return `HTTP ${app.healthPath || '/'}${codes}`;
  }

  relative(iso: string | null | undefined): string {
    return relativeTime(iso, this.now);
  }

  eventTime(iso: string): string {
    return eventTime(iso);
  }

  // ---- row expansion ----

  toggleExpanded(app: Application): void {
    if (this.expandedId === app.id) {
      this.expandedId = null;
      return;
    }
    this.expandedId = app.id ?? null;
    this.loadHistory(app.id!);
  }

  private loadHistory(id: number): void {
    this.historyEvents = [];
    this.historyLoading = true;
    this.applicationService.getHistory(id).subscribe({
      next: events => {
        this.historyEvents = events;
        this.historyLoading = false;
      },
      error: () => this.historyLoading = false
    });
  }

  // ---- actions ----

  checkNow(app: Application): void {
    this.checkingId = app.id!;
    this.applicationService.checkNow(app.id!).subscribe({
      next: updated => {
        this.checkingId = null;
        this.applications = this.applications.map(a => a.id === updated.id ? updated : a);
        this.toastService.info(`${updated.name} is ${updated.status.toLowerCase()}.`);
        this.loadHistory(updated.id!);
        this.loadApplications();
      },
      error: err => {
        this.checkingId = null;
        this.toastService.error(this.extractError(err, 'Could not run the check.'));
      }
    });
  }

  openAdd(prefill: Partial<ApplicationRequest> = {}): void {
    this.formValue = { ...NEW_APPLICATION, ...prefill };
    this.editingId = null;
    this.formMode = 'add';
  }

  onTrack(request: TrackRequest): void {
    this.openAdd({ name: request.name, port: request.port });
  }

  openEdit(app: Application): void {
    this.formValue = {
      name: app.name,
      description: app.description ?? '',
      port: app.port,
      checkType: app.checkType ?? 'TCP',
      healthPath: app.healthPath ?? '',
      healthyStatusCodes: app.healthyStatusCodes ?? ''
    };
    this.editingId = app.id ?? null;
    this.formMode = 'edit';
  }

  closeForm(): void {
    this.formMode = null;
    this.saving = false;
  }

  saveForm(request: ApplicationRequest): void {

    this.saving = true;
    const editing = this.formMode === 'edit' && this.editingId != null;
    const call = editing
      ? this.applicationService.updateApplication(this.editingId!, request)
      : this.applicationService.addApplication(request);

    call.subscribe({
      next: () => {
        this.closeForm();
        this.loadApplications();
        this.toastService.success(editing ? 'Application updated.' : 'Application added. First check within 30s.');
      },
      error: err => {
        this.saving = false;
        this.toastService.error(this.extractError(err, editing ? 'Could not update application.' : 'Could not add application.'));
      }
    });
  }

  deleteApplication(app: Application): void {
    if (!confirm(`Delete ${app.name}? Its status history is kept.`)) {
      return;
    }
    this.applicationService.deleteApplication(app.id!).subscribe({
      next: () => {
        this.expandedId = null;
        this.loadApplications();
        this.toastService.success('Application deleted.');
      },
      error: err => this.toastService.error(this.extractError(err, 'Could not delete application.'))
    });
  }

  sendTestAlert(): void {
    this.sendingTestAlert = true;
    this.systemService.sendTestAlert().subscribe({
      next: () => {
        this.sendingTestAlert = false;
        this.toastService.success('Test alert sent. Check your ntfy app.');
      },
      error: err => {
        this.sendingTestAlert = false;
        this.toastService.error(this.extractError(err, 'Could not send a test alert.'));
      }
    });
  }

  private extractError(err: any, fallback: string): string {
    return err?.error?.message ?? fallback;
  }
}
