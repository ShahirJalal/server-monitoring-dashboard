import { Component, HostListener, OnDestroy, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { ActivatedRoute, NavigationEnd, Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { Observable, Subscription, catchError, filter, map, of, startWith, switchMap, timer } from 'rxjs';
import { AuthService } from './services/auth.service';
import { ConfigService } from './services/config.service';
import { ToastService } from './services/toast.service';
import { DashboardDataService } from './services/dashboard-data.service';
import { SystemService } from './services/system.service';
import { ThemeService } from './services/theme.service';
import { ToastContainerComponent } from './components/toast-container/toast-container.component';
import { IconComponent } from './components/icon/icon.component';
import { environment } from '../environments/environment';

@Component({
  selector: 'app-root',
  standalone: true,
  imports: [CommonModule, RouterLink, RouterLinkActive, RouterOutlet, ToastContainerComponent, IconComponent],
  templateUrl: './app.component.html'
})
export class AppComponent implements OnInit, OnDestroy {

  readonly serverName = environment.serverName;
  readonly siteName = environment.siteName;

  sidebarOpen = false;
  crumb = 'Overview';

  /** Websites that are degraded or down, for the sidebar badge. */
  problemCount$: Observable<number>;
  /** Server checks that need fixing (admin only, refreshed every 5 minutes). */
  checksToFix$: Observable<number>;
  /** Null until the first poll answers. */
  online$: Observable<boolean | null>;

  private subscriptions = new Subscription();

  constructor(
    public authService: AuthService,
    public config: ConfigService,
    public themeService: ThemeService,
    public data: DashboardDataService,
    private systemService: SystemService,
    private toastService: ToastService,
    private router: Router,
    private route: ActivatedRoute
  ) {
    this.problemCount$ = data.data$.pipe(
      map(d => d.applications.filter(a => a.status === 'DEGRADED' || a.status === 'STOPPED').length));
    this.online$ = data.data$.pipe(map(d => d.ok), startWith(null));
    this.checksToFix$ = authService.currentUser$.pipe(
      switchMap(user => user
        ? timer(0, 5 * 60_000).pipe(switchMap(() => systemService.getChecks().pipe(catchError(() => of([])))))
        : of([])),
      map(checks => checks.filter(c => c.severity !== 'OK').length));
  }

  ngOnInit(): void {
    this.themeService.init();
    this.authService.restoreSession().subscribe();

    this.subscriptions.add(this.router.events.pipe(filter(e => e instanceof NavigationEnd)).subscribe(() => {
      let route = this.route;
      while (route.firstChild) route = route.firstChild;
      this.crumb = route.snapshot.data['crumb'] ?? '';
      this.sidebarOpen = false;
    }));
  }

  ngOnDestroy(): void {
    this.subscriptions.unsubscribe();
  }

  /** "/" focuses search, like most dashboards. */
  @HostListener('document:keydown', ['$event'])
  onKeydown(event: KeyboardEvent): void {
    const target = event.target as HTMLElement;
    if (event.key === '/' && !['INPUT', 'TEXTAREA', 'SELECT'].includes(target.tagName)) {
      event.preventDefault();
      document.getElementById('global-search')?.focus();
    }
  }

  onSearch(value: string): void {
    this.data.search$.next(value);
    if (value && !this.router.url.startsWith('/websites')) {
      this.router.navigate(['/websites']);
    }
  }

  logout(): void {
    this.authService.logout().subscribe(() => {
      this.toastService.info('Signed out.');
      this.router.navigate(['/']);
    });
  }
}
