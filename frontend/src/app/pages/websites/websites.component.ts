import { Component, OnDestroy, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { Subscription } from 'rxjs';
import { Application, ApplicationRequest, Status, UptimeSummary } from '../../models/application';
import { StatusEvent } from '../../models/status-event';
import { ApplicationService } from '../../services/application.service';
import { AuthService } from '../../services/auth.service';
import { DashboardDataService } from '../../services/dashboard-data.service';
import { ToastService } from '../../services/toast.service';
import { STATUS_LABEL, STATUS_RANK, checkLabel, domainOf, eventTime, hostOf, relativeTime } from '../../utils/format';
import { IconComponent } from '../../components/icon/icon.component';
import { AppAvatarComponent } from '../../components/app-avatar/app-avatar.component';
import { UptimeStripComponent } from '../../components/uptime-strip/uptime-strip.component';
import { ApplicationFormComponent } from '../../components/application-form/application-form.component';

export type StatusFilter = 'ALL' | 'RUNNING' | 'ISSUES' | 'UNKNOWN';

const EMPTY_STRIP: (Status | null)[] = new Array(48).fill(null);

export const NEW_APPLICATION: ApplicationRequest = {
  name: '',
  description: '',
  url: '',
  publicVisible: false,
  port: 0,
  checkType: 'HTTP',
  healthPath: '/',
  healthyStatusCodes: ''
};

export function toRequest(app: Application): ApplicationRequest {
  return {
    name: app.name,
    description: app.description ?? '',
    url: app.url ?? '',
    publicVisible: app.publicVisible ?? false,
    port: app.port,
    checkType: app.checkType ?? 'TCP',
    healthPath: app.healthPath ?? '',
    healthyStatusCodes: app.healthyStatusCodes ?? ''
  };
}

/** Filter + sort used by the table: problems first, then by name. */
export function filterApplications(apps: Application[], status: StatusFilter, domain: string, query: string): Application[] {
  const term = query.trim().toLowerCase();
  return apps
    .filter(app => status === 'ALL'
      || (status === 'ISSUES' ? app.status === 'DEGRADED' || app.status === 'STOPPED' : app.status === status))
    .filter(app => domain === 'ALL' || domainOf(app) === domain)
    .filter(app => !term || [app.name, app.url ?? '', app.description ?? ''].some(v => v.toLowerCase().includes(term)))
    .sort((a, b) => STATUS_RANK[a.status] - STATUS_RANK[b.status] || a.name.localeCompare(b.name));
}

@Component({
  selector: 'app-websites',
  standalone: true,
  imports: [CommonModule, FormsModule, IconComponent, AppAvatarComponent, UptimeStripComponent, ApplicationFormComponent],
  templateUrl: './websites.component.html'
})
export class WebsitesComponent implements OnInit, OnDestroy {

  readonly label = STATUS_LABEL;
  readonly checkLabel = checkLabel;
  readonly hostOf = hostOf;

  applications: Application[] = [];
  uptime: UptimeSummary[] = [];
  loaded = false;
  ok = true;
  now = Date.now();

  statusFilter: StatusFilter = 'ALL';
  domainFilter = 'ALL';
  query = '';

  expandedId: number | null = null;
  history: StatusEvent[] = [];
  historyLoading = false;
  busyId: number | null = null;

  formMode: 'add' | 'edit' | null = null;
  formValue: ApplicationRequest = { ...NEW_APPLICATION };
  editingId: number | null = null;
  saving = false;

  private subscriptions = new Subscription();

  constructor(
    public authService: AuthService,
    private dashboard: DashboardDataService,
    private applicationService: ApplicationService,
    private toastService: ToastService,
    private route: ActivatedRoute,
    private router: Router
  ) { }

  ngOnInit(): void {
    this.subscriptions.add(this.dashboard.data$.subscribe(data => {
      this.applications = data.applications;
      this.uptime = data.uptime;
      this.ok = data.ok;
      this.loaded = true;
      this.now = data.loadedAt;
    }));
    this.subscriptions.add(this.dashboard.search$.subscribe(q => this.query = q));

    // ?status=problems from the overview banner; ?add=1&name=&port= from Overview or Containers.
    this.subscriptions.add(this.route.queryParamMap.subscribe(params => {
      if (params.get('status') === 'problems') this.statusFilter = 'ISSUES';
      if (params.get('add') && this.authService.isLoggedIn) {
        this.openAdd({ name: params.get('name') ?? '', port: Number(params.get('port')) || 0 });
        this.router.navigate([], { queryParams: {}, replaceUrl: true });
      }
    }));
  }

  ngOnDestroy(): void {
    this.subscriptions.unsubscribe();
  }

  // ---- derived ----

  get visible(): Application[] {
    return filterApplications(this.applications, this.statusFilter, this.domainFilter, this.query);
  }

  get chips(): { key: StatusFilter; label: string; count: number }[] {
    const count = (f: StatusFilter) => filterApplications(this.applications, f, 'ALL', '').length;
    const chips: { key: StatusFilter; label: string; count: number }[] = [
      { key: 'ALL', label: 'All', count: this.applications.length },
      { key: 'RUNNING', label: 'Operational', count: count('RUNNING') },
      { key: 'ISSUES', label: 'Needs attention', count: count('ISSUES') }
    ];
    if (count('UNKNOWN')) chips.push({ key: 'UNKNOWN', label: 'Pending', count: count('UNKNOWN') });
    return chips;
  }

  get domains(): string[] {
    return [...new Set(this.applications.map(domainOf))].sort();
  }

  stripFor(app: Application): (Status | null)[] {
    return this.uptime.find(u => u.applicationId === app.id)?.last24h ?? EMPTY_STRIP;
  }

  uptimeOf(app: Application): number | null {
    return this.uptime.find(u => u.applicationId === app.id)?.uptimePercent7d ?? null;
  }

  relative(iso: string | null | undefined): string {
    return relativeTime(iso, this.now);
  }

  eventTime(iso: string): string {
    return eventTime(iso);
  }

  clearSearch(): void {
    this.dashboard.search$.next('');
  }

  // ---- rows ----

  toggle(app: Application): void {
    if (this.expandedId === app.id) {
      this.expandedId = null;
      return;
    }
    this.expandedId = app.id!;
    this.loadHistory(app.id!);
  }

  private loadHistory(id: number): void {
    this.history = [];
    this.historyLoading = true;
    this.applicationService.getHistory(id).subscribe({
      next: events => {
        this.history = events.slice(0, 5);
        this.historyLoading = false;
      },
      error: () => this.historyLoading = false
    });
  }

  // ---- actions ----

  checkNow(app: Application): void {
    this.busyId = app.id!;
    this.applicationService.checkNow(app.id!).subscribe({
      next: updated => {
        this.busyId = null;
        this.toastService.info(`${updated.name} is ${STATUS_LABEL[updated.status].toLowerCase()}.`);
        this.loadHistory(updated.id!);
        this.dashboard.refresh();
      },
      error: err => {
        this.busyId = null;
        this.toastService.error(err?.error?.message ?? 'Could not run the check.');
      }
    });
  }

  setPublic(app: Application, value: boolean): void {
    this.busyId = app.id!;
    this.applicationService.updateApplication(app.id!, { ...toRequest(app), publicVisible: value }).subscribe({
      next: () => {
        this.busyId = null;
        this.toastService.success(value ? `${app.name} is now public.` : `${app.name} is now private.`);
        this.dashboard.refresh();
      },
      error: err => {
        this.busyId = null;
        this.toastService.error(err?.error?.message ?? 'Could not change visibility.');
        this.dashboard.refresh();
      }
    });
  }

  openAdd(prefill: Partial<ApplicationRequest> = {}): void {
    this.formValue = { ...NEW_APPLICATION, ...prefill };
    this.editingId = null;
    this.formMode = 'add';
  }

  openEdit(app: Application): void {
    this.formValue = toRequest(app);
    this.editingId = app.id!;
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
        this.dashboard.refresh();
        this.toastService.success(editing ? 'Website updated.' : 'Website added. First check within 30 seconds.');
      },
      error: err => {
        this.saving = false;
        this.toastService.error(err?.error?.message ?? (editing ? 'Could not update the website.' : 'Could not add the website.'));
      }
    });
  }

  remove(app: Application): void {
    if (!confirm(`Delete ${app.name}? Its status history is kept.`)) return;
    this.applicationService.deleteApplication(app.id!).subscribe({
      next: () => {
        this.expandedId = null;
        this.dashboard.refresh();
        this.toastService.success(`${app.name} deleted.`);
      },
      error: err => this.toastService.error(err?.error?.message ?? 'Could not delete the website.')
    });
  }
}
