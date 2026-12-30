import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { TitleCasePipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { ActivatedRoute, NavigationEnd, Router, RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatTooltipModule } from '@angular/material/tooltip';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import {
  EMPTY,
  Subject,
  filter,
  switchMap,
  distinctUntilChanged,
  map,
  startWith,
  catchError,
  finalize,
  merge,
  takeUntil,
} from 'rxjs';
import { AuthService } from '../../core/auth/auth.service';
import { PageHeader, EmptyState, ConfirmDialog } from '../../shared/components';
import { DataTable } from '../../shared/directory/data-table';
import { FilterBar } from '../../shared/directory/filter-bar';
import { SpreadsheetApi, selectionExport } from '../import-export/spreadsheet-api';
import {
  types,
  params,
  readState,
  State,
  Page,
  Row,
  Selection,
  nameOf,
  errorText,
  LifecycleResult,
  archiveWarning,
} from '../../shared/directory/state';

@Component({
  imports: [
    TitleCasePipe,
    RouterLink,
    MatButtonModule,
    MatTooltipModule,
    PageHeader,
    EmptyState,
    DataTable,
    FilterBar,
  ],
  templateUrl: './directory.html',
  styleUrl: './directory.scss',
})
export class Directory {
  private router = inject(Router);
  private route = inject(ActivatedRoute);
  private http = inject(HttpClient);
  private dialog = inject(MatDialog);
  private snack = inject(MatSnackBar);
  private destroy = inject(DestroyRef);
  private spreadsheets = inject(SpreadsheetApi);
  readonly exporting = signal(false);
  readonly role = inject(AuthService).user()?.role;
  readonly admin = this.role === 'ADMIN';
  readonly types = types;
  readonly state = signal(this.snapshot());
  readonly page = signal<Page | null>(null);
  readonly error = signal('');
  readonly selection = new Selection();
  readonly pending = signal(false);
  readonly busy = signal(false);
  readonly full = computed(
    () =>
      !!this.page()?.content.length && this.page()!.content.every((r) => this.selection.has(r.id)),
  );
  readonly reload = new Subject<void>();
  private cancel = new Subject<void>();
  private snapshot() {
    const s = this.route.snapshot;
    return readState(s.params['type'], s.queryParams, this.admin);
  }
  constructor() {
    merge(
      this.router.events.pipe(
        filter((e) => e instanceof NavigationEnd),
        startWith(null),
        map(() => this.router.url),
        distinctUntilChanged(),
      ),
      this.reload,
    )
      .pipe(
        switchMap(() => {
          const next = this.snapshot();
          const old = this.state();
          if (
            next.type !== old.type ||
            JSON.stringify(next.filters) !== JSON.stringify(old.filters)
          )
            this.clear();
          this.state.set(next);
          this.page.set(null);
          this.error.set('');
          return this.http.get<Page>('/api/v1/' + next.type, { params: params(next) }).pipe(
            catchError((e) => {
              this.error.set(errorText(e));
              return EMPTY;
            }),
          );
        }),
        takeUntilDestroyed(),
      )
      .subscribe((page) => {
        if (this.state().page > 0 && !page.content.length) {
          this.update({ page: Math.max(0, Math.ceil(page.totalElements / this.state().size) - 1) });
          return;
        }
        this.page.set(page);
      });
  }
  update(change: Partial<State>) {
    const next = { ...this.state(), page: 0, ...change };
    const clean = readState(next.type, params(next), this.admin);
    void this.router.navigate(['/directory', next.type], { queryParams: params(clean) });
  }
  view(r: Row) {
    void this.router.navigate(['/profile', this.state().type, r.id]);
  }
  clear() {
    this.cancel.next();
    this.selection.clear();
  }
  all() {
    if (this.pending()) return;
    this.pending.set(true);
    const s = this.state();
    this.http
      .post<{ ids: number[]; count: number }>('/api/v1/directory/' + s.type + '/ids', {
        filters: s.filters,
        excludeIds: [...this.selection.exclusions()],
      })
      .pipe(
        takeUntil(this.cancel),
        takeUntilDestroyed(this.destroy),
        finalize(() => this.pending.set(false)),
      )
      .subscribe({
        next: (r) => this.selection.all(r.ids),
        error: (e) => this.notify(errorText(e)),
      });
  }
  notify(message: string) {
    this.snack.open(message, 'Dismiss', { duration: 5000 });
  }
  exportSelection() {
    if (
      (this.role !== 'ADMIN' && this.role !== 'STAFF') ||
      !this.selection.count ||
      this.exporting()
    )
      return;
    const { type, filters } = this.state();
    this.exporting.set(true);
    this.spreadsheets
      .export(selectionExport(type, filters, this.selection))
      .pipe(
        takeUntilDestroyed(this.destroy),
        finalize(() => this.exporting.set(false)),
      )
      .subscribe({ error: (error) => this.notify(error.message) });
  }
  confirm(row: Row) {
    if (!this.admin || this.busy()) return;
    const type = this.state().type;
    const action = row.status === 'ACTIVE' ? 'Archive' : 'Restore';
    this.dialog
      .open(ConfirmDialog, {
        data: {
          title: action + ' record?',
          message: action + ' ' + nameOf(row) + '?',
          confirm: action,
        },
      })
      .afterClosed()
      .pipe(
        filter(Boolean),
        switchMap(() => {
          this.busy.set(true);
          return this.http
            .post<LifecycleResult>(
              '/api/v1/' + type + '/' + row.id + '/' + action.toLowerCase(),
              {},
            )
            .pipe(finalize(() => this.busy.set(false)));
        }),
        takeUntilDestroyed(this.destroy),
      )
      .subscribe({
        next: (result) => {
          this.clear();
          this.reload.next();
          const message = nameOf(row) + (action === 'Archive' ? ' archived.' : ' restored.');
          const warning = action === 'Archive' ? archiveWarning(result) : '';
          if (warning) this.snack.open(message + warning, 'Dismiss', { duration: 8000 });
          else this.notify(message);
        },
        error: (e) => this.notify(errorText(e)),
      });
  }
}
