import { Component, TemplateRef, computed, input } from '@angular/core';
import { NgTemplateOutlet, TitleCasePipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { PageHeader, EmptyState } from '../components';
import { StatusChip } from '../directory/data-table';
import { Kind, Row, nameOf } from '../directory/state';

@Component({
  selector: 'app-profile-shell',
  imports: [RouterLink, MatButtonModule, PageHeader, StatusChip, TitleCasePipe],
  template: `
    <nav aria-label="Breadcrumb">
      <a routerLink="/directory">Directory</a> ›
      <a [routerLink]="['/directory', type()]">{{ type() | titlecase }}</a>
      @if (record(); as row) {
        › <span aria-current="page">{{ name(row) }}</span>
      }
    </nav>
    <a mat-button [routerLink]="['/directory', type()]">Back</a>
    @if (record(); as row) {
      <header class="card">
        <div class="identity">
          <span class="avatar" aria-hidden="true">{{ initials() }}</span>
          <div>
            <app-page-header [title]="name(row)" />
            <div class="chips">
              <span class="type">{{ label() }}</span
              ><app-status-chip [status]="row.status" />
            </div>
            <div class="contacts">
              @if (row.email) {
                <span>{{ row.email }}</span>
              }
              @if (row.phone) {
                <span>{{ row.phone }}</span>
              }
              @if (row.city) {
                <span>{{ row.city }}</span>
              }
            </div>
          </div>
        </div>
        <div class="actions"><ng-content select="[profile-actions]" /></div>
      </header>
      @if (row.status === 'ARCHIVED') {
        <p class="archive" role="status">This record is archived</p>
      }
    }
    <ng-content />
  `,
  styles: [
    `
      nav {
        color: #526883;
        margin-bottom: 4px;
      }
      a {
        color: #1656a4;
      }
      header,
      .identity,
      .chips,
      .contacts,
      .actions {
        display: flex;
        align-items: center;
        gap: 12px;
        flex-wrap: wrap;
      }
      header {
        justify-content: space-between;
        margin: 8px 0 16px;
      }
      .avatar,
      .type {
        background: #e6f0ff;
        color: #174f98;
        border-radius: 24px;
        padding: 7px 11px;
      }
      .avatar {
        display: grid;
        place-items: center;
        width: 50px;
        height: 50px;
        font-weight: 700;
        font-size: 20px;
      }
      .contacts {
        color: #526883;
        margin-top: 12px;
        overflow-wrap: anywhere;
      }
      .archive {
        padding: 12px;
        border-radius: 8px;
        background: #fff1d7;
        color: #694600;
      }
    `,
  ],
})
export class ProfileShell {
  readonly type = input.required<Kind>();
  readonly label = input.required<string>();
  readonly record = input<Pick<
    Row,
    'name' | 'firstName' | 'lastName' | 'email' | 'phone' | 'city' | 'status'
  > | null>(null);
  readonly name = nameOf;
  readonly initials = computed(() => {
    const row = this.record();
    return row
      ? nameOf(row)
          .trim()
          .split(/\s+/)
          .slice(0, 2)
          .map((part) => part.charAt(0))
          .join('')
          .toUpperCase() || '•'
      : '';
  });
}

export interface InfoField {
  label: string;
  value: string | number | null | undefined;
  href?: string;
}

@Component({
  selector: 'app-info-card',
  template: `
    <section class="card">
      <h2>{{ title() }}</h2>
      <dl>
        @for (item of fields(); track item.label) {
          <div>
            <dt>{{ item.label }}</dt>
            <dd>
              @if (item.href) {
                <a [href]="item.href" target="_blank" rel="noopener noreferrer">{{ item.value }}</a>
              } @else {
                {{ item.value ?? '—' }}
              }
            </dd>
          </div>
        }
      </dl>
      <ng-content />
    </section>
  `,
  styles: [
    `
      h2 {
        font-size: 1.15rem;
        margin-top: 0;
      }
      dl {
        display: grid;
        grid-template-columns: repeat(auto-fit, minmax(155px, 1fr));
        gap: 16px;
      }
      dt {
        color: #526883;
        font-size: 0.86rem;
      }
      dd {
        margin: 4px 0 0;
        white-space: pre-wrap;
        overflow-wrap: anywhere;
      }
    `,
  ],
})
export class InfoCard {
  readonly title = input.required<string>();
  readonly fields = input<InfoField[]>([]);
}

export interface RelatedRecord {
  id: number;
  name: string;
  role?: string | null;
  since?: string | null;
  primary?: boolean;
  joinedOn?: string | null;
  leftOn?: string | null;
}

@Component({
  selector: 'app-related-list',
  imports: [RouterLink, EmptyState, NgTemplateOutlet],
  template: `
    <section class="card">
      <h2>{{ title() }}</h2>
      <ng-content />
      @if (records().length) {
        <ul>
          @for (item of records(); track item.id) {
            <li>
              <a [routerLink]="['/profile', type(), item.id]">{{ item.name }}</a>
              @if (item.primary) {
                <span class="primary">Primary</span>
              }
              @if (item.role) {
                <span>Role: {{ item.role }}</span>
              }
              @if (item.since) {
                <span>Since: {{ item.since }}</span>
              }
              @if (item.joinedOn) {
                <span>Joined: {{ item.joinedOn }}</span>
              }
              @if (item.leftOn) {
                <span>Left: {{ item.leftOn }}</span>
              }
              <ng-container
                [ngTemplateOutlet]="actions() ?? null"
                [ngTemplateOutletContext]="{ $implicit: item }"
              />
            </li>
          }
        </ul>
      } @else {
        <app-empty-state message="No linked records." />
      }
    </section>
  `,
  styles: [
    `
      h2 {
        font-size: 1.15rem;
        margin-top: 0;
      }
      ul {
        list-style: none;
        padding: 0;
        margin-bottom: 0;
      }
      li {
        display: flex;
        align-items: center;
        gap: 12px;
        flex-wrap: wrap;
        padding: 10px 0;
        border-top: 1px solid #e5ecf4;
      }
      .primary {
        padding: 4px 8px;
        border-radius: 20px;
        background: #def6ea;
        color: #156247;
        font-size: 0.8rem;
      }
    `,
  ],
})
export class RelatedList {
  readonly title = input.required<string>();
  readonly type = input.required<Kind>();
  readonly records = input.required<RelatedRecord[]>();
  readonly actions = input<TemplateRef<{ $implicit: RelatedRecord }>>();
}
