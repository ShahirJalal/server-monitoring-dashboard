import { Component, OnDestroy, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { Router, RouterLink } from '@angular/router';
import { BehaviorSubject, Subscription, catchError, of, switchMap, timer } from 'rxjs';
import { Application, ResponseRange, ResponseTimes, Status, UptimeSummary } from '../../models/application';
import { StatusEvent } from '../../models/status-event';
import { DockerUsage, HostMetrics, ServerCheck } from '../../models/system';
import { ApplicationService } from '../../services/application.service';
import { AuthService } from '../../services/auth.service';
import { ConfigService } from '../../services/config.service';
import { DashboardData, DashboardDataService } from '../../services/dashboard-data.service';
import { SystemService } from '../../services/system.service';
import { ToastService } from '../../services/toast.service';
import { STATUS_LABEL, formatBytes, formatDuration, relativeTime } from '../../utils/format';
import { IconComponent } from '../../components/icon/icon.component';
import { SparklineComponent } from '../../components/sparkline/sparkline.component';
import { ResponseChartComponent } from '../../components/response-chart/response-chart.component';
import { AppAvatarComponent } from '../../components/app-avatar/app-avatar.component';

/** Build cache size that ServerChecksService starts warning about. */
const BUILD_CACHE_WARN_BYTES = 5 * 1024 ** 3;
const INCIDENT_STATUSES: Status[] = ['DEGRADED', 'STOPPED'];

export interface OverviewStats {
  total: number;
  up: number;
  degraded: number;
  down: number;
  avgUptime: number | null;
  incidents: number;
  ongoing: number;
  /** Per half-hour bucket, oldest first. */
  upSeries: number[];
  uptimeSeries: (number | null)[];
  incidentSeries: number[];
}

/** Everything the stat cards show, from the shared dashboard data. Pure, so it's easy to test. */
export function computeStats(apps: Application[], uptime: UptimeSummary[], events: StatusEvent[], now = Date.now()): OverviewStats {
  const count = (status: Status) => apps.filter(a => a.status === status).length;
  const ids = new Set(apps.map(a => a.id));
  const strips = uptime.filter(u => ids.has(u.applicationId));

  const percents = strips.map(u => u.uptimePercent7d).filter((p): p is number => p !== null);
  const avgUptime = percents.length ? Math.round((percents.reduce((a, b) => a + b, 0) / percents.length) * 100) / 100 : null;

  const buckets = strips[0]?.last24h.length ?? 48;
  const upSeries: number[] = [];
  const uptimeSeries: (number | null)[] = [];
  for (let i = 0; i < buckets; i++) {
    const known = strips.map(u => u.last24h[i]).filter((s): s is Status => s !== null && s !== 'UNKNOWN');
    upSeries.push(known.filter(s => s === 'RUNNING').length);
    uptimeSeries.push(known.length ? (100 * known.filter(s => s !== 'STOPPED').length) / known.length : null);
  }

  // An incident is a move into a bad state; the first check of a new app (UNKNOWN -> x) doesn't count.
  const dayStart = now - 24 * 3600_000;
  const incidentEvents = events.filter(e =>
    ids.has(e.applicationId) && e.oldStatus !== 'UNKNOWN' && INCIDENT_STATUSES.includes(e.newStatus)
    && !INCIDENT_STATUSES.includes(e.oldStatus) && new Date(e.occurredAt).getTime() >= dayStart);
  const incidentSeries = new Array(48).fill(0);
  for (const event of incidentEvents) {
    const index = Math.min(47, Math.floor((new Date(event.occurredAt).getTime() - dayStart) / (30 * 60_000)));
    incidentSeries[index]++;
  }

  return {
    total: apps.length,
    up: count('RUNNING'),
    degraded: count('DEGRADED'),
    down: count('STOPPED'),
    avgUptime,
    incidents: incidentEvents.length,
    ongoing: count('DEGRADED') + count('STOPPED'),
    upSeries,
    uptimeSeries,
    incidentSeries
  };
}

@Component({
  selector: 'app-overview',
  standalone: true,
  imports: [CommonModule, RouterLink, IconComponent, SparklineComponent, ResponseChartComponent, AppAvatarComponent],
  templateUrl: './overview.component.html'
})
export class OverviewComponent implements OnInit, OnDestroy {

  readonly label = STATUS_LABEL;
  readonly ranges: ResponseRange[] = ['1h', '24h', '7d'];

  data: DashboardData | null = null;
  stats: OverviewStats | null = null;
  problems: Application[] = [];
  latestDetail = new Map<number, string>();

  responses24h: ResponseTimes | null = null;
  chart: ResponseTimes | null = null;
  range$ = new BehaviorSubject<ResponseRange>('24h');

  metrics: HostMetrics | null = null;
  usage: DockerUsage | null = null;
  checks: ServerCheck[] | null = null;
  checking = false;
  now = Date.now();

  private subscriptions = new Subscription();

  constructor(
    public authService: AuthService,
    public config: ConfigService,
    private dashboard: DashboardDataService,
    private applicationService: ApplicationService,
    private systemService: SystemService,
    private toastService: ToastService,
    private router: Router
  ) { }

  ngOnInit(): void {
    this.subscriptions.add(this.dashboard.data$.subscribe(data => {
      this.data = data;
      this.now = data.loadedAt;
      this.stats = computeStats(data.applications, data.uptime, data.events, data.loadedAt);
      this.problems = data.applications
        .filter(a => a.status === 'STOPPED' || a.status === 'DEGRADED')
        .sort((a, b) => (a.status === 'STOPPED' ? -1 : 0) - (b.status === 'STOPPED' ? -1 : 0));
      this.latestDetail.clear();
      // Events are newest first, so the first one per app is its current state's cause.
      for (const event of data.events) {
        if (!this.latestDetail.has(event.applicationId) && event.detail) {
          this.latestDetail.set(event.applicationId, event.detail);
        }
      }
    }));

    // 24h feeds the stat card and "slowest"; the chart follows the range picker.
    this.subscriptions.add(timer(0, 60_000).pipe(
      switchMap(() => this.applicationService.getResponseTimes('24h').pipe(catchError(() => of(null))))
    ).subscribe(rt => {
      this.responses24h = rt;
      if (this.range$.value === '24h') this.chart = rt;
    }));
    this.subscriptions.add(this.range$.pipe(
      switchMap(range => range === '24h'
        ? of(this.responses24h)
        : timer(0, 60_000).pipe(switchMap(() => this.applicationService.getResponseTimes(range).pipe(catchError(() => of(null))))))
    ).subscribe(rt => this.chart = rt));

    // Server panels are admin-only; the requests would just 401 for visitors.
    this.subscriptions.add(this.authService.currentUser$.pipe(
      switchMap(user => user ? timer(0, 30_000) : of(null))
    ).subscribe(tick => {
      if (tick === null) {
        this.metrics = this.usage = this.checks = null;
        return;
      }
      this.systemService.getMetrics().pipe(catchError(() => of(null))).subscribe(m => this.metrics = m);
      if (tick % 10 === 0) {
        this.systemService.getDockerUsage().pipe(catchError(() => of(null))).subscribe(u => this.usage = u);
        this.systemService.getChecks().pipe(catchError(() => of(null))).subscribe(c => this.checks = c);
      }
    }));
  }

  ngOnDestroy(): void {
    this.subscriptions.unsubscribe();
  }

  // ---- derived ----

  /** Incidents from today that haven't recovered yet. */
  get ongoingIncidents(): number {
    return this.stats ? Math.min(this.stats.ongoing, this.stats.incidents) : 0;
  }

  get avgResponse(): number | null {
    const values = (this.responses24h?.buckets ?? []).map(b => b.p50).filter((v): v is number => v !== null);
    return values.length ? Math.round(values.reduce((a, b) => a + b, 0) / values.length) : null;
  }

  get p95Overall(): number | null {
    const values = (this.responses24h?.buckets ?? []).map(b => b.p95).filter((v): v is number => v !== null);
    return values.length ? Math.max(...values) : null;
  }

  get responseSeries(): (number | null)[] {
    return (this.responses24h?.buckets ?? []).map(b => b.p50);
  }

  get slowest(): { app: Application; p95: number }[] {
    const apps = new Map((this.data?.applications ?? []).map(a => [a.id, a]));
    return (this.responses24h?.slowest ?? [])
      .filter(s => apps.has(s.applicationId))
      .slice(0, 5)
      .map(s => ({ app: apps.get(s.applicationId)!, p95: s.p95 }));
  }

  get lastChecked(): string {
    const latest = (this.data?.applications ?? []).map(a => a.lastCheckedAt).filter((v): v is string => !!v).sort().pop();
    return latest ? relativeTime(latest, this.now) : 'not yet';
  }

  get checksToFix(): ServerCheck[] {
    return (this.checks ?? []).filter(c => c.severity !== 'OK');
  }

  get topChecks(): ServerCheck[] {
    const order = { BAD: 0, WARN: 1, OK: 2 };
    return [...(this.checks ?? [])].sort((a, b) => order[a.severity] - order[b.severity]).slice(0, 3);
  }

  percent(used: number | null, total: number | null): number {
    return used != null && total ? Math.round((used / total) * 100) : 0;
  }

  get cachePercent(): number {
    const bytes = this.usage?.buildCacheBytes ?? 0;
    return Math.min(100, Math.round((bytes / (2 * BUILD_CACHE_WARN_BYTES)) * 100));
  }

  get cacheWarn(): boolean {
    return (this.usage?.buildCacheBytes ?? 0) > BUILD_CACHE_WARN_BYTES;
  }

  appName(id: number): string {
    return this.data?.applications.find(a => a.id === id)?.name ?? '';
  }

  relative(iso: string | null | undefined): string {
    return relativeTime(iso, this.now);
  }

  bytes = formatBytes;
  duration = formatDuration;

  // ---- actions ----

  setRange(range: ResponseRange): void {
    this.range$.next(range);
  }

  checkAll(): void {
    this.checking = true;
    this.applicationService.checkAll().subscribe({
      next: () => {
        this.checking = false;
        this.dashboard.refresh();
        this.toastService.success('All websites checked.');
      },
      error: () => {
        this.checking = false;
        this.toastService.error('Could not run the checks.');
      }
    });
  }

  addWebsite(): void {
    this.router.navigate(['/websites'], { queryParams: { add: 1 } });
  }
}
