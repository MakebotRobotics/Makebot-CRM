import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialog, MatDialogRef } from '@angular/material/dialog';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { of } from 'rxjs';
import { AuthService } from '../../core/auth/auth.service';
import { EmailSettings, TestEmailDialog } from './email';

const api = '/api/v1/email-accounts';
const account = {
  id: 6,
  emailAddress: 'sender@example.com',
  status: 'CONNECTED',
  connectedAt: '2026-01-01T08:00:00Z',
  lastError: null,
};

describe('Email settings', () => {
  let role: 'ADMIN' | 'STAFF';
  let http: HttpTestingController;

  beforeEach(() => {
    role = 'ADMIN';
    TestBed.configureTestingModule({
      providers: [
        provideRouter([{ path: 'settings/email', component: EmailSettings }]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: AuthService, useValue: { user: () => ({ role, email: 'admin@example.com' }) } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('displays the not-configured state and hides connect', async () => {
    const harness = await RouterTestingHarness.create();
    await harness.navigateByUrl('/settings/email', EmailSettings);
    http
      .expectOne(api)
      .flush(
        { code: 'GMAIL_NOT_CONFIGURED', message: 'Ask your administrator.' },
        { status: 409, statusText: 'Conflict' },
      );
    harness.detectChanges();
    expect(harness.routeNativeElement!.textContent).toContain('Gmail is not configured');
    expect(harness.routeNativeElement!.textContent).not.toContain('Connect Gmail');
  });

  it('shows status and the result banner but no write actions to STAFF', async () => {
    role = 'STAFF';
    const harness = await RouterTestingHarness.create();
    await harness.navigateByUrl('/settings/email?result=connected', EmailSettings);
    http.expectOne(api).flush([account]);
    harness.detectChanges();
    const text = harness.routeNativeElement!.textContent;
    expect(text).toContain('sender@example.com');
    expect(text).toContain('Gmail connected.');
    expect(text).not.toContain('Connect Gmail');
    expect(text).not.toContain('Disconnect');
    expect(text).not.toContain('Send test email');
  });

  it('disconnects only after admin confirms and refreshes the status', async () => {
    const harness = await RouterTestingHarness.create();
    const component = await harness.navigateByUrl('/settings/email', EmailSettings);
    http.expectOne(api).flush([account]);
    harness.detectChanges();
    const dialog = spyOn(TestBed.inject(MatDialog), 'open').and.returnValue({
      afterClosed: () => of(false),
    } as MatDialogRef<unknown>);
    const [current] = component.accounts();
    component.disconnect(current);
    http.expectNone(api + '/6');
    dialog.and.returnValue({ afterClosed: () => of(true) } as MatDialogRef<unknown>);
    component.disconnect(current);
    http.expectOne({ method: 'DELETE', url: api + '/6' }).flush(null);
    http.expectOne(api).flush([{ ...account, status: 'REVOKED' }]);
    expect(component.notice()).toBe('Gmail disconnected.');
  });
});

describe('Send test email dialog', () => {
  it('rejects multiple addresses and omits the recipient to use the logged-in admin', () => {
    const close = jasmine.createSpy('close');
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: MAT_DIALOG_DATA, useValue: { id: 6, defaultRecipient: 'admin@example.com' } },
        { provide: MatDialogRef, useValue: { close } },
      ],
    });
    const fixture = TestBed.createComponent(TestEmailDialog);
    const dialog = fixture.componentInstance;
    const http = TestBed.inject(HttpTestingController);
    dialog.to.setValue('one@example.com,two@example.com');
    dialog.send();
    http.expectNone(api + '/6/test-send');
    dialog.to.setValue('');
    dialog.send();
    const req = http.expectOne({ method: 'POST', url: api + '/6/test-send' });
    expect(req.request.body).toEqual({});
    req.flush(null);
    expect(close).toHaveBeenCalledWith('sent');
    http.verify();
  });
});
