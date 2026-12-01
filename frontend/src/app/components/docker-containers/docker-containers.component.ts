import { Component, EventEmitter, Input, OnInit, Output } from '@angular/core';
import { CommonModule } from '@angular/common';
import { SystemService } from '../../services/system.service';
import { DockerContainer } from '../../models/system';

/** What the Track button hands the parent to pre-fill the Add form. */
export interface TrackRequest {
  name: string;
  port: number;
}

@Component({
  selector: 'app-docker-containers',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './docker-containers.component.html'
})
export class DockerContainersComponent implements OnInit {

  /** Ports already tracked as applications, so their containers can be filtered out. */
  @Input() trackedPorts: number[] = [];

  @Output() track = new EventEmitter<TrackRequest>();

  containers: DockerContainer[] = [];
  loading = true;
  errorMessage = '';
  showAll = false;

  constructor(private systemService: SystemService) { }

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading = true;
    this.errorMessage = '';
    this.systemService.getContainers().subscribe({
      next: containers => {
        this.containers = containers;
        this.loading = false;
      },
      error: () => {
        this.errorMessage = 'Could not load containers.';
        this.loading = false;
      }
    });
  }

  get runningCount(): number {
    return this.containers.filter(c => c.state === 'running').length;
  }

  /** Running containers that publish a port nobody is tracking yet. */
  get untracked(): DockerContainer[] {
    const tracked = new Set(this.trackedPorts);
    return this.containers.filter(c =>
      c.state === 'running' && this.publicPorts(c).some(port => !tracked.has(port)));
  }

  get visible(): DockerContainer[] {
    const list = this.showAll ? this.containers : this.untracked;
    return [...list].sort((a, b) => a.name.localeCompare(b.name));
  }

  publicPorts(container: DockerContainer): number[] {
    return [...new Set((container.ports ?? []).map(p => p.publicPort))].sort((a, b) => a - b);
  }

  /** The first published port that isn't tracked yet, if any. */
  trackablePort(container: DockerContainer): number | null {
    const tracked = new Set(this.trackedPorts);
    return this.publicPorts(container).find(port => !tracked.has(port)) ?? null;
  }

  onTrack(container: DockerContainer): void {
    const port = this.trackablePort(container);
    if (port !== null) {
      this.track.emit({ name: humanize(container.name), port });
    }
  }
}

/** "movie-recommender-frontend-1" -> "Movie Recommender" */
export function humanize(containerName: string): string {
  const base = containerName
    .replace(/[-_]\d+$/, '')
    .replace(/[-_](frontend|web|ui|app|server)$/i, '');
  return base
    .split(/[-_]+/)
    .filter(Boolean)
    .map(word => word.charAt(0).toUpperCase() + word.slice(1))
    .join(' ');
}
