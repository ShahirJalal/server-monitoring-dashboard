import { Injectable } from '@angular/core';
import {
  BehaviorSubject, Observable, Subject, catchError, forkJoin, map, merge, of, shareReplay, skip, switchMap, timer
} from 'rxjs';
import { Application, UptimeSummary } from '../models/application';
import { StatusEvent } from '../models/status-event';
import { ApplicationService } from './application.service';
import { AuthService } from './auth.service';

/** Matches the backend's health-check interval; polling faster just repeats data. */
export const POLL_INTERVAL_MS = 30_000;

export interface DashboardData {
  applications: Application[];
  uptime: UptimeSummary[];
  /** Last 24 hours, newest first. */
  events: StatusEvent[];
  /** False when the applications request failed (backend down?). */
  ok: boolean;
  loadedAt: number;
}

/**
 * One shared poll for the data most pages need, so moving between Overview and
 * Websites doesn't refetch everything. Refetches on login/logout too, since the
 * backend shows visitors only public apps.
 */
@Injectable({ providedIn: 'root' })
export class DashboardDataService {

  private refresh$ = new Subject<void>();

  /** Text typed into the top-bar search; the Websites page filters on it. */
  readonly search$ = new BehaviorSubject<string>('');

  readonly data$: Observable<DashboardData>;

  constructor(private applicationService: ApplicationService, authService: AuthService) {
    this.data$ = merge(timer(0, POLL_INTERVAL_MS), this.refresh$, authService.currentUser$.pipe(skip(1))).pipe(
      switchMap(() => forkJoin({
        applications: this.applicationService.getApplications().pipe(catchError(() => of(null))),
        uptime: this.applicationService.getUptime().pipe(catchError(() => of([] as UptimeSummary[]))),
        events: this.applicationService.getRecentEvents(24, 200).pipe(catchError(() => of([] as StatusEvent[])))
      })),
      map(({ applications, uptime, events }) => ({
        applications: applications ?? [],
        uptime,
        events,
        ok: applications !== null,
        loadedAt: Date.now()
      })),
      shareReplay({ bufferSize: 1, refCount: true })
    );
  }

  refresh(): void {
    this.refresh$.next();
  }
}
