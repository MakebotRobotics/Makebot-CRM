import { TestBed } from '@angular/core/testing';
import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import {
  ActivatedRouteSnapshot,
  provideRouter,
  Router,
  RouterStateSnapshot,
} from '@angular/router';
import { AuthService } from './auth.service';
import { authInterceptor } from '../interceptors/auth.interceptor';
import { authGuard, roleGuard } from '../guards/access';
import { Session } from '../models/api';

describe('Session and route access', () => {
  let auth: AuthService, http: HttpTestingController, client: HttpClient;
  const session: Session = {
    accessToken: 'test-token',
    user: {
      id: 3,
      email: 'viewer@example.com',
      fullName: 'Asha Shah',
      role: 'VIEWER',
      enabled: true,
    },
  };
  const state = {} as RouterStateSnapshot;
  function login() {
    auth.login(session.user.email, 'test password').subscribe();
    const req = http.expectOne('/api/v1/auth/login');
    expect(req.request.body.email).toBe(session.user.email);
    expect(req.request.withCredentials).toBeTrue();
    expect(req.request.headers.has('Authorization')).toBeFalse();
    req.flush(session);
  }
  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
      ],
    });
    auth = TestBed.inject(AuthService);
    http = TestBed.inject(HttpTestingController);
    client = TestBed.inject(HttpClient);
    spyOn(TestBed.inject(Router), 'navigateByUrl').and.resolveTo(true);
  });
  afterEach(() => http.verify());
  it('logs in and logs out with the current token', () => {
    login();
    expect(auth.user()).toEqual(session.user);
    auth.logout();
    const req = http.expectOne('/api/v1/auth/logout');
    expect(req.request.headers.get('Authorization')).toBe('Bearer test-token');
    req.flush(null);
    expect(auth.token()).toBeNull();
    expect(auth.user()).toBeNull();
  });
  it('restores the user through the refresh cookie', () => {
    auth.refresh().subscribe();
    const req = http.expectOne('/api/v1/auth/refresh');
    expect(req.request.withCredentials).toBeTrue();
    expect(req.request.headers.has('Authorization')).toBeFalse();
    req.flush(session);
    expect(auth.user()).toEqual(session.user);
  });
  it('does not attach the previous access token when signing in again', () => {
    login();
    login();
  });
  it('redirects an anonymous visitor and allows an authenticated one', () => {
    const check = () =>
      TestBed.runInInjectionContext(() => authGuard({} as ActivatedRouteSnapshot, state));
    expect(String(check())).toBe('/login');
    login();
    expect(check()).toBeTrue();
  });
  it('denies a viewer the admin route but permits viewer routes', () => {
    login();
    const check = (roles: string[]) =>
      TestBed.runInInjectionContext(() =>
        roleGuard(Object.assign(Object.create(ActivatedRouteSnapshot.prototype), { data: { roles } }), state),
      );
    expect(String(check(['ADMIN']))).toBe('/dashboard');
    expect(check(['VIEWER'])).toBeTrue();
  });
  it('shares a single refresh, retries once, and logs out on another 401', () => {
    login();
    client.get('/api/v1/a').subscribe();
    client.get('/api/v1/b').subscribe({ error: () => {} });
    for (const path of ['a', 'b'])
      http.expectOne('/api/v1/' + path).flush(null, { status: 401, statusText: 'Unauthorized' });
    const refresh = http.expectOne('/api/v1/auth/refresh');
    expect(refresh.request.withCredentials).toBeTrue();
    expect(refresh.request.headers.has('Authorization')).toBeFalse();
    refresh.flush({ ...session, accessToken: 'new-token' });
    const retry = http.expectOne('/api/v1/a');
    expect(retry.request.headers.get('Authorization')).toBe('Bearer new-token');
    retry.flush({});
    http.expectOne('/api/v1/b').flush(null, { status: 401, statusText: 'Unauthorized' });
    http.expectOne('/api/v1/auth/logout').flush(null);
    http.expectNone('/api/v1/auth/refresh');
    expect(auth.user()).toBeNull();
  });
});
