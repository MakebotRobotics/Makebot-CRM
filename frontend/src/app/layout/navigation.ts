import { Role } from '../core/models/api';
export interface NavItem {
  path: string;
  title: string;
  roles?: Role[];
}
export const navigation: NavItem[] = [
  { path: 'dashboard', title: 'Dashboard' },
  { path: 'add', title: 'Add Record', roles: ['ADMIN', 'STAFF'] },
  { path: 'directory', title: 'Directory' },
  { path: 'communication', title: 'Communication' },
  { path: 'campaigns', title: 'Email Campaigns' },
  { path: 'templates', title: 'Email Templates' },
  { path: 'history', title: 'Email History' },
  { path: 'import-export', title: 'Import/Export', roles: ['ADMIN', 'STAFF'] },
  { path: 'settings', title: 'Settings', roles: ['ADMIN', 'STAFF'] },
];
export function visible(item: NavItem, role: Role) {
  return !item.roles || item.roles.includes(role);
}
