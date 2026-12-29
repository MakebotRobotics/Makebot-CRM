import { Component, inject, signal, viewChild, DestroyRef } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Subject, switchMap, catchError, EMPTY, startWith, filter, finalize, map } from 'rxjs';
import { AuthService } from '../../core/auth/auth.service';
import { ConfirmDialog } from '../../shared/components';
import { DynamicForm } from '../../shared/records/dynamic-form';
import { Saved } from '../../shared/records/links';
import { Kind } from '../../shared/records/forms';
import { archiveWarning, errorText, LifecycleResult } from '../../shared/directory/state';

@Component({
  imports: [DynamicForm, MatButtonModule, RouterLink],
  template: ` <section class="card">
    <a [routerLink]="['/directory', type]">Back to Directory</a>
    @if (error()) {
      <h2 role="alert">{{ error() }}</h2>
      <button mat-button (click)="reload.next()">Reload</button>
    } @else if (record(); as r) {
      <h1>Edit {{ kind }} #{{ r.id }}</h1>
      @if (r.status === 'ARCHIVED') {
        <p role="status">This record is archived</p>
      }
      @for (item of [r]; track item.id + ':' + item.version + ':' + item.status) {
        <app-dynamic-form
          [kind]="kind"
          [locked]="busy()"
          [existing]="item"
          (reload)="reload.next()"
          (missing)="notFound()"
          (savingChange)="busy.set($event)"
        />
      }
      @if (admin) {
        <button mat-stroked-button [disabled]="busy()" (click)="changeStatus(r)">
          {{ r.status === 'ARCHIVED' ? 'Restore' : 'Archive' }}
        </button>
      }
    } @else {
      <p role="status">Loading record…</p>
    }
  </section>`,
  styles: [
    'section{max-width:960px}h1{margin-top:16px}p{padding:14px;background:#edf4ff;border-radius:8px}a{color:#1656a4}',
  ],
})
export class EditRecord {
  private route = inject(ActivatedRoute);
  private http = inject(HttpClient);
  private auth = inject(AuthService);
  private dialog = inject(MatDialog);
  private snack = inject(MatSnackBar);
  private destroy = inject(DestroyRef);
  readonly admin = this.auth.user()?.role === 'ADMIN';
  readonly record = signal<Saved | null>(null);
  readonly error = signal('');
  readonly busy = signal(false);
  readonly child = viewChild(DynamicForm);
  readonly reload = new Subject<void>();
  type = '';
  kind: Kind = 'School';
  url = '';
  constructor() {
    this.route.params
      .pipe(
        switchMap((p) => {
          this.type = p['type'];
          this.kind = (
            {
              students: 'Student',
              schools: 'School',
              mentors: 'Mentor',
              centres: 'Centre',
              franchisees: 'Franchisee',
            } as Record<string, Kind>
          )[this.type];
          this.url = '/api/v1/' + this.type + '/' + p['id'];
          return this.reload.pipe(
            startWith(null),
            switchMap(() => {
              this.record.set(null);
              this.error.set('');
              return this.http.get<Saved>(this.url).pipe(
                catchError((e) => {
                  this.error.set(e.status === 404 ? 'Record not found' : errorText(e));
                  return EMPTY;
                }),
              );
            }),
          );
        }),
        takeUntilDestroyed(),
      )
      .subscribe((r) => this.record.set(r));
  }
  notFound() {
    this.record.set(null);
    this.error.set('Record not found');
  }
  canLeave() {
    if (!this.auth.user()) return true;
    if (this.busy()) return false;
    if (!this.child()?.form().dirty) return true;
    return this.dialog
      .open(ConfirmDialog, {
        data: {
          title: 'Discard unsaved changes?',
          message: 'Your edits will be lost.',
          confirm: 'Discard',
        },
      })
      .afterClosed()
      .pipe(map(Boolean));
  }
  changeStatus(r: Saved) {
    if (!this.admin || this.busy()) return;
    const action = r.status === 'ACTIVE' ? 'Archive' : 'Restore';
    this.dialog
      .open(ConfirmDialog, {
        data: {
          title: action + ' ' + this.kind + '?',
          message: this.child()?.form().dirty
            ? 'Unsaved changes will be discarded.'
            : action + ' this record?',
          confirm: action,
        },
      })
      .afterClosed()
      .pipe(
        filter(Boolean),
        switchMap(() => {
          this.busy.set(true);
          return this.http
            .post<LifecycleResult>(this.url + '/' + action.toLowerCase(), {})
            .pipe(finalize(() => this.busy.set(false)));
        }),
        takeUntilDestroyed(this.destroy),
      )
      .subscribe({
        next: (result) => {
          const warning = action === 'Archive' ? archiveWarning(result) : '';
          this.snack.open(this.kind + ' ' + action.toLowerCase() + 'd.' + warning, 'Dismiss', {
            duration: warning ? 8000 : 4000,
          });
          this.reload.next();
        },
        error: (e) => {
          if (e.status === 404) this.notFound();
          else this.snack.open(errorText(e), 'Dismiss', { duration: 5000 });
        },
      });
  }
}
