import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting, HttpTestingController } from '@angular/common/http/testing';

import { DockerContainersComponent, humanize } from './docker-containers.component';
import { DockerContainer } from '../../models/system';

describe('DockerContainersComponent', () => {

  let component: DockerContainersComponent;
  let fixture: ComponentFixture<DockerContainersComponent>;
  let httpMock: HttpTestingController;

  const containers: DockerContainer[] = [
    { id: 'abc123', name: 'backend', image: 'server-monitoring-dashboard-backend', state: 'running', status: 'Up 2 hours' },
    {
      id: 'def456', name: 'liftsheet-frontend', image: 'liftsheet-frontend', state: 'running', status: 'Up 5 days (healthy)',
      ports: [{ ip: '0.0.0.0', publicPort: 4207, privatePort: 80 }, { ip: '::', publicPort: 4207, privatePort: 80 }]
    },
    {
      id: 'ghi789', name: 'voxlink-frontend', image: 'voxlink-frontend', state: 'running', status: 'Up 5 days',
      ports: [{ ip: '0.0.0.0', publicPort: 4206, privatePort: 80 }]
    }
  ];

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [DockerContainersComponent],
      providers: [provideHttpClient(), provideHttpClientTesting()]
    }).compileComponents();

    fixture = TestBed.createComponent(DockerContainersComponent);
    component = fixture.componentInstance;
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('loads containers on init', () => {
    fixture.detectChanges();
    httpMock.expectOne('/api/system/containers').flush(containers);

    expect(component.containers.length).toBe(3);
    expect(component.loading).toBeFalse();
  });

  it('lists only running containers with an untracked published port', () => {
    component.trackedPorts = [4206];
    fixture.detectChanges();
    httpMock.expectOne('/api/system/containers').flush(containers);

    expect(component.untracked.map(c => c.name)).toEqual(['liftsheet-frontend']);
    expect(component.publicPorts(component.untracked[0])).toEqual([4207]);
  });

  it('emits a pre-filled track request', () => {
    fixture.detectChanges();
    httpMock.expectOne('/api/system/containers').flush(containers);

    let emitted: unknown;
    component.track.subscribe(request => emitted = request);
    component.onTrack(containers[1]);

    expect(emitted).toEqual({ name: 'Liftsheet', port: 4207 });
  });

  it('humanizes container names', () => {
    expect(humanize('movie-recommender-frontend-1')).toBe('Movie Recommender');
    expect(humanize('sj-bank-frontend-1')).toBe('Sj Bank');
    expect(humanize('jenkins')).toBe('Jenkins');
  });

  it('shows an error message when the fetch fails', () => {
    fixture.detectChanges();
    httpMock.expectOne('/api/system/containers').flush(null, { status: 500, statusText: 'Server Error' });

    expect(component.errorMessage).not.toBe('');
  });
});
