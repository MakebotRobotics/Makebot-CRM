import { Routes } from '@angular/router';

import { navigation } from './layout/navigation';
import { authGuard, roleGuard } from './core/guards/access';

export const routes: Routes = [
  { path: 'login', loadComponent: () => import('./features/auth/login').then((m) => m.Login) },
  {
    path: '',
    loadComponent: () => import('./layout/shell/shell').then((m) => m.Shell),
    canActivate: [authGuard],
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'dashboard' },
      ...navigation.map((item) => ({
        path: item.path,
        loadComponent:
          item.path === 'dashboard'
            ? () => import('./features/dashboard/dashboard').then((m) => m.Dashboard)
            : item.path === 'add'
              ? () => import('./features/add/add').then((m) => m.AddRecord)
              : () => import('./shared/components').then((m) => m.ComingSoon),
        canActivate: [roleGuard],
        data: { roles: item.roles },
        title: item.title + ' · Makebot CRM',
      })),
    ],
  },
  { path: '**', redirectTo: 'dashboard' },
];
