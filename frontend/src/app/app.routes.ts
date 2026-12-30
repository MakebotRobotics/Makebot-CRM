import { Routes } from '@angular/router';

import { navigation } from './layout/navigation';
import { authGuard, roleGuard } from './core/guards/access';
import { types } from './shared/directory/state';
import { profileType } from './features/directory/profile-model';

export const routes: Routes = [
  { path: 'login', loadComponent: () => import('./features/auth/login').then((m) => m.Login) },
  {
    path: '',
    loadComponent: () => import('./layout/shell/shell').then((m) => m.Shell),
    canActivate: [authGuard],
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'dashboard' },
      { path: 'directory', pathMatch: 'full', redirectTo: 'directory/students' },
      { path: 'settings', pathMatch: 'full', redirectTo: 'settings/email' },
      {
        path: 'import-export',
        canActivate: [roleGuard],
        data: { roles: ['ADMIN', 'STAFF'] },
        loadComponent: () =>
          import('./features/import-export/import-export').then((m) => m.ImportExport),
        title: 'Import / Export · Makebot CRM',
      },
      {
        path: 'settings/email',
        canActivate: [roleGuard],
        data: { roles: ['ADMIN', 'STAFF'] },
        loadComponent: () => import('./features/settings/email').then((m) => m.EmailSettings),
        title: 'Email account · Makebot CRM',
      },
      {
        path: 'directory/:type',
        canMatch: [(_, segments) => types.some((t) => t === segments[1]?.path)],
        loadComponent: () => import('./features/directory/directory').then((m) => m.Directory),
        title: 'Directory · Makebot CRM',
      },
      {
        path: 'records/:type/:id/edit',
        canMatch: [
          (_, segments) =>
            types.some((t) => t === segments[1]?.path) && /^\d+$/.test(segments[2]?.path),
        ],
        canActivate: [roleGuard],
        data: { roles: ['ADMIN', 'STAFF'] },
        canDeactivate: [
          (component: import('./features/add/edit').EditRecord) => component.canLeave(),
        ],
        loadComponent: () => import('./features/add/edit').then((m) => m.EditRecord),
        title: 'Edit record · Makebot CRM',
      },
      {
        path: 'profile/:type/:id',
        canMatch: [
          (_, segments) => !!profileType(segments[1]?.path) && /^\d+$/.test(segments[2]?.path),
        ],
        loadComponent: () => import('./features/directory/profile').then((m) => m.RecordProfile),
        title: 'Record · Makebot CRM',
      },
      ...navigation
        .filter((item) => !['directory', 'settings', 'import-export'].includes(item.path))
        .map((item) => ({
          path: item.path,
          loadComponent:
            item.path === 'dashboard'
              ? () => import('./features/dashboard/leads-dashboard').then((m) => m.LeadsDashboard)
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

