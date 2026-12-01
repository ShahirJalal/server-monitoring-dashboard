import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting, HttpTestingController } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { AppComponent } from './app.component';

describe('AppComponent', () => {

  let httpMock: HttpTestingController;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [AppComponent],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])]
    }).compileComponents();

    httpMock = TestBed.inject(HttpTestingController);
  });

  /** Signs out the session check and answers the dashboard poll with empty data. */
  function render() {
    const fixture = TestBed.createComponent(AppComponent);
    fixture.detectChanges();
    httpMock.expectOne('/api/auth/me').flush(null, { status: 401, statusText: 'Unauthorized' });
    httpMock.match(() => true).forEach(req => req.flush([]));
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }

  it('shows a login link and only the public pages when signed out', () => {
    const page = render();
    expect(page.textContent).toContain('Log in');
    expect(page.textContent).toContain('Websites');
    expect(page.textContent).not.toContain('Containers');
  });

  it('focuses search when "/" is pressed outside an input', () => {
    const page = render();
    document.body.appendChild(page);
    document.dispatchEvent(new KeyboardEvent('keydown', { key: '/' }));
    expect(document.activeElement?.id).toBe('global-search');
    page.remove();
  });
});
