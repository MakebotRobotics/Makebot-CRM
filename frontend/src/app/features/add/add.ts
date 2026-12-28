import { Component, signal } from '@angular/core';
import { Kind } from '../../shared/records/forms';
import { DynamicForm } from '../../shared/records/dynamic-form';
import { PageHeader } from '../../shared/components';
@Component({
  imports: [PageHeader, DynamicForm],
  template: ` <app-page-header title="Choose a record type" />
    <div class="choices">
      @for (type of types; track type) {
        <button
          [disabled]="busy() || type === 'Mentor' || type === 'Centre'"
          [attr.aria-pressed]="kind() === type"
          (click)="choose(type)"
        >
          {{ type }}
          <small>{{
            type === 'Mentor' || type === 'Centre'
              ? 'Coming next'
              : kind() === type
                ? 'Selected'
                : 'Select'
          }}</small>
        </button>
      }
    </div>
    <section class="card">
      <h2>{{ kind() }} details</h2>
      @for (current of [kind()]; track current) {
        <app-dynamic-form [kind]="current" (savingChange)="busy.set($event)" />
      }
    </section>`,
  styles: [
    `
      :host {
        display: block;
        max-width: 980px;
      }
      .choices {
        display: grid;
        grid-template-columns: repeat(4, 1fr);
        gap: 12px;
        margin-bottom: 22px;
      }
      button {
        font: 600 18px Arial;
        color: #183454;
        padding: 20px;
        text-align: left;
        border-radius: 12px;
        border: 1px solid #ccd7e6;
        background: white;
        cursor: pointer;
      }
      button[aria-pressed='true'] {
        background: #e7f1ff;
        color: #1254aa;
        box-shadow: inset 0 0 0 2px #236ad3;
      }
      button:disabled {
        color: #62738a;
        background: #edf1f6;
        cursor: default;
      }
      small {
        display: block;
        font: 14px Arial;
        margin-top: 8px;
      }
      @media (max-width: 650px) {
        .choices {
          grid-template-columns: 1fr 1fr;
        }
      }
    `,
  ],
})
export class AddRecord {
  readonly types = ['School', 'Student', 'Mentor', 'Centre'] as const;
  readonly kind = signal<Kind>('School');
  readonly busy = signal(false);
  choose(type: string) {
    if (type === 'School' || type === 'Student') this.kind.set(type);
  }
}
