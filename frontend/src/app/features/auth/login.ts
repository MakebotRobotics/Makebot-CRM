import { Component, inject, signal } from '@angular/core';
import { ReactiveFormsModule, NonNullableFormBuilder, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatButtonModule } from '@angular/material/button';
import { MatSnackBar } from '@angular/material/snack-bar';
import { finalize } from 'rxjs';
import { AuthService } from '../../core/auth/auth.service';
import { friendlyError } from '../../core/models/api';

@Component({
  imports: [ReactiveFormsModule, MatFormFieldModule, MatInputModule, MatButtonModule],
  template: ` <main class="login">
    <form class="card" [formGroup]="form" (ngSubmit)="submit()">
      <div class="wordmark">Makebot CRM</div>
      <h1>Sign in</h1>
      <mat-form-field
        ><mat-label>Email</mat-label
        ><input
          matInput
          type="email"
          autocomplete="username"
          formControlName="email"
        /><mat-error>{{
          form.controls.email.errors?.['server'] || 'Enter a valid email address.'
        }}</mat-error></mat-form-field
      >
      <mat-form-field
        ><mat-label>Password</mat-label
        ><input
          matInput
          [type]="show() ? 'text' : 'password'"
          autocomplete="current-password"
          formControlName="password"
        /><button mat-button matSuffix type="button" (click)="show.set(!show())">
          {{ show() ? 'Hide' : 'Show' }}</button
        ><mat-error>{{
          form.controls.password.errors?.['server'] || 'Enter your password.'
        }}</mat-error></mat-form-field
      >
      <button mat-flat-button type="submit" [disabled]="busy()">
        {{ busy() ? 'Signing in…' : 'Sign in' }}
      </button>
    </form>
  </main>`,
})
export class Login {
  private fb = inject(NonNullableFormBuilder);
  private auth = inject(AuthService);
  private router = inject(Router);
  private snack = inject(MatSnackBar);
  readonly show = signal(false);
  readonly busy = signal(false);
  readonly form = this.fb.group({
    email: ['', [Validators.required, Validators.email]],
    password: ['', Validators.required],
  });
  submit() {
    if (this.busy()) return;
    this.form.markAllAsTouched();
    if (this.form.invalid) return;
    this.busy.set(true);
    const { email, password } = this.form.getRawValue();
    this.auth
      .login(email, password)
      .pipe(finalize(() => this.busy.set(false)))
      .subscribe({
        next: () => void this.router.navigateByUrl('/dashboard'),
        error: (e) => this.snack.open(friendlyError(e, this.form), 'Dismiss', { duration: 6000 }),
      });
  }
}
