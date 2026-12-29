import {
  Component,
  computed,
  inject,
  input,
  output,
  signal,
  viewChild,
  OnInit,
  DestroyRef,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { HttpClient } from '@angular/common/http';
import { FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import {
  MatDialog,
  MatDialogModule,
  MatDialogRef,
  MAT_DIALOG_DATA,
} from '@angular/material/dialog';
import { MatButtonModule } from '@angular/material/button';
import { MatSnackBar } from '@angular/material/snack-bar';
import { EMPTY, Subject, map, takeUntil, catchError, finalize, switchMap, timer } from 'rxjs';
import { Kind, School, fields, labels, genders, franchiseTiers, factories, payload } from './forms';
import { SchoolTypeahead } from './school-typeahead';
import { Warning, recordError, duplicateMessage } from './record-error';

import { Saved, Links, Group } from './links';
function preview(dialog: MatDialog, kind: Kind, id: number) {
  dialog.open(RecordPreview, { data: { kind, id } });
}
@Component({
  imports: [MatDialogModule, MatButtonModule],
  template: ` <h2 mat-dialog-title>{{ data.kind }} #{{ data.id }}</h2>
    <mat-dialog-content>
      @if (record(); as r) {
        <h3>{{ r.name || r.firstName }} {{ r.lastName }}</h3>
        <p>{{ r.city }}</p>
        <p>{{ r.email }}</p>
        <p>{{ r.phone }}</p>
      } @else {
        {{ status() }}
      }</mat-dialog-content
    ><mat-dialog-actions><button mat-button mat-dialog-close>Close</button></mat-dialog-actions>`,
})
class RecordPreview {
  readonly data = inject<{ kind: Kind; id: number }>(MAT_DIALOG_DATA);
  readonly record = signal<Saved | null>(null);
  readonly status = signal('Loading…');
  constructor() {
    inject(HttpClient)
      .get<Saved>('/api/v1/' + this.data.kind.toLowerCase() + 's/' + this.data.id)
      .pipe(takeUntilDestroyed())
      .subscribe({
        next: (r) => this.record.set(r),
        error: (e) =>
          this.status.set(
            e.status === 403 ? 'You do not have permission' : 'Could not load this record.',
          ),
      });
  }
}

@Component({
  selector: 'app-dynamic-form',
  imports: [ReactiveFormsModule, SchoolTypeahead, MatButtonModule],
  templateUrl: './dynamic-form.html',
  styleUrl: './dynamic-form.scss',
})
export class DynamicForm implements OnInit {
  readonly kind = input.required<Kind>();
  readonly savingChange = output<boolean>();
  readonly created = output<Saved>();
  readonly existing = input<Saved | null>(null);
  readonly initialSchool = input<School | null>(null);
  readonly locked = input(false);
  readonly reload = output<void>();
  readonly missing = output<void>();
  readonly archived = computed(() => this.existing()?.status === 'ARCHIVED');
  readonly form = computed<FormGroup>(() => factories[this.kind()]());
  links = new Links();
  readonly groups = computed<Group[]>(() =>
    this.kind() === 'Mentor'
      ? ['schools', 'centres']
      : this.kind() === 'Student'
        ? ['centres']
        : [],
  );
  private stopHints = new Subject<void>();
  readonly keys = computed(() => fields[this.kind()]);
  readonly labels = labels;
  readonly genders = genders;
  readonly franchiseTiers = franchiseTiers;
  readonly lookup = viewChild<SchoolTypeahead>('schoolPicker');
  readonly franchiseeLookup = viewChild<SchoolTypeahead>('franchiseePicker');
  readonly unresolvedFranchisee = signal(false);
  readonly saving = signal(false);
  readonly warning = signal<Warning | null>(null);
  private http = inject(HttpClient);
  private dialog = inject(MatDialog);
  private snack = inject(MatSnackBar);
  private destroy = inject(DestroyRef);
  ngOnInit() {
    const form = this.form();
    const row = this.existing();
    if (!row && this.initialSchool()) {
      form.get('schoolId')?.setValue(this.initialSchool()!.id, { emitEvent: false });
    }
    if (row) {
      this.links = new Links(row);
      form.addControl('version', new FormControl(row.version));
      for (const key of this.keys()) {
        const value = key === 'schoolId' ? row.school?.id : Reflect.get(row, key);
        if (value != null) form.get(key)?.setValue(value);
      }
      if (this.archived()) {
        form.disable();
        return;
      }
    }
    form.valueChanges
      .pipe(
        switchMap(() => {
          if (this.warning()?.conflict) return EMPTY;
          this.warning.set(null);
          const { name, city, email, firstName, franchiseCode } = payload(form);
          const franchisee = this.kind() === 'Franchisee';
          const person = this.kind() === 'Student' || this.kind() === 'Mentor';
          if (
            this.saving() ||
            (person
              ? !firstName || !email || form.get('email')?.invalid || form.get('firstName')?.invalid
              : !name ||
                (!franchisee && !city) ||
                form.get('name')?.invalid ||
                form.get('city')?.invalid ||
                form.get('franchiseCode')?.invalid)
          )
            return EMPTY;
          return timer(300).pipe(
            switchMap(() =>
              this.http.post<Saved[] | { hardMatches: Saved[] }>(
                this.path() + '/check-duplicates',
                person
                  ? { firstName, email }
                  : franchisee
                    ? { name, city, franchiseCode }
                    : { name, city },
              ),
            ),
            takeUntil(this.stopHints),
            catchError(() => EMPTY),
          );
        }),
        takeUntilDestroyed(this.destroy),
      )
      .subscribe((result) => {
        const match = (Array.isArray(result) ? result : result.hardMatches).find(
          (r) => r.id !== row?.id,
        );
        if (match)
          this.warning.set({
            id: match.id,
            message: duplicateMessage(this.kind(), form.get('city')?.value?.trim()),
          });
      });
  }
  ngAfterViewInit() {
    const row = this.existing();
    const school = row ? row.school : this.initialSchool();
    if (school) this.lookup()?.search.setValue({ ...school, city: null }, { emitEvent: false });
    if (row?.franchiseeId != null) {
      this.franchiseeLookup()?.search.setValue(
        { id: row.franchiseeId, name: row.franchiseeName ?? '#' + row.franchiseeId, city: null },
        { emitEvent: false },
      );
    }
  }
  private path() {
    return '/api/v1/' + this.kind().toLowerCase() + 's';
  }
  selectSchool(id: number | null) {
    this.selectRecord('schoolId', id);
  }
  selectRecord(key: 'schoolId' | 'franchiseeId', id: number | null) {
    const control = this.form().get(key);
    if (control && control.value !== id) {
      control.setValue(id);
      control.markAsDirty();
    }
  }
  addLink(group: Group, item: School, picker: SchoolTypeahead) {
    this.links.add(group, item);
    picker.select(null);
    this.changed();
  }
  changed() {
    this.form().markAsDirty();
    if (!this.warning()?.conflict && !this.warning()?.id) this.warning.set(null);
  }
  newSchool() {
    this.dialog
      .open(NewSchoolDialog, { width: '760px', maxWidth: '95vw' })
      .afterClosed()
      .pipe(takeUntilDestroyed(this.destroy))
      .subscribe((s) => {
        if (s) this.lookup()?.select(s);
      });
  }
  view(id: number) {
    preview(this.dialog, this.kind(), id);
  }
  message(key: string) {
    const c = this.form().get(key);
    if (!c?.touched || !c.errors) return '';
    const e = c.errors;
    if (e['server']) return e['server'];
    if (e['maxlength']) return 'Use at most ' + e['maxlength'].requiredLength + ' characters.';
    if (e['minlength']) return 'Use exactly ' + e['minlength'].requiredLength + ' characters.';
    if (e['min']) return 'Experience must be zero or more.';
    if (e['email']) return 'Enter a valid email address.';
    if (e['date']) return 'Enter a valid date that is not in the future.';
    if (e['url']) return 'Enter a full URL starting with https:// or http://.';
    return key === 'pinCode' ? 'Enter exactly six digits.' : 'This field is required.';
  }
  save() {
    const form = this.form();
    if (
      form.invalid ||
      this.unresolvedFranchisee() ||
      this.saving() ||
      this.locked() ||
      this.archived() ||
      this.warning()?.conflict
    )
      return;
    this.stopHints.next();
    const kind = this.kind();
    const dialog = this.dialog;
    this.saving.set(true);
    this.savingChange.emit(true);
    this.warning.set(null);
    const row = this.existing();
    const url = this.path() + '/' + row?.id;
    let savedFields = false;
    const request = row
      ? this.http.put<Saved>(url, payload(form)).pipe(
          switchMap((updated) => {
            savedFields = true;
            form.get('version')!.setValue(updated.version, { emitEvent: false });
            return this.links.sync(this.http, url, kind).pipe(map(() => updated));
          }),
        )
      : this.http.post<Saved>(this.path(), { ...payload(form), ...this.links.create(kind) });
    request
      .pipe(
        finalize(() => {
          this.saving.set(false);
          this.savingChange.emit(false);
        }),
      )
      .subscribe({
        next: (r) => {
          if (row) {
            form.markAsPristine();
            this.snack.open(kind + ' updated', 'Dismiss', { duration: 4000 });
            return;
          }
          this.links = new Links();
          const name = r.name || [r.firstName, r.lastName].filter(Boolean).join(' ');
          this.snack
            .open(kind + ' ' + name + ' created', 'View', { duration: 7000 })
            .onAction()
            .subscribe(() => preview(dialog, kind, r.id));
          form.reset();
          this.lookup()?.select(null);
          this.franchiseeLookup()?.select(null);
          this.created.emit(r);
        },
        error: (e) => {
          if (e.status === 404 && !savedFields && row) {
            this.missing.emit();
            return;
          }
          const warning = recordError(e, form, kind);
          if (savedFields)
            warning.message = 'Record saved, but not all links were saved. ' + warning.message;
          this.warning.set(warning);
        },
      });
  }
}
@Component({
  imports: [MatDialogModule, MatButtonModule, DynamicForm],
  template: ` <h2 mat-dialog-title>New School</h2>
    <mat-dialog-content
      ><app-dynamic-form
        kind="School"
        (savingChange)="ref.disableClose = $event"
        (created)="ref.close($event)"
    /></mat-dialog-content>
    <mat-dialog-actions
      ><button mat-button mat-dialog-close [disabled]="ref.disableClose">
        Cancel
      </button></mat-dialog-actions
    >`,
})
export class NewSchoolDialog {
  readonly ref = inject(MatDialogRef<NewSchoolDialog, Saved>);
}
