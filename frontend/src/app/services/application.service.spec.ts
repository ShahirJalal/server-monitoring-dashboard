import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting, HttpTestingController } from '@angular/common/http/testing';

import { ApplicationService } from './application.service';
import { Application, ApplicationRequest } from '../models/application';

describe('ApplicationService', () => {

  let service: ApplicationService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()]
    });
    service = TestBed.inject(ApplicationService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('should be created', () => {
    expect(service).toBeTruthy();
  });

  it('getApplications GETs /api/applications', () => {

    const apps: Application[] = [
      { id: 1, name: 'api', description: '', port: 8080, status: 'RUNNING' }
    ];

    service.getApplications().subscribe(result => expect(result).toEqual(apps));

    const req = httpMock.expectOne('/api/applications');
    expect(req.request.method).toBe('GET');
    req.flush(apps);
  });

  it('updateApplication PUTs to /api/applications/:id', () => {

    const app: ApplicationRequest = { name: 'api', description: '', url: '', publicVisible: false, port: 8080, checkType: 'TCP', healthPath: '', healthyStatusCodes: '' };

    service.updateApplication(1, app).subscribe();

    const req = httpMock.expectOne('/api/applications/1');
    expect(req.request.method).toBe('PUT');
    req.flush({ ...app, id: 1, status: 'RUNNING' });
  });

  it('checkNow POSTs to /api/applications/:id/check', () => {
    service.checkNow(3).subscribe();
    const req = httpMock.expectOne('/api/applications/3/check');
    expect(req.request.method).toBe('POST');
    req.flush({ id: 3, name: 'api', description: '', port: 1, status: 'RUNNING' });
  });

  it('getRecentEvents passes the window and limit', () => {
    service.getRecentEvents(168, 500).subscribe();
    const req = httpMock.expectOne(r => r.url === '/api/applications/events');
    expect(req.request.params.get('hours')).toBe('168');
    expect(req.request.params.get('limit')).toBe('500');
    req.flush([]);
  });

  it('getResponseTimes asks for the chosen range', () => {
    service.getResponseTimes('7d').subscribe();
    const req = httpMock.expectOne(r => r.url === '/api/applications/response-times');
    expect(req.request.params.get('range')).toBe('7d');
    req.flush({ range: '7d', bucketSeconds: 7200, buckets: [], slowest: [] });
  });
});
