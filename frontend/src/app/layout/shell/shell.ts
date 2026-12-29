import { Component, inject } from '@angular/core';
import { Router, RouterOutlet, NavigationEnd } from '@angular/router';
import { BreakpointObserver } from '@angular/cdk/layout';
import { MatSidenavModule } from '@angular/material/sidenav';
import { toSignal } from '@angular/core/rxjs-interop';
import { filter, map, startWith } from 'rxjs';
import { navigation } from '../navigation';
import { Topbar } from '../topbar/topbar';
import { Sidebar } from '../sidebar/sidebar';
@Component({
  imports: [RouterOutlet, MatSidenavModule, Topbar, Sidebar],
  template: ` <mat-sidenav-container
    ><mat-sidenav #drawer [mode]="small() ? 'over' : 'side'" [opened]="!small()"
      ><app-sidebar (selected)="small() && drawer.close()"
    /></mat-sidenav>
    <mat-sidenav-content
      ><app-topbar [title]="title()" (toggle)="drawer.toggle()" />
      <main><router-outlet /></main></mat-sidenav-content
  ></mat-sidenav-container>`,
})
export class Shell {
  readonly small = toSignal(
    inject(BreakpointObserver)
      .observe('(max-width: 760px)')
      .pipe(map((v) => v.matches)),
    { initialValue: false },
  );
  private router = inject(Router);
  readonly title = toSignal(
    this.router.events.pipe(
      filter((e) => e instanceof NavigationEnd),
      startWith(null),
      map(
        () =>
          navigation.find((n) => this.router.url.split(/[/?#]/)[1] === n.path)?.title ??
          (this.router.url.startsWith('/records/') ? 'Edit record' : undefined) ??
          (this.router.url.startsWith('/profile/') ? 'Record' : undefined) ??
          'Dashboard',
      ),
    ),
    { initialValue: 'Dashboard' },
  );
}
