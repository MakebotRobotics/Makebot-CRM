import { Component, computed, inject, input, output, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { MatAutocompleteModule } from '@angular/material/autocomplete';
import { MatButtonModule } from '@angular/material/button';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { EMPTY, catchError, switchMap, timer } from 'rxjs';
import { School } from './forms';
@Component({
  selector: 'app-school-typeahead, app-entity-typeahead',
  imports: [ReactiveFormsModule, MatAutocompleteModule, MatButtonModule],
  template: ` <div>
      <input
        [attr.aria-label]="label()"
        [placeholder]="'Search by ' + label().toLowerCase() + ' name'"
        [formControl]="search"
        [matAutocomplete]="schools"
      />
      <button type="button" mat-button (click)="select(null)">Clear</button>
    </div>
    <mat-autocomplete #schools="matAutocomplete" [displayWith]="display">
      @for (s of results(); track s.id) {
        <mat-option [value]="s">{{ display(s) }}</mat-option>
      }
      @if (status()) {
        <mat-option disabled>{{ status() }}</mat-option>
      }
    </mat-autocomplete>`,
  styles: [
    'div{display:flex;align-items:center}input{min-width:0;flex:1;padding:12px;border:1px solid #adbbcd;border-radius:8px;font:inherit}',
  ],
})
export class EntityTypeahead {
  readonly entity = input<'schools' | 'centres' | 'franchisees'>('schools');
  readonly label = computed(
    () => ({ schools: 'School', centres: 'Centre', franchisees: 'Franchisee' })[this.entity()],
  );
  readonly picked = output<School>();
  private http = inject(HttpClient);
  readonly search = new FormControl<string | School>('', { nonNullable: true });
  readonly selected = output<number | null>();
  readonly unresolved = output<boolean>();
  readonly results = signal<School[]>([]);
  readonly status = signal('');
  display = (s: School | string | null) =>
    typeof s === 'string' ? s : s ? s.name + (s.city ? ' - ' + s.city : '') : '';
  select(s: School | null) {
    this.search.setValue(s ?? '');
  }
  constructor() {
    this.search.valueChanges
      .pipe(
        switchMap((value) => {
          this.results.set([]);
          this.status.set('');
          this.selected.emit(typeof value === 'string' ? null : value.id);
          this.unresolved.emit(typeof value === 'string' && !!value.trim());
          if (typeof value !== 'string') this.picked.emit(value);
          if (typeof value !== 'string' || !value.trim()) return EMPTY;
          this.status.set('Searching…');
          return timer(300).pipe(
            switchMap(() =>
              this.http.get<School[]>('/api/v1/lookups/' + this.entity(), {
                params: { q: value.trim() },
              }),
            ),
            catchError(() => {
              this.status.set('Could not load ' + this.entity() + '. Try again.');
              return EMPTY;
            }),
          );
        }),
        takeUntilDestroyed(),
      )
      .subscribe((rows) => {
        this.results.set(rows);
        this.status.set(rows.length ? '' : 'No ' + this.entity() + ' found');
      });
  }
}
export { EntityTypeahead as SchoolTypeahead };
