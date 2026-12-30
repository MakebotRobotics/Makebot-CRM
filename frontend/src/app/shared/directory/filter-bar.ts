import { Component, input, output, inject, signal, effect } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { FormsModule, ReactiveFormsModule, FormControl } from '@angular/forms';
import { MatAutocompleteModule } from '@angular/material/autocomplete';
import { MatButtonModule } from '@angular/material/button';
import { Router } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { switchMap, timer, EMPTY, catchError, Subject } from 'rxjs';
import { EntityTypeahead } from '../records/school-typeahead';
import { franchiseTiers, genders } from '../records/forms';
import { State, filters, Filters, types, Kind, errorText } from './state';
interface Hit {
  id: number;
  name: string;
  city: string;
  type: string;
}
@Component({
  selector: 'app-filter-bar',
  imports: [
    FormsModule,
    ReactiveFormsModule,
    MatAutocompleteModule,
    MatButtonModule,
    EntityTypeahead,
  ],
  template: ` <div class="tools">
      <input
        type="search"
        [placeholder]="'Search ' + state().type"
        aria-label="Search current tab"
        [formControl]="query"
      />
      <input
        aria-label="Global quick search"
        placeholder="Search all records"
        [formControl]="quick"
        [matAutocomplete]="suggestions"
      />
      <mat-autocomplete #suggestions="matAutocomplete" (optionSelected)="open($event.option.value)">
        @for (hit of hits(); track hit.id) {
          <mat-option [value]="hit">{{ hit.name }} · {{ hit.group }} {{ hit.city }}</mat-option>
        }
        @if (note()) {
          <mat-option disabled>{{ note() }}</mat-option>
        }
      </mat-autocomplete>
      <button mat-stroked-button (click)="expanded = !expanded" [attr.aria-expanded]="expanded">
        Filters
      </button>
    </div>
    @if (expanded) {
      <div class="panel">
        @for (key of keys[state().type]; track key) {
          <label
            >{{ labels[key] }}
            @if (key === 'schoolId' || key === 'centreId' || key === 'franchiseeId') {
              <app-entity-typeahead
                [entity]="
                  key === 'schoolId' ? 'schools' : key === 'centreId' ? 'centres' : 'franchisees'
                "
                (selected)="draft[key] = $event?.toString() || ''"
                (picked)="names[$event.id] = $event.name"
              />
            } @else if (key === 'franchiseTier') {
              <select [(ngModel)]="draft[key]">
                <option value="">Any</option>
                @for (tier of franchiseTiers; track tier) {
                  <option [value]="tier">{{ tier }}</option>
                }
              </select>
            } @else if (key === 'gender') {
              <select [(ngModel)]="draft[key]">
                <option value="">Any</option>
                @for (g of genders; track g) {
                  <option>{{ g }}</option>
                }
              </select>
            } @else {
              <input [(ngModel)]="draft[key]" />
            }
          </label>
        }
        @if (admin()) {
          <label
            >Status<select [(ngModel)]="draft['status']">
              <option value="ACTIVE">Active</option>
              <option value="ARCHIVED">Archived</option>
            </select></label
          >
        }
        <button mat-flat-button (click)="apply()">Apply filters</button>
      </div>
    }
    <div class="chips">
      @for (key of applied(); track key) {
        <button (click)="remove(key)">{{ labels[key] }}: {{ chip(key) }} ×</button>
      }
      @if (applied().length || expanded) {
        <button mat-button (click)="clear()">Clear all</button>
      }
    </div>`,
  styles: [
    `
      .tools,
      .panel,
      .chips {
        display: flex;
        gap: 10px;
        flex-wrap: wrap;
        align-items: center;
      }
      .tools input {
        flex: 1;
        min-width: 150px;
        padding-left: 36px;
        background: white url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 24 24' fill='none' stroke='%235a7186' stroke-width='2'%3E%3Ccircle cx='10' cy='10' r='7'/%3E%3Cpath d='m15 15 6 6'/%3E%3C/svg%3E") no-repeat 11px center / 16px;
      }
      .panel {
        margin-top: 12px;
        padding: 15px;
        background: #f6f9fb;
        border-radius: 9px;
        align-items: end;
      }
      .panel label {
        display: grid;
        gap: 5px;
        font-size: 14px;
        max-width: 100%;
      }
      input,
      select {
        padding: 10px;
        border: 1px solid #cbd6e0;
        border-radius: 8px;
        font: 14px/1.4 "Segoe UI", Arial, sans-serif;
        background: white;
        color: #183454;
      }
      .chips:not(:empty) {
        margin-top: 12px;
      }
      .chips button:not([mat-button]) {
        background: #e3f4ef;
        color: #096559;
        font: 500 13px/1.4 "Segoe UI", Arial, sans-serif;
        padding: 6px 12px;
        cursor: pointer;
        border: none;
        border-radius: 22px;
        cursor: pointer;
      }
    `,
  ],
})
export class FilterBar {
  readonly state = input.required<State>();
  readonly admin = input(false);
  readonly change = output<Filters>();
  readonly keys = filters;
  readonly genders = genders;
  readonly franchiseTiers = franchiseTiers;
  readonly labels: Filters = {
    q: 'Search',
    schoolId: 'School',
    centreId: 'Centre',
    city: 'City',
    grade: 'Grade',
    gender: 'Gender',
    state: 'State',
    board: 'Board',
    specialisation: 'Specialisation',
    centreType: 'Centre type',
    franchiseeId: 'Franchisee',
    franchiseTier: 'Franchise tier',
    territory: 'Territory',
    status: 'Status',
  };
  names: Record<number, string> = {};
  draft: Filters = {};
  expanded = false;
  readonly query = new FormControl('', { nonNullable: true });
  readonly quick = new FormControl<string | Hit>('', { nonNullable: true });
  readonly hits = signal<(Hit & { group: Kind })[]>([]);
  readonly note = signal('');
  private router = inject(Router);
  private http = inject(HttpClient);
  private terms = new Subject<string | null>();
  constructor() {
    effect(() => {
      const s = this.state();
      this.terms.next(null);
      this.query.setValue(s.filters['q'] || '', { emitEvent: false });
      this.draft = { status: 'ACTIVE', gender: '', franchiseTier: '', ...s.filters };
      this.expanded = false;
    });
    this.query.valueChanges.pipe(takeUntilDestroyed()).subscribe((q) => this.terms.next(q));
    this.terms
      .pipe(
        switchMap((q) => (q === null ? EMPTY : timer(300))),
        takeUntilDestroyed(),
      )
      .subscribe(() => this.change.emit({ ...this.state().filters, q: this.query.value }));
    this.quick.valueChanges
      .pipe(
        switchMap((value) => {
          this.hits.set([]);
          this.note.set('');
          if (typeof value !== 'string' || value.trim().length < 2) return EMPTY;
          this.note.set('Searching…');
          return timer(300).pipe(
            switchMap(() =>
              this.http.get<Record<Kind, Hit[]>>('/api/v1/search', { params: { q: value.trim() } }),
            ),
            catchError((e) => {
              this.note.set(errorText(e));
              return EMPTY;
            }),
          );
        }),
        takeUntilDestroyed(),
      )
      .subscribe((groups) => {
        this.hits.set(
          types.flatMap((group) => (groups[group] ?? []).map((hit) => ({ ...hit, group }))),
        );
        this.note.set(this.hits().length ? '' : 'No results');
      });
  }
  open(hit: Hit & { group: Kind }) {
    this.quick.reset();
    void this.router.navigate(['/profile', hit.group, hit.id]);
  }
  applied() {
    return Object.keys(this.state().filters);
  }
  chip(key: string) {
    const v = this.state().filters[key];
    return key.endsWith('Id') ? this.names[+v] || '#' + v : v;
  }
  apply() {
    this.expanded = false;
    this.change.emit({ ...this.draft, q: this.query.value });
  }
  remove(key: string) {
    const f = { ...this.state().filters };
    delete f[key];
    this.change.emit(f);
  }
  clear() {
    this.expanded = false;
    this.query.reset();
    this.draft = { status: 'ACTIVE', gender: '', franchiseTier: '' };
    this.change.emit({});
  }
}
