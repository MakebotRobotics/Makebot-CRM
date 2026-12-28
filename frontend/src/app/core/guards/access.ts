import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthService } from '../auth/auth.service';
import { Role } from '../models/api';

export const authGuard: CanActivateFn = () =>
  !!inject(AuthService).user() || inject(Router).parseUrl('/login');
export const roleGuard: CanActivateFn = (route) => {
  const user = inject(AuthService).user();
  const roles = route.data['roles'] as Role[] | undefined;
  return (
    (user && (!roles || roles.includes(user.role))) ||
    inject(Router).parseUrl(user ? '/dashboard' : '/login')
  );
};
