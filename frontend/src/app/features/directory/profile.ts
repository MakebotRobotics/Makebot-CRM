import { Component, inject } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { HttpClient } from '@angular/common/http';
import { toSignal } from '@angular/core/rxjs-interop';
import { map, catchError, of } from 'rxjs';
import { Row, nameOf, errorText } from '../../shared/directory/state';
@Component({
  imports: [RouterLink],
  template: `<section class="card">
    <h1>{{ title() }}</h1>
    <p>Record #{{ id }}</p>
    <p>Profile coming in Phase 8</p>
    <a [routerLink]="['/directory', type]">Return to directory</a>
  </section>`,
})
export class ProfilePlaceholder {
  private route = inject(ActivatedRoute).snapshot;
  readonly type = this.route.params['type'];
  readonly id = this.route.params['id'];
  readonly title = toSignal(
    inject(HttpClient)
      .get<Row>('/api/v1/' + this.type + '/' + this.id)
      .pipe(
        map(nameOf),
        catchError((e) => of(errorText(e))),
      ),
    { initialValue: 'Loading…' },
  );
}
