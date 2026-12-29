import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatTabsModule } from '@angular/material/tabs';
import { MatDialog } from '@angular/material/dialog';
import { toObservable, toSignal, takeUntilDestroyed } from '@angular/core/rxjs-interop';
import {
  EMPTY,
  Observable,
  Subject,
  catchError,
  distinctUntilChanged,
  filter,
  finalize,
  map,
  of,
  startWith,
  switchMap,
} from 'rxjs';
import { AuthService } from '../../core/auth/auth.service';
import { ConfirmDialog, EmptyState } from '../../shared/components';
import { DataTable } from '../../shared/directory/data-table';
import {
  Kind,
  Page,
  Row,
  archiveWarning,
  errorText,
  nameOf,
  readState,
} from '../../shared/directory/state';
import { EntityTypeahead } from '../../shared/records/school-typeahead';
import {
  InfoCard,
  ProfileShell,
  RelatedList,
  RelatedRecord,
} from '../../shared/profile/components';
import {
  ProfileRecord,
  ContactPerson,
  details,
  info,
  labels,
  parentFields,
  profileType,
  relatedTypes,
} from './profile-model';
import { ContactPersonDialog } from './profile-person';
import { ProfileCrm } from './profile-crm';

const tabsByType = {
  students: [
    { key: 'school-and-centres', label: 'School and Centres' },
    { key: 'activities', label: 'Activities' },
  ],
  schools: [
    { key: 'students', label: 'Students' },
    { key: 'mentors', label: 'Mentors' },
    { key: 'contact-persons', label: 'Contact persons' },
  ],
  mentors: [{ key: 'schools-and-centres', label: 'Schools and Centres' }],
  centres: [
    { key: 'students', label: 'Students' },
    { key: 'mentors', label: 'Mentors' },
  ],
  franchisees: [{ key: 'operated-centres', label: 'Operated Centres' }],
};
type Panel = { page?: Page; school?: ProfileRecord; people?: ContactPerson[] };

@Component({
  imports: [
    RouterLink,
    FormsModule,
    MatButtonModule,
    MatTabsModule,
    ProfileShell,
    InfoCard,
    RelatedList,
    EmptyState,
    DataTable,
    EntityTypeahead,
    ProfileCrm,
  ],
  templateUrl: './profile.html',
  styleUrl: './profile.scss',
})
export class RecordProfile {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly http = inject(HttpClient);
  private readonly auth = inject(AuthService);
  private readonly dialog = inject(MatDialog);
  private readonly destroy = inject(DestroyRef);
  private readonly reload = new Subject<void>();
  private readonly panelReload = new Subject<void>();
  private readonly routeParams = toSignal(this.route.paramMap, { requireSync: true });
  private readonly query = toSignal(this.route.queryParamMap, { requireSync: true });
  readonly type = computed(() => profileType(this.routeParams().get('type')) ?? 'students');
  readonly id = computed(() => this.routeParams().get('id')!);
  readonly label = computed(() => labels[this.type()]);
  readonly base = computed(() => '/api/v1/' + this.type() + '/' + this.id());
  readonly admin = computed(() => this.auth.user()?.role === 'ADMIN');
  readonly editor = computed(() => this.admin() || this.auth.user()?.role === 'STAFF');
  readonly writable = computed(() => this.editor() && this.record()?.status === 'ACTIVE');
  readonly record = signal<ProfileRecord | null>(null);
  readonly state = signal<'loading' | 'ready' | 'missing' | 'error'>('loading');
  readonly error = signal('');
  readonly actionError = signal('');
  readonly notice = signal('');
  readonly busy = signal(false);
  readonly panel = signal<Panel | null>(null);
  readonly panelError = signal('');
  readonly tabs = computed(() => [
    { key: 'details', label: 'Details' },
    ...tabsByType[this.type()],
    { key: 'communication', label: 'Communication' },
    { key: 'crm', label: 'Pipeline & tags' },
    { key: 'timeline', label: 'Activity timeline' },
    { key: 'tasks', label: 'Tasks' },
    ...(this.admin() ? [{ key: 'audit', label: 'Audit history' }] : []),
  ]);
  readonly tab = computed(
    () => this.tabs().find((tab) => tab.key === this.query().get('tab'))?.key ?? 'details',
  );
  readonly relatedType = computed(() => relatedTypes[this.tab()]);
  readonly relatedTitle = computed(() =>
    this.relatedType() === 'centres'
      ? 'Operated centres'
      : this.relatedType() === 'students'
        ? 'Students'
        : 'Mentors',
  );
  readonly pagination = computed(() => {
    const page = this.query().get('page');
    const size = Number(this.query().get('size'));
    return {
      page: page && /^\d{1,7}$/.test(page) ? Number(page) : 0,
      size: [10, 25, 50].includes(size) ? size : 25,
    };
  });
  readonly tableState = computed(() => ({
    ...readState(this.relatedType() ?? 'students', {}, false),
    ...this.pagination(),
  }));
  readonly fields = computed(() => (this.record() ? details(this.type(), this.record()!) : []));
  readonly parent = computed(() => (this.record() ? info(this.record()!, parentFields) : []));
  readonly schoolFields = computed(() =>
    this.panel()?.school ? info(this.panel()!.school!, { city: 'City', board: 'Board' }) : [],
  );
  readonly centres = computed(() =>
    (this.record()?.centres ?? []).map((link) =>
      'centreId' in link ? { ...link, id: link.centreId } : link,
    ),
  );
  readonly name = nameOf;
  linkForm: {
    group: 'schools' | 'centres';
    id: number | null;
    role: string;
    since: string;
  } | null = null;
  private readonly currentPanel = computed(() => ({
    row: this.record(),
    base: this.base(),
    tab: this.tab(),
    pagination: this.pagination(),
  }));

