import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting, HttpTestingController } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { MatDialog } from '@angular/material/dialog';
import { of } from 'rxjs';
import { AuthService } from '../../core/auth/auth.service';
import { DynamicForm } from '../../shared/records/dynamic-form';
import { mentorForm, centreForm } from '../../shared/records/forms';
import { Directory } from '../directory/directory';
import { EditRecord } from './edit';
import { AddRecord } from './add';

describe('Record editor', () => {
  let http: HttpTestingController;
  let role: string;
  const url = '/api/v1/schools/12';
  const school = { id: 12, name: 'Greenwood High', version: 2, status: 'ACTIVE' };
  beforeEach(() => {
    role = 'ADMIN';
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: AuthService, useValue: { user: () => ({ role }) } },
        provideRouter([
          { path: 'directory/:type', component: Directory },
          {
            path: 'records/:type/:id/edit',
            component: EditRecord,
            canDeactivate: [(c: EditRecord) => c.canLeave()],
          },
          { path: 'add', component: AddRecord },
        ]),
      ],
    });
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());

  it('cancels old duplicate checks and shows only the new student match', async () => {
    const fixture = TestBed.createComponent(DynamicForm);
    fixture.componentRef.setInput('kind', 'Student');
    fixture.detectChanges();
    const c = fixture.componentInstance;
    const path = '/api/v1/students/check-duplicates';
    c.form().patchValue({ firstName: 'Riya', email: 'riya@example.com' });
    http.expectNone(path);
    await new Promise((resolve) => setTimeout(resolve, 350));
    const stale = http.expectOne(path);
    c.form().patchValue({ email: 'riya.shah@example.com' });
    expect(stale.cancelled).toBeTrue();
    await new Promise((resolve) => setTimeout(resolve, 350));
    http.expectOne(path).flush({ hardMatches: [{ id: 7 }], softMatches: [] });
    expect(c.warning()?.id).toBe(7);
    expect(c.form().valid).toBeTrue();
  });

  it('reports partial saves and retries only the failed mentor link', async () => {
    const h = await RouterTestingHarness.create();
    const edit = await h.navigateByUrl('/records/mentors/4/edit', EditRecord);
    const path = '/api/v1/mentors/4';
    http
      .expectOne(path)
      .flush({ id: 4, firstName: 'Priya', email: 'priya@example.com', version: 1 });
    h.detectChanges();
    const c = edit.child()!;
    c.links.add('schools', school);
    c.links.add('centres', { id: 9, name: 'Dadar' });
    c.changed();
    c.save();
    http.expectOne(path).flush({ version: 2 });
    http.expectOne(path + '/schools/12').flush(null);
    http
      .expectOne(path + '/centres/9')
      .flush(
        { message: 'Archived centres cannot be linked' },
        { status: 422, statusText: 'Unprocessable Entity' },
      );
    expect(c.warning()?.message).toContain('Archived centres cannot be linked');
    expect(c.form().dirty).toBeTrue();
    c.links.remove('centres', 9);
    c.links.add('centres', { id: 10, name: 'Bandra' });
    c.save();
    const retry = http.expectOne(path);
    expect(retry.request.body.version).toBe(2);
    retry.flush({ version: 3 });
    http.expectOne(path + '/centres/10').flush(null);
    expect(c.form().pristine).toBeTrue();
  });

  it('locks archived records and reloads after admin confirmation', async () => {
    const h = await RouterTestingHarness.create();
    const edit = await h.navigateByUrl('/records/schools/12/edit', EditRecord);
    http.expectOne(url).flush({ ...school, status: 'ARCHIVED' });
    h.detectChanges();
    expect(edit.child()!.form().disabled).toBeTrue();
    expect(h.routeNativeElement!.textContent).toContain('This record is archived');
    spyOn(TestBed.inject(MatDialog), 'open').and.returnValue({
      afterClosed: () => of(true),
    } as any);
    edit.changeStatus(edit.record()!);
    http.expectOne({ method: 'POST', url: url + '/restore' }).flush(null);
    http.expectOne(url).flush(school);
    h.detectChanges();
    expect(edit.child()!.form().enabled).toBeTrue();
  });

  it('checks required mentor email, negative experience and centre PIN', () => {
    const m = mentorForm();
    m.controls.firstName.setValue('Priya');
    expect(m.invalid).toBeTrue();
    m.patchValue({ email: 'bad', experienceYears: -1 });
    expect(m.controls.email.invalid).toBeTrue();
    expect(m.controls.experienceYears.invalid).toBeTrue();
    m.patchValue({ email: 'priya@example.com', experienceYears: 0 });
    expect(m.valid).toBeTrue();
    const c = centreForm();
    c.controls.pinCode.setValue('12345');
    expect(c.controls.pinCode.invalid).toBeTrue();
  });

  it('opens both new cards and posts the correct create bodies', () => {
    const fixture = TestBed.createComponent(AddRecord);
    fixture.detectChanges();
    const choose = (index: number): DynamicForm => {
      const button = fixture.nativeElement.querySelectorAll('.choices button')[index];
      expect(button.disabled).toBeFalse();
      button.click();
      fixture.detectChanges();
      return fixture.debugElement.query(By.directive(DynamicForm)).componentInstance;
    };
    const mentor = choose(2);
    mentor.form().patchValue({ firstName: 'Priya', email: 'priya@example.com' });
    mentor.links.add('schools', school);
    mentor.links.add('centres', { id: 8, name: 'Dadar' });
    mentor.save();
    const post = http.expectOne({ method: 'POST', url: '/api/v1/mentors' });
    expect(post.request.body.schoolIds).toEqual([12]);
    expect(post.request.body.centreIds).toEqual([8]);
    post.flush({ id: 16, firstName: 'Priya' });
    const centre = choose(3);
    centre.form().patchValue({ name: 'Dadar', managerName: 'Anita' });
    centre.save();
    const request = http.expectOne({ method: 'POST', url: '/api/v1/centres' });
    expect(request.request.body.managerName).toBe('Anita');
    request.flush({ id: 8, name: 'Dadar' });
  });

  it('reloads after a conflict and reuses the returned version for the next save', async () => {
    const h = await RouterTestingHarness.create();
    const edit = await h.navigateByUrl('/records/schools/12/edit', EditRecord);
    http.expectOne(url).flush(school);
    h.detectChanges();
    const old = edit.child()!;
    old.form().patchValue({ name: 'Stale' });
    old.save();
    http
      .expectOne(url)
      .flush({ code: 'CONCURRENT_MODIFICATION' }, { status: 409, statusText: 'Conflict' });
    h.detectChanges();
    expect(h.routeNativeElement!.textContent).toContain(
      'Someone else changed this record. Reload to see the latest.',
    );
    h.routeNativeElement!.querySelector<HTMLButtonElement>('[role=alert] button')!.click();
    http.expectOne(url).flush({ ...school, name: 'Greenwood Academy', version: 3 });
    h.detectChanges();
    const current = edit.child()!;
    expect(current.form().value.name).toBe('Greenwood Academy');
    for (const version of [3, 4]) {
      current.form().patchValue({ notes: 'Revision ' + version });
      current.save();
      const req = http.expectOne({ method: 'PUT', url });
      expect(req.request.body.version).toBe(version);
      expect(req.request.body.customFields).toBeUndefined();
      req.flush({ ...school, version: version + 1 });
    }
    expect(edit.canLeave()).toBeTrue();
  });

  it('keeps dirty edits if discard is cancelled', async () => {
    const h = await RouterTestingHarness.create();
    const edit = await h.navigateByUrl('/records/schools/12/edit', EditRecord);
    http.expectOne(url).flush(school);
    h.detectChanges();
    edit.child()!.form().markAsDirty();
    const open = spyOn(TestBed.inject(MatDialog), 'open').and.returnValue({
      afterClosed: () => of(false),
    } as any);
    await h.navigateByUrl('/add');
    expect(open).toHaveBeenCalled();
    expect(edit.child()?.form().dirty).toBeTrue();
  });

  it('keeps only one primary and sends student link changes separately', async () => {
    const h = await RouterTestingHarness.create();
    const edit = await h.navigateByUrl('/records/students/7/edit', EditRecord);
    const path = '/api/v1/students/7';
    http.expectOne(path).flush({
      id: 7,
      firstName: 'Riya',
      version: 1,
      school,
      centres: [{ centreId: 5, name: 'Bandra', primary: true, joinedOn: null, leftOn: null }],
    });
    h.detectChanges();
    const c = edit.child()!;
    h.routeDebugElement!.query(By.css('app-entity-typeahead')).componentInstance.select({
      id: 9,
      name: 'Dadar',
      city: 'Mumbai',
    });
    h.detectChanges();
    h.routeNativeElement!.querySelectorAll<HTMLInputElement>(
      '.link input[type=checkbox]',
    )[1].click();
    expect(c.links.centres.map((x) => x.primary)).toEqual([false, true]);
    c.links.joined(9, '2025-01-15');
    c.links.remove('centres', 5);
    c.save();
    const put = http.expectOne(path);
    expect(put.request.body.schoolId).toBe(12);
    expect(put.request.body.centres).toBeUndefined();
    put.flush({ version: 2 });
    const link = http.expectOne({ method: 'PUT', url: path + '/centres/9' });
    expect(link.request.body).toEqual({ primary: true, joinedOn: '2025-01-15', leftOn: null });
    link.flush({});
    http.expectOne({ method: 'DELETE', url: path + '/centres/5' }).flush(null);
    expect(c.form().pristine).toBeTrue();
  });

  for (const r of ['ADMIN', 'STAFF', 'VIEWER'])
    it('shows the correct Directory actions for ' + r, async () => {
      role = r;
      const h = await RouterTestingHarness.create();
      await h.navigateByUrl('/directory/schools', Directory);
      http
        .expectOne((req) => req.url === '/api/v1/schools')
        .flush({ content: [school], totalElements: 1, totalPages: 1, page: 0, size: 25 });
      h.detectChanges();
      const button = h.routeNativeElement!.querySelector<HTMLButtonElement>(
        'button[aria-label^="Actions for"]',
      );
      if (r === 'VIEWER') {
        expect(button).toBeNull();
        return;
      }
      button!.click();
      h.detectChanges();
      expect(document.querySelector('a[href="/records/schools/12/edit"]')).not.toBeNull();
      expect(document.querySelector('[role=menu]')?.textContent?.includes('Archive')).toBe(
        r === 'ADMIN',
      );
    });
});
