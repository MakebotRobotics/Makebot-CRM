import { Component, inject, input, output } from '@angular/core';
import { MatMenuModule } from '@angular/material/menu';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { AuthService } from '../../core/auth/auth.service';
import { ConfirmDialog } from '../../shared/components';
@Component({
  selector: 'app-topbar',
  imports: [MatMenuModule, MatButtonModule],
  template: ` <header>
    <button class="mobile" mat-button aria-label="Open navigation" (click)="toggle.emit()">
      ☰</button
    ><b>{{ title() }}</b
    ><span class="spacer"></span>
    <button mat-icon-button aria-label="Notifications" [matMenuTriggerFor]="alerts">
      <svg
        width="20"
        height="20"
        viewBox="0 0 24 24"
        fill="none"
        stroke="currentColor"
        stroke-width="1.6"
      >
        <path d="M5 17h14l-2-3V9a5 5 0 0 0-10 0v5zM10 20h4" />
      </svg>
    </button>
    <mat-menu #alerts="matMenu"><button mat-menu-item disabled>No notifications</button></mat-menu>
    <button mat-button [matMenuTriggerFor]="account">{{ auth.user()?.fullName }} ▾</button
    ><mat-menu #account="matMenu"
      ><button mat-menu-item disabled>{{ auth.user()?.role }}</button
      ><button mat-menu-item (click)="confirmLogout()">Logout</button></mat-menu
    >
  </header>`,
})
export class Topbar {
  readonly title = input.required<string>();
  readonly toggle = output<void>();
  readonly auth = inject(AuthService);
  private dialog = inject(MatDialog);
  confirmLogout() {
    this.dialog
      .open(ConfirmDialog, {
        data: { title: 'Log out?', message: 'Your current session will end.', confirm: 'Logout' },
      })
      .afterClosed()
      .subscribe((ok) => {
        if (ok) this.auth.logout();
      });
  }
}
