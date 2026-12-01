import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { catchError, of } from 'rxjs';
import { ServerCheck } from '../../models/system';
import { SystemService } from '../../services/system.service';

const ORDER = { BAD: 0, WARN: 1, OK: 2 };

@Component({
  selector: 'app-security',
  standalone: true,
  imports: [CommonModule],
  template: `
    <div class="page-head">
      <div>
        <h1>Security checks</h1>
        <p>Things on this server worth fixing. Refreshed when you open this page.</p>
      </div>
      <button class="btn" (click)="load()" [disabled]="checks === undefined">Run again</button>
    </div>
    <div class="card">
      <ul class="list">
        @for (check of checks ?? []; track check.key) {
          <li>
            <span [class]="'sev ' + check.severity" aria-hidden="true">{{ check.severity === 'OK' ? '✓' : '!' }}</span>
            <div class="grow">
              <div class="title">{{ check.title }}
                <span class="sr-only">({{ check.severity === 'OK' ? 'passed' : check.severity === 'BAD' ? 'needs fixing' : 'warning' }})</span>
              </div>
              <div class="detail">{{ check.detail }}</div>
            </div>
          </li>
        } @empty {
          <li class="muted">{{ checks === undefined ? 'Running checks…' : checks === null ? 'Could not run the checks.' : 'Nothing to check.' }}</li>
        }
      </ul>
    </div>
  `
})
export class SecurityComponent implements OnInit {

  /** undefined = loading, null = failed. */
  checks: ServerCheck[] | null | undefined = undefined;

  constructor(private systemService: SystemService) { }

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.checks = undefined;
    this.systemService.getChecks().pipe(catchError(() => of(null))).subscribe(checks => {
      this.checks = checks ? [...checks].sort((a, b) => ORDER[a.severity] - ORDER[b.severity]) : null;
    });
  }
}
