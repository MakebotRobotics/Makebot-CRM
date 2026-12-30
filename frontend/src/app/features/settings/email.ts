import { Component, DestroyRef, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { ActivatedRoute } from '@angular/router';
import { FormControl, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import {
  MAT_DIALOG_DATA,
  MatDialog,
  MatDialogModule,
  MatDialogRef,
} from '@angular/material/dialog';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { filter, finalize, map } from 'rxjs';
import { AuthService } from '../../core/auth/auth.service';
import { friendlyError } from '../../core/models/api';
import { ConfirmDialog, EmptyState, PageHeader } from '../../shared/components';
import { StatusChip } from '../../shared/directory/data-table';

const endpoint = '/api/v1/email-accounts';
interface EmailAccount {
  id: number;
  emailAddress: string;
  status: 'CONNECTED' | 'REVOKED' | 'ERROR';
  connectedAt: string;
  lastError: string | null;
}
const reasons: Record<string, string> = {
  cancelled: 'Google authorization was cancelled. You can try again.',
  'invalid-state': 'The connection link was invalid, expired, or already used. Start again.',
  permission: 'An administrator must connect the Gmail account.',
  google: 'Gmail could not be connected. Try connecting again.',
};

@Component({
  imports: [PageHeader, EmptyState, StatusChip, MatButtonModule, DatePipe],
  template: `
    <app-page-header title="Email account" />
    @if (result(); as message) {
      <p class="banner" [attr.role]="message.error ? 'alert' : 'status'">{{ message.text }}</p>
    }
    @if (notice()) {
      <p class="banner" role="status">{{ notice() }}</p>
    }
    @if (actionError()) {
      <p role="alert">{{ actionError() }}</p>
    }
    @if (loading()) {
      <p role="status">Loading email accounts…</p>
    } @else if (notConfigured()) {
      <section class="card">
        <h2>Gmail is not configured</h2>
        <p>{{ error() }}</p>
        <button mat-button (click)="load()">Retry</button>
      </section>
    } @else if (error()) {
      <section class="card" role="alert">
        {{ error() }} <button mat-button (click)="load()">Retry</button>
      </section>
    } @else {
      @if (admin()) {
        <button mat-flat-button [disabled]="busy()" (click)="connect()">Connect Gmail</button>
      }
      @for (account of accounts(); track account.id) {
        <section class="card account">
          <div class="heading">
            <h2>{{ account.emailAddress }}</h2>
            <app-status-chip [status]="account.status" />
          </div>
          <p>Connected since {{ account.connectedAt | date: 'medium' }}</p>
          @if (account.lastError) {
            <p role="status">{{ account.lastError }}</p>
          }
          @if (admin()) {
            <div class="heading">
              @if (account.status === 'CONNECTED') {
                <button mat-stroked-button [disabled]="busy()" (click)="test(account)">
                  Send test email
                </button>
              }
              @if (account.status !== 'REVOKED') {
                <button mat-button [disabled]="busy()" (click)="disconnect(account)">
                  Disconnect
                </button>
              }
            </div>
          }
        </section>
      } @empty {
        <section class="card account">
          <app-empty-state message="No Gmail account is connected." />
        </section>
      }
    }
  `,
  styles: [
    '.account{margin-top:16px;max-width:780px}.heading{display:flex;align-items:center;gap:12px;flex-wrap:wrap}.heading h2{margin:0;font-size:1.15rem;overflow-wrap:anywhere}.banner{padding:12px;border-radius:8px;background:#edf4ff}',
  ],
})
export class EmailSettings {
  private readonly http = inject(HttpClient);
  private readonly auth = inject(AuthService);
  private readonly dialog = inject(MatDialog);
  private readonly destroy = inject(DestroyRef);
  readonly admin = () => this.auth.user()?.role === 'ADMIN';
  readonly accounts = signal<EmailAccount[]>([]);
  readonly loading = signal(false);
  readonly busy = signal(false);
  readonly notConfigured = signal(false);
  readonly error = signal('');
  readonly actionError = signal('');
  readonly notice = signal('');
  readonly result = toSignal(
    inject(ActivatedRoute).queryParamMap.pipe(
      map((query) => {
        const result = query.get('result');
        if (result === 'connected') return { error: false, text: 'Gmail connected.' };
        if (result === 'error') {
          const reason = query.get('reason') ?? '';
          return {
            error: true,
            text: Object.hasOwn(reasons, reason) ? reasons[reason] : reasons['google'],
          };
        }
        return null;
      }),
    ),
  );

  constructor() {
    this.load();
  }

  load() {
    if (this.loading()) return;
    this.loading.set(true);
    this.error.set('');
    this.notConfigured.set(false);
    this.http
      .get<EmailAccount[]>(endpoint)
      .pipe(
        takeUntilDestroyed(this.destroy),
        finalize(() => this.loading.set(false)),
      )
      .subscribe({
        next: (accounts) => this.accounts.set(accounts),
        error: (error: HttpErrorResponse) => {
          this.notConfigured.set(
            error.status === 409 && error.error?.code === 'GMAIL_NOT_CONFIGURED',
          );
          this.error.set(friendlyError(error));
        },
      });
  }

  connect() {
    if (!this.admin() || this.busy()) return;
    this.busy.set(true);
    this.actionError.set('');
    this.http
      .get<{ authUrl: string }>(endpoint + '/gmail/connect')
      .pipe(
        takeUntilDestroyed(this.destroy),
        finalize(() => this.busy.set(false)),
      )
      .subscribe({
        next: ({ authUrl }) => {
          const target = URL.canParse(authUrl) ? new URL(authUrl) : null;
          if (
            target?.origin === 'https://accounts.google.com' &&
            target.pathname === '/o/oauth2/v2/auth'
          ) {
            window.location.assign(target.href);
          } else {
            this.actionError.set('The Gmail connection link is invalid. Try again.');
          }
        },
        error: (error) => this.actionError.set(friendlyError(error)),
      });
  }

  disconnect(account: EmailAccount) {
    if (!this.admin() || this.busy()) return;
    this.dialog
      .open(ConfirmDialog, {
        data: {
          title: 'Disconnect Gmail?',
          message: 'Disconnect ' + account.emailAddress + '?',
          confirm: 'Disconnect',
        },
      })
      .afterClosed()
      .pipe(filter(Boolean), takeUntilDestroyed(this.destroy))
      .subscribe(() => {
        if (this.busy()) return;
        this.busy.set(true);
        this.actionError.set('');
        this.notice.set('');
        this.http
          .delete(endpoint + '/' + account.id)
          .pipe(
            takeUntilDestroyed(this.destroy),
            finalize(() => this.busy.set(false)),
          )
          .subscribe({
            next: () => {
              this.notice.set('Gmail disconnected.');
              this.load();
            },
            error: (error) => this.actionError.set(friendlyError(error)),
          });
      });
  }

  test(account: EmailAccount) {
    if (!this.admin() || this.busy()) return;
    this.dialog
      .open(TestEmailDialog, {
        data: { id: account.id, defaultRecipient: this.auth.user()?.email ?? '' },
      })
      .afterClosed()
      .pipe(takeUntilDestroyed(this.destroy))
      .subscribe((result) => {
        if (result === 'sent') this.notice.set('Test email sent.');
        if (result) this.load();
      });
  }
}

@Component({
  imports: [ReactiveFormsModule, MatButtonModule, MatDialogModule],
  template: `
    <h2 mat-dialog-title>Send test email</h2>
    <form (ngSubmit)="send()">
      <mat-dialog-content>
        <label>Recipient <input type="email" autocomplete="email" [formControl]="to" /></label>
        <p>Leave blank to send to {{ data.defaultRecipient }}.</p>
        @if (to.invalid && to.touched) {
          <p role="alert">Enter one valid email address.</p>
        }
        @if (error()) {
          <p role="alert">{{ error() }}</p>
        }
      </mat-dialog-content>
      <mat-dialog-actions>
        <button mat-button type="button" [disabled]="busy()" (click)="cancel()">Close</button>
        <button mat-flat-button type="submit" [disabled]="busy() || to.invalid">
          {{ busy() ? 'Sending…' : 'Send' }}
        </button>
      </mat-dialog-actions>
    </form>
  `,
})
export class TestEmailDialog {
  readonly data = inject<{ id: number; defaultRecipient: string }>(MAT_DIALOG_DATA);
  private readonly http = inject(HttpClient);
  private readonly ref = inject(MatDialogRef<TestEmailDialog>);
  private readonly destroy = inject(DestroyRef);
  private reconnect = false;
  readonly to = new FormControl('', {
    nonNullable: true,
    validators: [Validators.email, Validators.maxLength(254)],
  });
  readonly busy = signal(false);
  readonly error = signal('');

  cancel() {
    this.ref.close(this.reconnect ? 'reconnect' : undefined);
  }

  send() {
    this.to.markAsTouched();
    if (this.to.invalid || this.busy() || this.reconnect) return;
    this.busy.set(true);
    this.ref.disableClose = true;
    this.error.set('');
    const to = this.to.value.trim();
    this.http
      .post(endpoint + '/' + this.data.id + '/test-send', to ? { to } : {})
      .pipe(
        takeUntilDestroyed(this.destroy),
        finalize(() => {
          this.busy.set(false);
          this.ref.disableClose = this.reconnect;
        }),
      )
      .subscribe({
        next: () => this.ref.close('sent'),
        error: (error: HttpErrorResponse) => {
          this.reconnect = error.error?.code === 'GMAIL_RECONNECT';
          this.error.set(friendlyError(error));
        },
      });
  }
}
