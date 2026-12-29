import { HttpClient } from '@angular/common/http';
import { concatMap, from, tap, toArray } from 'rxjs';
import { Kind } from './forms';

export type Group = 'schools' | 'centres';
interface Summary {
  id: number;
  name: string;
}
interface Dates {
  primary: boolean;
  joinedOn: string | null;
  leftOn: string | null;
}
interface Link extends Summary, Dates {}
export interface Saved {
  id: number;
  version: number;
  status: 'ACTIVE' | 'ARCHIVED';
  name?: string;
  firstName?: string;
  lastName?: string;
  city: string | null;
  email?: string;
  phone?: string;
  franchiseeId?: number | null;
  franchiseeName?: string | null;
  school?: Summary | null;
  schools?: Summary[];
  centres?: (Summary | ({ centreId: number; name: string } & Dates))[];
}
function link(item: Summary): Link {
  return { id: item.id, name: item.name, primary: false, joinedOn: null, leftOn: null };
}
function dates({ primary, joinedOn, leftOn }: Dates) {
  return { primary, joinedOn, leftOn };
}
export class Links {
  schools: Link[] = [];
  centres: Link[] = [];
  private original: Record<Group, Link[]> = { schools: [], centres: [] };
  constructor(record?: Saved) {
    this.schools = (record?.schools ?? []).map(link);
    this.centres = (record?.centres ?? []).map((c) =>
      'centreId' in c ? { id: c.centreId, name: c.name, ...dates(c) } : link(c),
    );
    this.original = { schools: [...this.schools], centres: [...this.centres] };
  }
  add(group: Group, item: Summary) {
    if (this[group].some((row) => row.id === item.id)) return;
    this[group] = [
      ...this[group],
      this.original[group].find((r) => r.id === item.id) ?? link(item),
    ];
    if (group === 'centres' && this.centres.at(-1)?.primary) this.primary(item.id);
  }
  remove(group: Group, id: number) {
    this[group] = this[group].filter((row) => row.id !== id);
  }
  primary(id: number | null) {
    this.centres = this.centres.map((row) => ({ ...row, primary: row.id === id }));
  }
  joined(id: number, date: string) {
    this.centres = this.centres.map((row) =>
      row.id === id ? { ...row, joinedOn: date || null } : row,
    );
  }
  create(kind: Kind) {
    if (kind === 'Mentor')
      return { schoolIds: this.schools.map((r) => r.id), centreIds: this.centres.map((r) => r.id) };
    if (kind === 'Student')
      return { centres: this.centres.map((row) => ({ centreId: row.id, ...dates(row) })) };
    return {};
  }
  sync(http: HttpClient, url: string, kind: Kind) {
    const changes: { group: Group; row: Link; remove: boolean }[] = [];
    for (const group of ['schools', 'centres'] as const) {
      const before = this.original[group];
      for (const row of this[group]) {
        const old = before.find((r) => r.id === row.id);
        if (!old || old.primary !== row.primary || old.joinedOn !== row.joinedOn)
          changes.push({ group, row, remove: false });
      }
      for (const row of before)
        if (!this[group].some((r) => r.id === row.id)) changes.push({ group, row, remove: true });
    }
    // Link the new primary before removing old links. Keep successful steps for a retry.
    changes.sort(
      (a, b) =>
        Number(a.remove) - Number(b.remove) || Number(b.row.primary) - Number(a.row.primary),
    );
    return from(changes).pipe(
      concatMap(({ group, row, remove }) => {
        const path = url + '/' + group + '/' + row.id;
        const request = remove
          ? http.delete(path)
          : http.put(path, kind === 'Student' ? dates(row) : {});
        return request.pipe(
          tap(() => {
            this.original[group] = this.original[group].filter((r) => r.id !== row.id);
            if (!remove) {
              if (row.primary)
                this.original[group] = this.original[group].map((r) => ({ ...r, primary: false }));
              this.original[group].push(row);
            }
          }),
        );
      }),
      toArray(),
    );
  }
}
