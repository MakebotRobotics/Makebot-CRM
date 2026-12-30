import { Component, inject, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { ActivatedRoute } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { finalize } from 'rxjs';
import { Kind, School } from '../../shared/records/forms';
import { DynamicForm } from '../../shared/records/dynamic-form';
import { PageHeader } from '../../shared/components';
@Component({
  imports: [PageHeader, DynamicForm],
  template: ` <app-page-header title="Add record" />
    <h2>Record type</h2>
    <div class="choices">
      @for (type of types; track type) {
        <button [disabled]="busy()" [attr.aria-pressed]="kind() === type" (click)="kind.set(type)">
          {{ type }}
        </button>
      }
    </div>
    <section class="card">
      <h2>{{ kind() }} details</h2>
      @for (current of types; track current) {
        @if (current === kind()) {
          @if (current === 'Student' && loadingSchool()) {
            <p role="status">Loading the selected school…</p>
          } @else {
            @if (current === 'Student' && schoolError()) {
              <p role="alert">Could not load the selected school. You can choose one below.</p>
            }
            <app-dynamic-form
              [kind]="current"
              [initialSchool]="initialSchool()"
              (savingChange)="busy.set($event)"
            />
          }
        }
      }
    </section>`,
  styles: [
    `
      :host {
        display: block;
        max-width: 980px;
        margin: 0 auto;
      }
      .choices {
        display: grid;
        grid-template-columns: repeat(auto-fit, minmax(115px, 1fr));
        gap: 5px;
        background: #e7ecf1;
        border-radius: 10px;
        padding: 4px;
        margin-bottom: 22px;
      }
      button {
        font: 600 14px "Segoe UI", sans-serif;
        color: #183454;
        padding: 11px;
        border-radius: 7px;
        border: 1px solid transparent;
        background: transparent;
        cursor: pointer;
      }
      button[aria-pressed='true'] {
        background: white;
        color: #086c61;
        border-color: #c9dedb;
        box-shadow: 0 1px 3px #16333f12;
      }
      button:disabled {
        color: #62738a;
        background: #edf1f6;
        cursor: default;
      }
      button:enabled:hover { color: #07695d; background: #f5fffc; }
      @media (max-width: 650px) {
        .choices {
          grid-template-columns: 1fr 1fr;
        }
      }
    `,
  ],
})
export class AddRecord {
  private readonly query = inject(ActivatedRoute).snapshot.queryParamMap;
  readonly types = ['School', 'Student', 'Mentor', 'Centre', 'Franchisee'] as const;
  readonly kind = signal<Kind>(this.query.get('type') === 'student' ? 'Student' : 'School');
  readonly busy = signal(false);
  readonly initialSchool = signal<School | null>(null);
  readonly loadingSchool = signal(false);
  readonly schoolError = signal(false);

  constructor() {
    const schoolId = this.query.get('schoolId');
    if (this.kind() !== 'Student' || !schoolId || !/^[1-9]\d{0,17}$/.test(schoolId)) return;
    this.loadingSchool.set(true);
    inject(HttpClient)
      .get<School & { status: string }>('/api/v1/schools/' + schoolId)
      .pipe(
        takeUntilDestroyed(),
        finalize(() => this.loadingSchool.set(false)),
      )
      .subscribe({
        next: (school) => {
          if (school.status === 'ACTIVE') this.initialSchool.set(school);
          else this.schoolError.set(true);
        },
        error: () => this.schoolError.set(true),
      });
  }
}