  constructor() {
    this.route.paramMap
      .pipe(
        map((params) => '/api/v1/' + profileType(params.get('type')) + '/' + params.get('id')),
        distinctUntilChanged(),
        switchMap((path) => {
          this.actionError.set('');
          this.notice.set('');
          this.busy.set(false);
          this.linkForm = null;
          return this.reload.pipe(
            startWith(undefined),
            switchMap(() => {
              this.record.set(null);
              this.state.set('loading');
              return this.http.get<ProfileRecord>(path).pipe(
                catchError((error) => {
                  this.state.set(error.status === 404 ? 'missing' : 'error');
                  this.error.set(errorText(error));
                  return EMPTY;
                }),
              );
            }),
          );
        }),
        takeUntilDestroyed(),
      )
      .subscribe((row) => {
        this.record.set(row);
        this.state.set('ready');
      });

    toObservable(this.currentPanel)
      .pipe(
        switchMap((context) =>
          this.panelReload.pipe(
            startWith(undefined),
            switchMap(() => {
              this.panel.set(null);
              this.panelError.set('');
              return this.loadPanel(context).pipe(
                catchError((error) => {
                  this.panelError.set(errorText(error));
                  return EMPTY;
                }),
              );
            }),
          ),
        ),
        takeUntilDestroyed(),
      )
      .subscribe((panel) => this.panel.set(panel));
  }

  private loadPanel({
    row,
    base,
    tab,
    pagination,
  }: ReturnType<typeof this.currentPanel>): Observable<Panel> {
    if (!row) return EMPTY;
    const related = relatedTypes[tab];
    if (related)
      return this.http
        .get<Page>(base + '/' + related, { params: pagination })
        .pipe(map((page) => ({ page })));
    if (tab === 'contact-persons') {
      return this.http
        .get<ContactPerson[]>(base + '/contact-persons')
        .pipe(map((people) => ({ people })));
    }
    if (tab === 'school-and-centres' && row.school) {
      return this.http
        .get<ProfileRecord>('/api/v1/schools/' + row.school.id)
        .pipe(map((school) => ({ school })));
    }
    return of({});
  }

  setPage(page: number, size: number) {
    void this.router.navigate([], {
      relativeTo: this.route,
      queryParamsHandling: 'merge',
      queryParams: { page, size },
    });
  }

