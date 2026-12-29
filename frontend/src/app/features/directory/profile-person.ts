import { Component, inject, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { finalize } from 'rxjs';
import { errorText } from '../../shared/directory/state';
import { ContactPerson } from './profile-model';

@Component({
  imports: [FormsModule, MatDialogModule, MatButtonModule],
  template: `
    <h2 mat-dialog-title>{{ data.person ? 'Edit contact person' : 'Add contact person' }}</h2>
    <form #form="ngForm" (ngSubmit)="save()">
      <mat-dialog-content>
        <label>Name <input name="name" required maxlength="150" [(ngModel)]="person.name" /></label>
        <label
          >Designation <input name="designation" maxlength="100" [(ngModel)]="person.designation"
        /></label>
        <label>Email <input name="email" type="email" email [(ngModel)]="person.email" /></label>
        <label>Phone <input name="phone" maxlength="30" [(ngModel)]="person.phone" /></label>
        <label
          ><input name="primary" type="checkbox" [(ngModel)]="person.primary" /> Primary
          contact</label
        >
        @if (error()) {
          <p role="alert">{{ error() }}</p>
        }
      </mat-dialog-content>
      <mat-dialog-actions>
        <button mat-button type="button" [disabled]="busy()" mat-dialog-close>Cancel</button>
        <button
          mat-flat-button
          type="submit"
          [disabled]="busy() || form.invalid || !person.name.trim()"
        >
          Save contact
        </button>
      </mat-dialog-actions>
    </form>
  `,
  styles: [
    'label{display:block;margin:10px 0}input:not([type=checkbox]){display:block;width:100%;padding:8px}',
  ],
})
export class ContactPersonDialog {
  readonly data = inject<{ base: string; person?: ContactPerson }>(MAT_DIALOG_DATA);
  private readonly http = inject(HttpClient);
  private readonly ref = inject(MatDialogRef<ContactPersonDialog>);
  private readonly destroyed = takeUntilDestroyed();
  readonly busy = signal(false);
  readonly error = signal('');
  readonly person = {
    name: this.data.person?.name ?? '',
    designation: this.data.person?.designation ?? '',
    email: this.data.person?.email ?? '',
    phone: this.data.person?.phone ?? '',
    primary: this.data.person?.primary ?? false,
  };

  save() {
    if (this.busy() || !this.person.name.trim()) return;
    const existing = this.data.person;
    const url = this.data.base + '/contact-persons' + (existing ? '/' + existing.id : '');
    const body = {
      name: this.person.name.trim(),
      designation: this.person.designation.trim() || null,
      email: this.person.email.trim() || null,
      phone: this.person.phone.trim() || null,
      primary: this.person.primary,
    };
    this.busy.set(true);
    this.ref.disableClose = true;
    this.error.set('');
    this.http
      .request(existing ? 'PUT' : 'POST', url, { body })
      .pipe(
        this.destroyed,
        finalize(() => {
          this.busy.set(false);
          this.ref.disableClose = false;
        }),
      )
      .subscribe({
        next: () => this.ref.close(true),
        error: (error) => this.error.set(errorText(error)),
      });
  }
}
