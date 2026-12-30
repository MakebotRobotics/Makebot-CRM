import { signal } from '@angular/core';
import { Params } from '@angular/router';
import { franchiseTiers, genders } from '../records/forms';
export const types = ['students', 'schools', 'mentors', 'centres', 'franchisees'] as const;
export type Kind = (typeof types)[number];
export const filters: Record<Kind, string[]> = {
  students: ['schoolId', 'centreId', 'city', 'grade', 'gender'],
  schools: ['city', 'state', 'board'],
  mentors: ['city', 'specialisation', 'schoolId', 'centreId'],
  centres: ['city', 'state', 'centreType', 'franchiseeId'],
  franchisees: ['city', 'state', 'territory', 'franchiseTier'],
};
export interface Row {
  id: number;
  name?: string;
  firstName?: string;
  lastName?: string;
  email: string | null;
  phone: string | null;
  city: string | null;
  status: 'ACTIVE' | 'ARCHIVED';
  school?: { name: string };
  centres?: { name: string }[];
  board?: string;
  centreType?: string;
  specialisation?: string;
  franchiseeName?: string | null;
  franchiseCode?: string | null;
  franchiseTier?: string | null;
  territory?: string | null;
}
export interface LifecycleResult {
  warningActiveCentres?: number;
}
export function archiveWarning(result: LifecycleResult | null) {
  const count = result?.warningActiveCentres;
  return count && count > 0
    ? ` ${count} linked ${count === 1 ? 'centre remains active' : 'centres remain active'}.`
    : '';
}
export interface Page {
  content: Row[];
  totalElements: number;
}
export type Filters = Record<string, string>;
export interface State {
  type: Kind;
  filters: Filters;
  page: number;
  size: number;
  sort: string;
}
export function nameOf(r: Pick<Row, 'name' | 'firstName' | 'lastName'>) {
  return r.name || [r.firstName, r.lastName].filter(Boolean).join(' ');
}
export function readState(type: Kind, p: Params, admin: boolean): State {
  const selected: Filters = {};
  for (const key of ['q', ...filters[type]]) {
    const value = typeof p[key] === 'string' ? p[key].trim() : '';
    if (
      !value ||
      (key.endsWith('Id') && !/^[1-9]\d{0,17}$/.test(value)) ||
      (key === 'gender' && !genders.some((g) => g === value)) ||
      (key === 'franchiseTier' && !franchiseTiers.some((tier) => tier === value))
    )
      continue;
    selected[key] = value;
  }
  if (admin && p['status'] === 'ARCHIVED') selected['status'] = 'ARCHIVED';
  const sort =
    typeof p['sort'] === 'string' && /^(name|email|city),(asc|desc)$/.test(p['sort'])
      ? p['sort']
      : '';
  return {
    type,
    filters: selected,
    page: /^\d{1,7}$/.test(p['page']) ? Number(p['page']) : 0,
    size: [10, 25, 50].includes(+p['size']) ? +p['size'] : 25,
    sort,
  };
}
export function params(s: State) {
  return { ...s.filters, page: s.page, size: s.size, ...(s.sort ? { sort: s.sort } : {}) };
}
export function errorText(e: unknown) {
  const body = (
    e as {
      error?: {
        message?: unknown;
        error?: unknown;
        details?: unknown[];
        fieldErrors?: { message: string }[];
      };
    }
  )?.error;
  for (const value of [
    body?.message,
    body?.fieldErrors?.[0]?.message,
    body?.error,
    body?.details?.[0],
  ]) {
    if (typeof value === 'string' && value.trim() && !/^\s*[<{\[]/.test(value)) return value;
  }
  return 'Unable to load the requested information. Please try again.';
}
export class Selection {
  private ids = signal(new Set<number>());
  readonly exclusions = signal(new Set<number>());
  readonly matching = signal(false);
  get count() {
    return this.ids().size - this.exclusions().size;
  }
  has(id: number) {
    return this.ids().has(id) && !this.exclusions().has(id);
  }
  selectedIds(): number[] {
    return [...this.ids()].filter((id) => !this.exclusions().has(id));
  }
  all(ids: number[]) {
    this.clear();
    this.ids.set(new Set(ids));
    this.matching.set(true);
  }
  toggle(id: number, checked: boolean) {
    if (this.matching() && this.ids().has(id)) {
      const excluded = new Set(this.exclusions());
      if (checked) excluded.delete(id);
      else excluded.add(id);
      this.exclusions.set(excluded);
    } else {
      const next = new Set(this.ids());
      if (checked) next.add(id);
      else next.delete(id);
      this.ids.set(next);
    }
    if (!this.count) this.clear();
  }
  clear() {
    this.matching.set(false);
    this.ids.set(new Set());
    this.exclusions.set(new Set());
  }
}
