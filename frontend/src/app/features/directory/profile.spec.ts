import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { MAT_DIALOG_DATA, MatDialog, MatDialogRef } from '@angular/material/dialog';
import { provideRouter, Router } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { of } from 'rxjs';
import { routes } from '../../app.routes';
import { AuthService } from '../../core/auth/auth.service';
import { DynamicForm } from '../../shared/records/dynamic-form';
import { AddRecord } from '../add/add';
import { ContactPersonDialog } from './profile-person';
import { RecordProfile } from './profile';

describe('Record profile', () => {
  const profileRoute = routes
    .find((route) => route.children)!
    .children!.find((route) => route.path === 'profile/:type/:id')!;
  const student = {
    id: 7,
    firstName: 'Riya',
    lastName: 'Shah',
    status: 'ACTIVE',
    version: 1,
    centres: [
      { centreId: 22, name: 'Dadar Centre', primary: false, joinedOn: '2025-01-15', leftOn: null },
    ],
  };
  let role: string;
  let http: HttpTestingController;

  beforeEach(() => {
    role = 'STAFF';
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([profileRoute, { path: 'add', component: AddRecord }]),
        { provide: AuthService, useValue: { user: () => ({ role }) } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());

  it('routes singular and plural URLs to the profile and persists the selected tab', async () => {
    const harness = await RouterTestingHarness.create();
    await harness.navigateByUrl('/profile/student/7?tab=communication', RecordProfile);
    http.expectOne('/api/v1/students/7').flush(student);
    harness.detectChanges();
    expect(harness.routeNativeElement!.textContent).toContain('Email history will appear here');
    const details = [...harness.routeNativeElement!.querySelectorAll('a')].find(
      (link) => link.textContent?.trim() === 'Details',
    )!;
    details.click();
    await harness.fixture.whenStable();
    harness.detectChanges();
    expect(TestBed.inject(Router).url).toContain('tab=details');
    expect(harness.routeNativeElement!.textContent).toContain('Parent information');
    http.expectNone('/api/v1/students/7');
  });

  for (const currentRole of ['VIEWER', 'STAFF', 'ADMIN']) {
    it('shows the right actions for ' + currentRole, async () => {
      role = currentRole;
      const harness = await RouterTestingHarness.create();
      await harness.navigateByUrl('/profile/students/7?tab=school-and-centres', RecordProfile);
      http.expectOne('/api/v1/students/7').flush(student);
      harness.detectChanges();
      const content = harness.routeNativeElement!.textContent!;
      expect(content.includes('Link centre')).toBe(role !== 'VIEWER');
      expect(content.includes('Archive')).toBe(role === 'ADMIN');
      expect(
        !!harness.routeNativeElement!.querySelector('a[href="/records/students/7/edit"]'),
      ).toBe(role !== 'VIEWER');
      expect(
        harness.routeNativeElement!.querySelector('a[href="/profile/centres/22"]')?.textContent,
      ).toContain('Dadar Centre');
    });
  }

  it('cancels stale profile reads, shows 404, and reloads a record with the archived banner', async () => {
    role = 'ADMIN';
    const harness = await RouterTestingHarness.create();
    await harness.navigateByUrl('/profile/students/7', RecordProfile);
    const old = http.expectOne('/api/v1/students/7');
    await harness.navigateByUrl('/profile/centres/22', RecordProfile);
    expect(old.cancelled).toBeTrue();
    http.expectOne('/api/v1/centres/22').flush({}, { status: 404, statusText: 'Not Found' });
    harness.detectChanges();
    expect(harness.routeNativeElement!.textContent).toContain('Record not found');
    const profile = await harness.navigateByUrl('/profile/franchisee/14', RecordProfile);
    const request = '/api/v1/franchisees/14';
    http.expectOne(request).flush({ id: 14, name: 'West Robotics', status: 'ACTIVE', version: 1 });
    spyOn(TestBed.inject(MatDialog), 'open').and.returnValue({
      afterClosed: () => of(true),
    } as any);
    profile.changeStatus();
    http
      .expectOne({ method: 'POST', url: request + '/archive' })
      .flush({ warningActiveCentres: 1 });
    http
      .expectOne(request)
      .flush({ id: 14, name: 'West Robotics', status: 'ARCHIVED', version: 2 });
    harness.detectChanges();
    expect(harness.routeNativeElement!.textContent).toContain('This record is archived');
    expect(harness.routeNativeElement!.textContent).toContain('1 linked centre remains active');
  });

  it('loads server-paged school students and links to Add with its school preselected', async () => {
    const harness = await RouterTestingHarness.create();
    await harness.navigateByUrl('/profile/schools/12?tab=students&page=1&size=10', RecordProfile);
    const school = { id: 12, name: 'Greenwood', status: 'ACTIVE', version: 1 };
    http.expectOne('/api/v1/schools/12').flush(school);
    harness.detectChanges();
    const page = http.expectOne((request) => request.url === '/api/v1/schools/12/students');
    expect(page.request.params.get('page')).toBe('1');
    expect(page.request.params.get('size')).toBe('10');
    page.flush({ content: [{ ...student, gradeClass: '8' }], totalElements: 11 });
    harness.detectChanges();
    expect(
      harness.routeNativeElement!.querySelector('a[href="/profile/students/7"]'),
    ).not.toBeNull();
    const add = harness.routeNativeElement!.querySelector<HTMLAnchorElement>('a[href^="/add?"]')!;
    expect(add.getAttribute('href')).toContain('schoolId=12');
    await harness.navigateByUrl(add.getAttribute('href')!, AddRecord);
    http.expectOne('/api/v1/schools/12').flush(school);
    harness.detectChanges();
    const dynamic = harness.routeDebugElement!.query(By.directive(DynamicForm))
      .componentInstance as DynamicForm;
    expect(dynamic.form().get('schoolId')?.value).toBe(12);
  });

  it('links, marks primary and unlinks student centres using the documented payload', async () => {
    const harness = await RouterTestingHarness.create();
    const component = await harness.navigateByUrl(
      '/profile/students/7?tab=school-and-centres',
      RecordProfile,
    );
    const path = '/api/v1/students/7';
    http.expectOne(path).flush(student);
    component.startLink('centres');
    component.linkForm!.id = 42;
    component.addLink();
    const add = http.expectOne({ method: 'PUT', url: path + '/centres/42' });
    expect(add.request.body).toEqual({ primary: false, joinedOn: null });
    add.flush({}, { status: 200, statusText: 'OK' });
    http.expectOne(path).flush(student);
    component.primary(component.centres()[0]);
    const primary = http.expectOne({ method: 'PUT', url: path + '/centres/22' });
    expect(primary.request.body).toEqual({ primary: true, joinedOn: '2025-01-15', leftOn: null });
    primary.flush(
      { code: 'BUSINESS_RULE', message: 'Primary centre rule' },
      { status: 422, statusText: 'Unprocessable Entity' },
    );
    expect(component.actionError()).toBe('Primary centre rule');
    spyOn(TestBed.inject(MatDialog), 'open').and.returnValue({
      afterClosed: () => of(true),
    } as any);
    component.unlink('centres', component.centres()[0]);
    http.expectOne({ method: 'DELETE', url: path + '/centres/22' }).flush(null);
    http.expectOne(path).flush({ ...student, centres: [] });
    expect(component.centres()).toEqual([]);
  });

  it('displays saved mentor role and start date and sends them when linking', async () => {
    const harness = await RouterTestingHarness.create();
    const component = await harness.navigateByUrl(
      '/profile/mentors/8?tab=schools-and-centres',
      RecordProfile,
    );
    const path = '/api/v1/mentors/8';
    const mentor = {
      id: 8,
      firstName: 'Anita',
      status: 'ACTIVE',
      version: 1,
      schools: [{ id: 12, name: 'Greenwood', role: 'Counsellor', since: '2024-01-15' }],
    };
    http.expectOne(path).flush(mentor);
    harness.detectChanges();
    expect(harness.routeNativeElement!.textContent).toContain('Role: Counsellor');
    expect(harness.routeNativeElement!.textContent).toContain('Since: 2024-01-15');
    component.startLink('schools');
    Object.assign(component.linkForm!, { id: 14, role: 'Advisor', since: '2025-01-15' });
    component.addLink();
    const link = http.expectOne({ method: 'PUT', url: path + '/schools/14' });
    expect(link.request.body).toEqual({ role: 'Advisor', since: '2025-01-15' });
    link.flush({});
    http.expectOne(path).flush(mentor);
  });
});

describe('School contact person dialog', () => {
  it('shows the backend primary rule error and keeps the form open for correction', () => {
    const close = jasmine.createSpy('close');
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: MAT_DIALOG_DATA, useValue: { base: '/api/v1/schools/12' } },
        { provide: MatDialogRef, useValue: { close } },
      ],
    });
    const fixture = TestBed.createComponent(ContactPersonDialog);
    const dialog = fixture.componentInstance;
    Object.assign(dialog.person, { name: 'Priya Shah', primary: true });
    dialog.save();
    const http = TestBed.inject(HttpTestingController);
    const request = http.expectOne({ method: 'POST', url: '/api/v1/schools/12/contact-persons' });
    expect(request.request.body.primary).toBeTrue();
    request.flush(
      { error: 'BUSINESS_RULE', message: 'The school already has a primary contact', details: [] },
      { status: 422, statusText: 'Unprocessable Entity' },
    );
    expect(dialog.error()).toBe('The school already has a primary contact');
    expect(dialog.person.name).toBe('Priya Shah');
    expect(close).not.toHaveBeenCalled();
    http.verify();
  });
});
