import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter, Router } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { Directory } from './directory';
import { AuthService } from '../../core/auth/auth.service';
import { FilterBar } from '../../shared/directory/filter-bar';
import { Selection, params, readState, errorText } from '../../shared/directory/state';

describe('Directory', () => {
  it('tracks matching IDs and exclusions across pages until cleared', () => {
    const s = new Selection();
    s.all([2, 4, 6]);
    s.toggle(4, false);
    expect(s.count).toBe(2);
    expect([...s.exclusions()]).toEqual([4]);
    expect(s.has(4)).toBeFalse();
    s.toggle(4, true);
    expect(s.count).toBe(3);
    s.clear();
    expect(s.count).toBe(0);
    expect(s.matching()).toBeFalse();
    expect(s.exclusions().size).toBe(0);
  });
  it('round trips the URL, allowing only filters for this tab and role', () => {
    const p = {
      schoolId: '15',
      grade: '8',
      q: 'Asha',
      status: 'ARCHIVED',
      page: '2',
      size: '50',
      sort: 'city,desc',
    };
    const s = readState('students', p, true);
    expect(readState('students', params(s), true)).toEqual(s);
    expect(s.filters['grade']).toBe('8');
    expect(s.page).toBe(2);
    expect(s.size).toBe(50);
    expect(readState('schools', p, false).filters).toEqual({ q: 'Asha' });
  });
  it('omits missing and invalid sort fields', () => {
    for (const sort of [undefined, '', '["name,asc"]', 'phone,asc'])
      expect(Object.keys(params(readState('schools', { sort }, false)))).not.toContain('sort');
  });
  it('reads current and legacy messages without displaying JSON', () => {
    expect(
      errorText({ error: { code: 'BAD_REQUEST', message: 'Invalid grade', fieldErrors: [] } }),
    ).toBe('Invalid grade');
    expect(errorText({ error: { error: 'Invalid input', details: ['grade'] } })).toBe(
      'Invalid input',
    );
    expect(errorText({ error: { message: '{"internal":true}' } })).not.toContain('internal');
  });
  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([{ path: 'directory/:type', component: Directory }]),
        { provide: AuthService, useValue: { user: () => ({ role: 'STAFF' }) } },
      ],
    });
  });
  it('debounces quick search and immediately cancels a stale request', async () => {
    const f = TestBed.createComponent(FilterBar);
    f.componentRef.setInput('state', readState('students', {}, false));
    f.detectChanges();
    const c = f.componentInstance;
    const http = TestBed.inject(HttpTestingController);
    c.quick.setValue('a');
    c.quick.setValue('as');
    http.expectNone('/api/v1/search?q=as');
    await new Promise((r) => setTimeout(r, 330));
    const old = http.expectOne('/api/v1/search?q=as');
    c.quick.setValue('ash');
    expect(old.cancelled).toBeTrue();
    await new Promise((r) => setTimeout(r, 330));
    http
      .expectOne('/api/v1/search?q=ash')
      .flush({ students: [], schools: [], mentors: [], centres: [] });
    expect(c.note()).toBe('No results');
    http.verify();
  });
  it('restores list parameters on navigation and sends just filters to matching IDs', async () => {
    const h = await RouterTestingHarness.create();
    const http = TestBed.inject(HttpTestingController);
    const c = await h.navigateByUrl('/directory/schools?board=CBSE', Directory);
    const first = http.expectOne((r) => r.url === '/api/v1/schools');
    expect(first.request.params.has('sort')).toBeFalse();
    await TestBed.inject(Router).navigateByUrl(
      '/directory/schools?board=CBSE&page=1&size=10&sort=name,asc',
    );
    expect(first.cancelled).toBeTrue();
    const req = http.expectOne((r) => r.params.get('sort') === 'name,asc');
    expect(req.request.params.get('page')).toBe('1');
    req.flush({ content: [{ id: 22, name: 'Greenwood', status: 'ACTIVE' }], totalElements: 11 });
    h.detectChanges();
    c.all();
    const ids = http.expectOne('/api/v1/directory/schools/ids');
    expect(ids.request.body).toEqual({ filters: { board: 'CBSE' }, excludeIds: [] });
    ids.flush({ ids: [22, 23], count: 2 });
    expect(c.selection.count).toBe(2);
    http.verify();
  });
  it('lists franchisees with server paging and includes them in quick search', async () => {
    const h = await RouterTestingHarness.create();
    const http = TestBed.inject(HttpTestingController);
    await h.navigateByUrl(
      '/directory/franchisees?territory=West&franchiseTier=MASTER&page=1&size=10&sort=name,asc',
      Directory,
    );
    const list = http.expectOne((r) => r.url === '/api/v1/franchisees');
    expect(list.request.params.get('territory')).toBe('West');
    expect(list.request.params.get('franchiseTier')).toBe('MASTER');
    expect(list.request.params.get('page')).toBe('1');
    expect(list.request.params.get('size')).toBe('10');
    expect(list.request.params.get('sort')).toBe('name,asc');
    const franchisee = {
      id: 17,
      name: 'West Robotics',
      city: 'Mumbai',
      status: 'ACTIVE',
      franchiseTier: 'MASTER',
    };
    list.flush({ content: [franchisee], totalElements: 11 });
    h.detectChanges();
    expect(h.routeNativeElement!.querySelector('[aria-current="page"]')?.textContent).toContain(
      'Franchisees',
    );
    expect(
      h.routeNativeElement!.querySelector('a[href="/profile/franchisees/17"]')?.textContent,
    ).toContain('West Robotics');

    const fixture = TestBed.createComponent(FilterBar);
    fixture.componentRef.setInput('state', readState('centres', {}, false));
    fixture.detectChanges();
    const bar = fixture.componentInstance;
    bar.quick.setValue('West');
    await new Promise((resolve) => setTimeout(resolve, 350));
    http.expectOne('/api/v1/search?q=West').flush({ franchisees: [franchisee] });
    expect(bar.hits()[0]).toEqual(jasmine.objectContaining({ group: 'franchisees', id: 17 }));
    http.verify();
  });
});
