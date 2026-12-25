import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { ActivatedRouteSnapshot, RouterStateSnapshot, UrlTree, provideRouter } from '@angular/router';

import { adminGuard, loginGuard } from './admin.guard';
import { ConfigService } from '../services/config.service';

describe('guards in public mode', () => {

  const run = (guard: typeof adminGuard) => TestBed.runInInjectionContext(
    () => guard({} as ActivatedRouteSnapshot, {} as RouterStateSnapshot));

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()]
    });
  });

  it('send visitors home instead of to the login page', () => {
    spyOnProperty(TestBed.inject(ConfigService), 'publicMode').and.returnValue(true);

    for (const guard of [adminGuard, loginGuard]) {
      const result = run(guard);
      expect(result instanceof UrlTree).toBeTrue();
      expect(result.toString()).toBe('/');
    }
  });

  it('leave the login page open on the admin deployment', () => {
    expect(run(loginGuard)).toBeTrue();
  });
});
