import { HttpErrorResponse, provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting, HttpTestingController } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { schoolForm, studentForm, payload } from './forms';
import { recordError } from './record-error';
import { SchoolTypeahead } from './school-typeahead';
import { DynamicForm } from './dynamic-form';

describe('Add Record', () => {
  it('rejects invalid student emails and future dates', () => {
    const f = studentForm();
    f.patchValue({
      firstName: 'Asha',
      email: 'invalid',
      parentEmail: 'bad',
      dateOfBirth: '2999-12-01',
    });
    expect(f.controls.email.invalid).toBeTrue();
    expect(f.controls.parentEmail.invalid).toBeTrue();
    expect(f.controls.dateOfBirth.invalid).toBeTrue();
    f.patchValue({ email: '', parentEmail: '', dateOfBirth: '2013-02-28' });
    expect(f.valid).toBeTrue();
    expect(payload(f)['email']).toBeNull();
  });
  it('checks name, PIN and website', () => {
    const f = schoolForm();
    f.patchValue({ name: '  ', pinCode: '12345A', website: 'invalid' });
    expect(f.controls.name.invalid).toBeTrue();
    expect(f.controls.pinCode.invalid).toBeTrue();
    expect(f.controls.website.invalid).toBeTrue();
    f.patchValue({
      name: 'Greenwood High School',
      pinCode: '400001',
      website: 'https://greenwood.example.com',
    });
    expect(f.valid).toBeTrue();
  });
  for (const error of [
    { code: 'VALIDATION_ERROR', fieldErrors: [{ field: 'email', message: 'Invalid email' }] },
    { error: 'Bad Request', message: 'Invalid email', details: ['email'] },
  ]) {
    it('maps ' + ('code' in error ? 'current' : 'legacy') + ' validation errors', () => {
      const f = studentForm();
      recordError(new HttpErrorResponse({ status: 400, error }), f, 'Student');
      expect(f.controls.email.getError('server')).toBe('Invalid email');
      expect(f.controls.email.touched).toBeTrue();
    });
  }
  it('extracts duplicate IDs and distinguishes student email conflicts', () => {
    const err = new HttpErrorResponse({
      status: 409,
      error: { code: 'DUPLICATE', fieldErrors: [{ field: 'existingRecordId', message: '42' }] },
    });
    expect(recordError(err, schoolForm(), 'School').id).toBe(42);
    expect(recordError(err, studentForm(), 'Student').message).toContain('email');
  });
  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
  });
  it('debounces, cancels stale lookups and clears selection', async () => {
    const c = TestBed.createComponent(SchoolTypeahead).componentInstance;
    const http = TestBed.inject(HttpTestingController);
    c.search.setValue('Gr');
    http.expectNone('/api/v1/lookups/schools?q=Gr');
    await new Promise((resolve) => setTimeout(resolve, 330));
    const req = http.expectOne('/api/v1/lookups/schools?q=Gr');
    c.search.setValue('Green');
    expect(req.cancelled).toBeTrue();
    c.select(null);
    expect(c.results()).toEqual([]);
    http.verify();
  });
  it('posts one student with schoolId and resets after success', () => {
    const fixture = TestBed.createComponent(DynamicForm);
    fixture.componentRef.setInput('kind', 'Student');
    fixture.detectChanges();
    const c = fixture.componentInstance;
    c.form().get('firstName')!.setValue('Asha');
    c.selectSchool(21);
    c.save();
    c.save();
    const http = TestBed.inject(HttpTestingController);
    const req = http.expectOne('/api/v1/students');
    expect(req.request.body.schoolId).toBe(21);
    expect(req.request.body.dateOfBirth).toBeNull();
    req.flush({ id: 15, firstName: 'Asha' });
    expect(c.form().invalid).toBeTrue();
    http.verify();
  });
});
