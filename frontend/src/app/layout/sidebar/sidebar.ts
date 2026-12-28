import { Component, inject, output } from '@angular/core';
import { RouterLink, RouterLinkActive } from '@angular/router';
import { navigation, visible } from '../navigation';
import { AuthService } from '../../core/auth/auth.service';
@Component({
  selector: 'app-sidebar',
  imports: [RouterLink, RouterLinkActive],
  template: ` <div class="brand">Makebot <small>CRM</small></div>
    <nav aria-label="Main navigation">
      @if (auth.user(); as user) {
        @for (item of items; track item.path) {
          @if (visible(item, user.role)) {
            <a
              [routerLink]="['/', item.path]"
              routerLinkActive="current"
              ariaCurrentWhenActive="page"
              (click)="selected.emit()"
              >{{ item.title }}</a
            >
          }
        }
      }
    </nav>`,
})
export class Sidebar {
  readonly auth = inject(AuthService);
  readonly items = navigation;
  readonly visible = visible;
  readonly selected = output<void>();
}
