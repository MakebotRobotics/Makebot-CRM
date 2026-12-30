import { Component, inject, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { DatePipe, TitleCasePipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { AuthService } from '../../core/auth/auth.service';
import { friendlyError } from '../../core/models/api';
import { PageHeader, StatCard, EmptyState } from '../../shared/components';
const types = ['students', 'schools', 'mentors', 'centres'] as const;
interface Summary {
  totals: Record<(typeof types)[number], number>;
  archived: Record<(typeof types)[number], number>;
  recent: { id: number; type: string; name: string; createdAt: string }[];
  emailStats: { campaigns: number; sent: number; failed: number };
}
@Component({ selector: 'app-contact-overview',
  imports: [PageHeader, StatCard, EmptyState, MatButtonModule, RouterLink, DatePipe, TitleCasePipe],
  template: ` <app-page-header title="Overview" />
    <div class="actions">
      @if (auth.user()?.role !== 'VIEWER') {
        <a mat-flat-button routerLink="/add">Add Record</a>
      }
      <a mat-stroked-button routerLink="/directory">Directory</a>
      @if (auth.user()?.role !== 'VIEWER') {
        <a mat-stroked-button routerLink="/import-export">Import</a>
      }
    </div>
    @if (error()) {
      <section class="card" role="alert">
        {{ error() }} <button mat-button (click)="load()">Retry</button>
      </section>
    } @else if (data(); as summary) {
      <div class="stats">
        @for (type of types; track type) {
          <app-stat-card [label]="type | titlecase" [value]="summary.totals[type]" />
        }
      </div>
      <div class="details">
        <section class="card">
          <h2>Recently added</h2>
          @for (row of summary.recent; track row.id) {
            <div class="row">
              <span
                ><a [routerLink]="['/profile', row.type, row.id]">{{ row.name }}</a
                ><small>{{ row.type | titlecase }}</small></span
              ><time>{{ row.createdAt | date: 'mediumDate' }}</time>
            </div>
          } @empty {
            <app-empty-state message="No records yet." />
          }
        </section>
        <section class="card">
          <h2>Email statistics</h2>
          @for (key of emailKeys; track key) {
            <div class="row">
              {{ key | titlecase }}<b>{{ summary.emailStats[key] }}</b>
            </div>
          }
        </section>
      </div>
    } @else {
      <p role="status">Loading dashboard…</p>
    }`,
})
export class Dashboard {
  readonly types = types;
  readonly emailKeys = ['campaigns', 'sent', 'failed'] as const;
  readonly auth = inject(AuthService);
  private http = inject(HttpClient);
  readonly data = signal<Summary | null>(null);
  readonly error = signal('');
  constructor() {
    this.load();
  }
  load() {
    this.error.set('');
    this.http
      .get<Summary>('/api/v1/dashboard/summary')
      .subscribe({ next: (s) => this.data.set(s), error: (e) => this.error.set(friendlyError(e)) });
  }
}

