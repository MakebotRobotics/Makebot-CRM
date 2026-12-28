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
import { FormGroup, ReactiveFormsModule } from '@angular/forms';
import {
  MatDialog,
  MatDialogModule,
  MatDialogRef,
  MAT_DIALOG_DATA,
} from '@angular/material/dialog';
import { MatButtonModule } from '@angular/material/button';
import { MatSnackBar } from '@angular/material/snack-bar';
import { EMPTY, catchError, finalize, switchMap, timer } from 'rxjs';
import { Kind, School, fields, labels, genders, schoolForm, studentForm, payload } from './forms';
import { SchoolTypeahead } from './school-typeahead';
import { Warning, recordError } from './record-error';

interface Saved {
  id: number;
  name?: string;
  firstName?: string;
  lastName?: string;
  city: string | null;
  email?: string;
  phone?: string;
}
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
  readonly form = computed<FormGroup>(() =>
    this.kind() === 'School' ? schoolForm() : studentForm(),
  );
  readonly keys = computed(() => fields[this.kind()]);
  readonly labels = labels;
  readonly genders = genders;
  readonly lookup = viewChild(SchoolTypeahead);
  readonly saving = signal(false);
  readonly warning = signal<Warning | null>(null);
  private http = inject(HttpClient);
  private dialog = inject(MatDialog);
  private snack = inject(MatSnackBar);
  private destroy = inject(DestroyRef);
  ngOnInit() {
    const form = this.form();
    form.valueChanges
      .pipe(
        switchMap(() => {
          this.warning.set(null);
          const { name, city } = form.getRawValue() as { name?: string; city: string };
          if (
            !name?.trim() ||
            !city.trim() ||
            this.saving() ||
            form.get('name')?.invalid ||
            form.get('city')?.invalid
          )
            return EMPTY;
          return timer(300).pipe(
            switchMap(() =>
              this.http.post<School[]>('/api/v1/schools/check-duplicates', {
                name: name.trim(),
                city: city.trim(),
              }),
            ),
            catchError(() => EMPTY),
          );
        }),
        takeUntilDestroyed(this.destroy),
      )
      .subscribe((matches) => {
        if (matches.length)
          this.warning.set({
            message:
              'A school with this name already exists in ' +
              form.controls['city'].value.trim() +
              '.',
            id: matches[0].id,
          });
      });
  }
  selectSchool(id: number | null) {
    this.form().get('schoolId')?.setValue(id);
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
    if (e['email']) return 'Enter a valid email address.';
    if (e['date']) return 'Enter a valid date that is not in the future.';
    if (e['url']) return 'Enter a full URL starting with https:// or http://.';
    return key === 'pinCode' ? 'Enter exactly six digits.' : 'This field is required.';
  }
  save() {
    const form = this.form();
    if (form.invalid || this.saving()) return;
    const kind = this.kind();
    const dialog = this.dialog;
    this.saving.set(true);
    this.savingChange.emit(true);
    this.warning.set(null);
    this.http
      .post<Saved>('/api/v1/' + kind.toLowerCase() + 's', payload(form))
      .pipe(
        finalize(() => {
          this.saving.set(false);
          this.savingChange.emit(false);
        }),
      )
      .subscribe({
        next: (r) => {
          const name = r.name || [r.firstName, r.lastName].filter(Boolean).join(' ');
          this.snack
            .open(kind + ' ' + name + ' created', 'View', { duration: 7000 })
            .onAction()
            .subscribe(() => preview(dialog, kind, r.id));
          form.reset();
          this.lookup()?.select(null);
          this.created.emit(r);
        },
        error: (e) => this.warning.set(recordError(e, form, kind)),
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
