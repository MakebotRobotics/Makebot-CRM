import { Component, computed, input, output } from '@angular/core';
import { TitleCasePipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { MatTableModule } from '@angular/material/table';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatMenuModule } from '@angular/material/menu';
import { MatButtonModule } from '@angular/material/button';
import { MatSortModule, Sort, SortDirection } from '@angular/material/sort';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { State, Row, Page, Selection, nameOf } from './state';
@Component({
  selector: 'app-status-chip',
  imports: [TitleCasePipe],
  template: '<span [class.old]="status()===\'ARCHIVED\'">{{status()|titlecase}}</span>',
  styles: [
    'span{background:#def6ea;color:#156247;border-radius:20px;padding:5px 10px;font-size:13px}.old{background:#edf0f5;color:#495973}',
  ],
})
export class StatusChip {
  readonly status = input.required<string>();
}
@Component({
  selector: 'app-data-table',
  imports: [
    MatTableModule,
    MatCheckboxModule,
    MatMenuModule,
    MatButtonModule,
    MatSortModule,
    MatPaginatorModule,
    RouterLink,
    StatusChip,
  ],
  template: ` <div class="scroll">
      <table
        mat-table
        [dataSource]="data().content"
        matSort
        [matSortActive]="state().sort.split(',')[0]"
        [matSortDirection]="direction()"
        (matSortChange)="sorted.emit($event)"
      >
        <ng-container matColumnDef="select">
          <th mat-header-cell *matHeaderCellDef>
            <mat-checkbox
              aria-label="Select this page"
              [disabled]="pending()"
              [checked]="!!data().content.length && selected() === data().content.length"
              [indeterminate]="selected() > 0 && selected() < data().content.length"
              (change)="togglePage($event.checked)"
            />
          </th>
          <td mat-cell *matCellDef="let row" (click)="$event.stopPropagation()">
            <mat-checkbox
              [disabled]="pending()"
              [aria-label]="'Select ' + name(row)"
              [checked]="selection().has(row.id)"
              (change)="selection().toggle(row.id, $event.checked)"
            /></td
        ></ng-container>
        @for (col of columns(); track col.key) {
          <ng-container [matColumnDef]="col.key"
            ><th
              mat-header-cell
              *matHeaderCellDef
              mat-sort-header
              [disabled]="related() || !sortable.includes(col.key)"
            >
              {{ col.label }}
            </th>
            <td mat-cell *matCellDef="let row">
              @switch (col.key) {
                @case ('name') {
                  <a
                    [routerLink]="['/profile', state().type, row.id]"
                    (click)="$event.stopPropagation()"
                    >{{ name(row) }}</a
                  >
                }
                @case ('school') {
                  {{ row.school?.name || '—' }}
                }
                @case ('centres') {
                  {{ centres(row) }}
                }
                @case ('status') {
                  <app-status-chip [status]="row.status" />
                }
                @default {
                  {{ row[col.key] || '—' }}
                }
              }
            </td></ng-container
          >
        }
        <ng-container matColumnDef="actions"
          ><th mat-header-cell *matHeaderCellDef>Actions</th>
          <td mat-cell *matCellDef="let row" (click)="$event.stopPropagation()">
            <button
              mat-icon-button
              [matMenuTriggerFor]="menu"
              [attr.aria-label]="'Actions for ' + name(row)"
            >
              ⋮
            </button>
            <mat-menu #menu="matMenu"
              ><a mat-menu-item [routerLink]="['/records', state().type, row.id, 'edit']">Edit</a>
              @if (admin()) {
                <button mat-menu-item (click)="action.emit(row)">
                  {{ row.status === 'ACTIVE' ? 'Archive' : 'Restore' }}
                </button>
              }
            </mat-menu>
          </td></ng-container
        >
        <tr mat-header-row *matHeaderRowDef="keys()"></tr>
        <tr mat-row *matRowDef="let row; columns: keys()" (click)="view.emit(row)"></tr>
      </table>
    </div>
    <mat-paginator
      [length]="data().totalElements"
      [pageIndex]="state().page"
      [pageSize]="state().size"
      [pageSizeOptions]="[10, 25, 50]"
      (page)="paged.emit($event)"
    />`,
  styles: [
    `
      .scroll {
        overflow: auto;
        border: 1px solid var(--crm-line);
        border-radius: 9px;
      }
      .mat-mdc-header-row {
        background: #f5f8fa;
        color: #475e74;
        height: 44px;
        font-size: 13px;
        font-weight: 600;
      }
      .mat-mdc-header-cell, .mat-mdc-cell { border-bottom-color: #e6ebef; }
      .mat-mdc-cell { font-size: 14px; color: #2b4157; }
      .mat-mdc-row { height: 52px; }
      .mat-mdc-row:focus-within { background: #f2faf8; }
      mat-paginator { font-size: 13px; }
      table,
      mat-paginator {
        background: white;
      }
      a {
        color: #125f58;
        font-weight: 600;
        text-decoration: none;
      }
      .mat-mdc-row {
        cursor: pointer;
      }
      .mat-mdc-row:hover {
        background: #f2faf8;
      }
      .mat-mdc-cell {
        max-width: 240px;
        overflow-wrap: anywhere;
      }
    `,
  ],
})
export class DataTable {
  readonly state = input.required<State>();
  readonly data = input.required<Page>();
  readonly admin = input(false);
  readonly editable = input(false);
  readonly pending = input(false);
  readonly related = input(false);
  readonly selection = input(new Selection());
  readonly sorted = output<Sort>();
  readonly paged = output<PageEvent>();
  readonly view = output<Row>();
  readonly action = output<Row>();
  readonly name = nameOf;
  readonly sortable = ['name', 'email', 'city'];
  readonly direction = computed(() => (this.state().sort.split(',')[1] || '') as SortDirection);
  readonly columns = computed(() => {
    if (this.related()) {
      return [
        { key: 'name', label: 'Name' },
        ...(this.state().type === 'students' ? [{ key: 'gradeClass', label: 'Grade' }] : []),
        ...(this.state().type === 'mentors' ? [{ key: 'designation', label: 'Designation' }] : []),
        { key: 'city', label: 'City' },
        { key: 'status', label: 'Status' },
      ];
    }
    const extra = {
      students: [
        { key: 'school', label: 'School' },
        { key: 'centres', label: 'Centres' },
      ],
      schools: [{ key: 'board', label: 'Board' }],
      mentors: [{ key: 'specialisation', label: 'Specialisation' }],
      centres: [
        { key: 'centreType', label: 'Centre type' },
        { key: 'franchiseeName', label: 'Franchisee' },
      ],
      franchisees: [
        { key: 'franchiseCode', label: 'Franchise code' },
        { key: 'territory', label: 'Territory' },
        { key: 'franchiseTier', label: 'Tier' },
      ],
    };
    return [
      { key: 'name', label: 'Name' },
      { key: 'email', label: 'Email' },
      { key: 'phone', label: 'Phone' },
      { key: 'city', label: 'City' },
      ...extra[this.state().type],
      { key: 'status', label: 'Status' },
    ];
  });
  readonly keys = computed(() => [
    ...(this.related() ? [] : ['select']),
    ...this.columns().map((c) => c.key),
    ...(this.editable() || this.admin() ? ['actions'] : []),
  ]);
  readonly selected = computed(
    () => this.data().content.filter((r) => this.selection().has(r.id)).length,
  );
  togglePage(on: boolean) {
    for (const r of this.data().content) this.selection().toggle(r.id, on);
  }
  centres(row: Row) {
    return row.centres?.map((c) => c.name).join(', ') || '—';
  }
}
