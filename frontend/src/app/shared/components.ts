import { Component, inject, input } from '@angular/core';
import { MatDialogModule, MAT_DIALOG_DATA } from '@angular/material/dialog';
import { MatButtonModule } from '@angular/material/button';
@Component({ selector: 'app-page-header', template: '<h1>{{title()}}</h1><ng-content />' })
export class PageHeader {
  readonly title = input.required<string>();
}
@Component({
  selector: 'app-stat-card',
  template:
    '<article class="card stat"><span>{{label()}}</span><strong>{{value()}}</strong></article>',
})
export class StatCard {
  readonly label = input.required<string>();
  readonly value = input.required<number>();
}
@Component({ selector: 'app-empty-state', template: '<p class="muted">{{message()}}</p>' })
export class EmptyState {
  readonly message = input.required<string>();
}
@Component({
  imports: [MatDialogModule, MatButtonModule],
  template: `<h2 mat-dialog-title>{{ data.title }}</h2>
    <mat-dialog-content>{{ data.message }}</mat-dialog-content
    ><mat-dialog-actions
      ><button mat-button [mat-dialog-close]="false">Cancel</button
      ><button mat-flat-button [mat-dialog-close]="true">
        {{ data.confirm }}
      </button></mat-dialog-actions
    >`,
})
export class ConfirmDialog {
  readonly data = inject<{ title: string; message: string; confirm: string }>(MAT_DIALOG_DATA);
}
@Component({
  imports: [EmptyState],
  template: '<section class="card"><app-empty-state message="Coming soon" /></section>',
})
export class ComingSoon {}
