import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { last, map } from 'rxjs';
import { AuthService } from '../services/auth.service';
import { ConfigService } from '../services/config.service';

/** Server pages need a login. Waits for the startup session check so a reload doesn't bounce to /login. */
export const adminGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  const router = inject(Router);
  // Nobody can log in on the public deployment, so send them home instead of to a dead login page.
  if (inject(ConfigService).publicMode) {
    return router.parseUrl('/');
  }
  return auth.sessionChecked$.pipe(
    last(undefined, undefined),
    map(() => auth.isLoggedIn ? true : router.parseUrl('/login'))
  );
};

/** The login page only exists on the admin deployment. */
export const loginGuard: CanActivateFn = () =>
  inject(ConfigService).publicMode ? inject(Router).parseUrl('/') : true;
