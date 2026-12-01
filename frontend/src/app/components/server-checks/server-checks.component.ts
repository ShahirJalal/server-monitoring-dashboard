import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { SystemService } from '../../services/system.service';
import { ServerCheck } from '../../models/system';

@Component({
  selector: 'app-server-checks',
  standalone: true,
  imports: [CommonModule],
  template: `
    <div class="card p-3 mb-4">
      <div class="d-flex justify-content-between align-items-center mb-1">
        <h5 class="mb-0">Server health checks</h5>
        <button class="btn btn-outline-secondary btn-sm" (click)="load()" [disabled]="loading">
          {{ loading ? 'Checking...' : 'Re-run' }}
        </button>
      </div>
      <div class="alert alert-danger py-2 my-2" *ngIf="errorMessage">{{ errorMessage }}</div>
      <div class="text-muted small mt-2" *ngIf="!loading && !errorMessage && checks.length === 0">
        No checks available. Host access (/proc, update-notifier, Docker socket) isn't mounted into the backend.
      </div>
      <div class="check" *ngFor="let check of checks">
        <span class="icon icon-{{ check.severity }}" [attr.aria-label]="check.severity">
          {{ check.severity === 'OK' ? '✓' : '!' }}
        </span>
        <div>
          <strong>{{ check.title }}</strong>
          <div class="text-muted small">{{ check.detail }}</div>
        </div>
      </div>
    </div>
  `,
  styles: `
    .check { display: flex; gap: 10px; padding: 9px 0; border-bottom: 1px solid #eee; }
    .check:last-child { border-bottom: 0; }
    .icon { width: 22px; height: 22px; border-radius: 50%; display: grid; place-items: center;
      font-size: .75rem; font-weight: 700; color: #fff; flex-shrink: 0; margin-top: 1px; }
    .icon-BAD { background: var(--status-stopped); }
    .icon-WARN { background: var(--status-degraded); }
    .icon-OK { background: var(--status-running); }
  `
})
export class ServerChecksComponent implements OnInit {

  checks: ServerCheck[] = [];
  loading = true;
  errorMessage = '';

  constructor(private systemService: SystemService) { }

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading = true;
    this.errorMessage = '';
    this.systemService.getChecks().subscribe({
      next: checks => {
        this.checks = checks;
        this.loading = false;
      },
      error: () => {
        this.errorMessage = 'Could not run server checks.';
        this.loading = false;
      }
    });
  }
}
