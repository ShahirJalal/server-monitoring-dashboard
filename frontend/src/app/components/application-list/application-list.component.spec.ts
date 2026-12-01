import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting, HttpTestingController } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';

import { ApplicationListComponent } from './application-list.component';
import { Application } from '../../models/application';

describe('ApplicationListComponent', () => {

  let component: ApplicationListComponent;
  let fixture: ComponentFixture<ApplicationListComponent>;
  let httpMock: HttpTestingController;

  const apps: Application[] = [
    { id: 1, name: 'zeta', description: 'z app', port: 9000, status: 'RUNNING' },
    { id: 2, name: 'alpha', description: 'a app', port: 8000, status: 'STOPPED' },
  ];

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [ApplicationListComponent],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])]
    }).compileComponents();

    fixture = TestBed.createComponent(ApplicationListComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();

    httpMock = TestBed.inject(HttpTestingController);
    httpMock.expectOne('/api/applications').flush(apps);
    httpMock.expectOne('/api/applications/uptime').flush([
      { applicationId: 1, uptimePercent7d: 99.5, last24h: [] },
      { applicationId: 2, uptimePercent7d: 80, last24h: [] }
    ]);
    httpMock.expectOne('/api/applications/events').flush([]);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });

  it('sorts by name ascending by default', () => {
    expect(component.visibleApplications.map(a => a.name)).toEqual(['alpha', 'zeta']);
  });

  it('reverses sort direction on repeated sortBy calls', () => {
    component.sortBy('name');
    expect(component.sortDirection).toBe('desc');
    expect(component.visibleApplications.map(a => a.name)).toEqual(['zeta', 'alpha']);
  });

  it('sorts by status worst-first', () => {
    component.sortBy('status');
    expect(component.visibleApplications.map(a => a.status)).toEqual(['STOPPED', 'RUNNING']);
  });

  it('sorts by 7-day uptime', () => {
    component.sortBy('uptime');
    expect(component.visibleApplications.map(a => a.name)).toEqual(['alpha', 'zeta']);
  });

  it('does not ask for alert status while signed out', () => {
    httpMock.expectNone('/api/system/alerts');
    expect(component.alertsEnabled).toBeNull();
  });

  it('labels checks by type', () => {
    expect(component.checkLabel({ ...apps[0], checkType: 'HTTP', healthPath: '/api/health' })).toBe('HTTP /api/health');
    expect(component.checkLabel({ ...apps[0], checkType: null })).toBe('TCP');
    expect(component.checkLabel({ ...apps[0], checkType: 'HTTP', healthPath: '/api/health', healthyStatusCodes: '401' }))
      .toBe('HTTP /api/health → 401');
  });

  it('filters by search term across name and description', () => {
    component.searchTerm = 'z app';
    expect(component.visibleApplications.map(a => a.name)).toEqual(['zeta']);
  });
});
