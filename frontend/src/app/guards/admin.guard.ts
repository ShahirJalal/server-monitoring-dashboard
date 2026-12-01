import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { last, map } from 'rxjs';
import { AuthService } from '../services/auth.service';

/** Server pages need a login. Waits for the startup session check so a reload doesn't bounce to /login. */
export const adminGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  const router = inject(Router);
  return auth.sessionChecked$.pipe(
    last(undefined, undefined),
    map(() => auth.isLoggedIn ? true : router.parseUrl('/login'))
  );
};
