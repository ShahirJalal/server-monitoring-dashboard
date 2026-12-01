import { Component, OnDestroy, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { Router } from '@angular/router';
import { Subscription, catchError, of } from 'rxjs';
import { DockerContainer } from '../../models/system';
import { DashboardDataService } from '../../services/dashboard-data.service';
import { SystemService } from '../../services/system.service';
import { humanize } from '../../utils/format';

export type ContainerFilter = 'ALL' | 'UNTRACKED' | 'NO_HEALTHCHECK';

/** Database images: publishing these on all interfaces is what the security check flags. */
const DATABASE_IMAGE = /postgres|mysql|mariadb|mongo|redis/i;

export interface ProjectGroup {
  name: string;
  containers: DockerContainer[];
  running: number;
  withHealthcheck: number;
  healthy: number;
  ports: { port: number; exposed: boolean }[];
  /** "5 days", from the longest-running container's status. */
  uptime: string;
  untrackedPort: number | null;
}

/** Groups containers by Compose project; standalone containers become their own group. */
export function groupContainers(containers: DockerContainer[], trackedPorts: Set<number>): ProjectGroup[] {
  const groups = new Map<string, DockerContainer[]>();
  for (const container of containers) {
    const key = container.project || container.name;
    groups.set(key, [...(groups.get(key) ?? []), container]);
  }

  return [...groups.entries()].map(([name, members]) => {
    const ports = new Map<number, boolean>();
    for (const c of members) {
      for (const p of c.ports ?? []) {
        const exposed = DATABASE_IMAGE.test(c.image) && (p.ip === '0.0.0.0' || p.ip === '::' || p.ip === '');
        ports.set(p.publicPort, (ports.get(p.publicPort) ?? false) || exposed);
      }
    }
    const running = members.filter(c => c.state === 'running');
    const untracked = running.flatMap(c => (c.ports ?? []).map(p => p.publicPort))
      .filter(port => !trackedPorts.has(port))
      // A database port isn't something to monitor as a website.
      .filter(port => !members.some(c => DATABASE_IMAGE.test(c.image) && (c.ports ?? []).some(p => p.publicPort === port)));
    return {
      name,
      containers: [...members].sort((a, b) => a.name.localeCompare(b.name)),
      running: running.length,
      withHealthcheck: members.filter(c => c.health).length,
      healthy: members.filter(c => c.health === 'healthy').length,
      ports: [...ports.entries()].sort((a, b) => a[0] - b[0]).map(([port, exposed]) => ({ port, exposed })),
      uptime: running.map(c => c.status.replace(/^Up\s+/, '').replace(/\s*\(.*\)$/, ''))[0] ?? 'stopped',
      untrackedPort: untracked.length ? Math.min(...untracked) : null
    };
  }).sort((a, b) => a.name.localeCompare(b.name));
}

@Component({
  selector: 'app-containers',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './containers.component.html'
})
export class ContainersComponent implements OnInit, OnDestroy {

  containers: DockerContainer[] = [];
  trackedPorts = new Set<number>();
  loading = true;
  failed = false;
  filter: ContainerFilter = 'ALL';
  expanded = new Set<string>();

  private subscriptions = new Subscription();

  constructor(private systemService: SystemService, private dashboard: DashboardDataService, private router: Router) { }

  ngOnInit(): void {
    this.load();
    this.subscriptions.add(this.dashboard.data$.subscribe(d => this.trackedPorts = new Set(d.applications.map(a => a.port))));
  }

  ngOnDestroy(): void {
    this.subscriptions.unsubscribe();
  }

  load(): void {
    this.loading = true;
    this.systemService.getContainers().pipe(catchError(() => of(null))).subscribe(containers => {
      this.loading = false;
      this.failed = containers === null;
      this.containers = containers ?? [];
    });
  }

  get groups(): ProjectGroup[] {
    const all = groupContainers(this.containers, this.trackedPorts);
    switch (this.filter) {
      case 'UNTRACKED': return all.filter(g => g.untrackedPort !== null);
      case 'NO_HEALTHCHECK': return all.filter(g => g.withHealthcheck < g.containers.length);
      default: return all;
    }
  }

  healthClass(group: ProjectGroup): string {
    if (group.withHealthcheck === 0) return 'UNKNOWN';
    if (group.healthy === group.containers.length) return 'RUNNING';
    return group.healthy < group.withHealthcheck ? 'STOPPED' : 'DEGRADED';
  }

  toggle(name: string): void {
    this.expanded.has(name) ? this.expanded.delete(name) : this.expanded.add(name);
  }

  track(group: ProjectGroup): void {
    this.router.navigate(['/websites'], {
      queryParams: { add: 1, name: humanize(group.name), port: group.untrackedPort }
    });
  }
}