  viewRelated(type: Kind, row: Row) {
    void this.router.navigate(['/profile', type, row.id]);
  }

  retry() {
    this.reload.next();
  }
  retryPanel() {
    this.panelReload.next();
  }

  changeStatus() {
    const row = this.record();
    if (!row || !this.admin() || this.busy()) return;
    const action = row.status === 'ARCHIVED' ? 'Restore' : 'Archive';
    this.confirm(action + ' record?', action + ' ' + nameOf(row) + '?', action, () =>
      this.save('POST', this.base() + '/' + action.toLowerCase(), {}, (result) => {
        this.notice.set(
          action === 'Archive' ? 'Record archived.' + archiveWarning(result) : 'Record restored.',
        );
        this.retry();
      }),
    );
  }

  editPerson(person?: ContactPerson) {
    if (!this.writable() || this.busy()) return;
    const base = this.base();
    this.dialog
      .open(ContactPersonDialog, { data: { base, person } })
      .afterClosed()
      .pipe(filter(Boolean), takeUntilDestroyed(this.destroy))
      .subscribe(() => {
        if (this.base() === base) this.retryPanel();
      });
  }

  removePerson(person: ContactPerson) {
    if (!this.writable()) return;
    this.confirm(
      'Remove contact person?',
      'Remove ' + person.name + ' from this school?',
      'Remove',
      () =>
        this.save('DELETE', this.base() + '/contact-persons/' + person.id, undefined, () =>
          this.retryPanel(),
        ),
    );
  }

  startLink(group: 'schools' | 'centres') {
    this.actionError.set('');
    this.linkForm = { group, id: null, role: '', since: '' };
  }

  addLink() {
    const form = this.linkForm;
    if (!this.writable() || !form?.id) return;
    if (
      (form.group === 'schools' ? this.record()?.schools : this.centres())?.some(
        (link) => link.id === form.id,
      )
    ) {
      this.actionError.set('This record is already linked.');
      return;
    }
    const body =
      this.type() === 'students'
        ? { primary: false, joinedOn: form.since || null }
        : { role: form.role.trim() || null, since: form.since || null };
    this.save('PUT', this.base() + '/' + form.group + '/' + form.id, body, () => {
      this.linkForm = null;
      this.retry();
    });
  }

  primary(link: RelatedRecord) {
    if (!this.writable() || this.type() !== 'students') return;
    this.save(
      'PUT',
      this.base() + '/centres/' + link.id,
      { primary: true, joinedOn: link.joinedOn ?? null, leftOn: link.leftOn ?? null },
      () => this.retry(),
    );
  }

  unlink(group: 'schools' | 'centres', link: RelatedRecord) {
    if (!this.writable()) return;
    this.confirm('Unlink record?', 'Unlink ' + link.name + '?', 'Unlink', () =>
      this.save('DELETE', this.base() + '/' + group + '/' + link.id, undefined, () => this.retry()),
    );
  }

  private confirm(title: string, message: string, confirm: string, action: () => void) {
    const base = this.base();
    this.dialog
      .open(ConfirmDialog, { data: { title, message, confirm } })
      .afterClosed()
      .pipe(filter(Boolean), takeUntilDestroyed(this.destroy))
      .subscribe(() => {
        if (this.base() === base) action();
      });
  }

  private save(
    method: string,
    url: string,
    body: object | undefined,
    done: (result: { warningActiveCentres?: number }) => void,
  ) {
    if (this.busy()) return;
    const base = this.base();
    this.busy.set(true);
    this.actionError.set('');
    this.notice.set('');
    this.http
      .request<{ warningActiveCentres?: number }>(method, url, { body })
      .pipe(
        takeUntilDestroyed(this.destroy),
        finalize(() => {
          if (this.base() === base) this.busy.set(false);
        }),
      )
      .subscribe({
        next: (result) => {
          if (this.base() === base) done(result);
        },
        error: (error) => {
          if (this.base() === base) this.actionError.set(errorText(error));
        },
      });
  }
}
