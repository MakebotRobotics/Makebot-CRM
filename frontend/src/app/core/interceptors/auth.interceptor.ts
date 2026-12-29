import { inject } from '@angular/core';
import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { catchError, of, switchMap, throwError } from 'rxjs';
import { AuthService } from '../auth/auth.service';

export const authInterceptor: HttpInterceptorFn = (request, next) => {
  const auth = inject(AuthService);
  const api = request.url.startsWith('/api/');
  if (/^\/api\/v1\/auth\/(login|refresh)$/.test(request.url)) {
    return next(request.clone({
      withCredentials: true,
      headers: request.headers.delete('Authorization'),
    }));
  }
  const token = auth.token();
  const send = (value: string | null) =>
    next(
      request.clone({
        withCredentials: true,
        setHeaders: api && value ? { Authorization: 'Bearer ' + value } : {},
      }),
    );
  if (!api || request.url === '/api/v1/auth/logout') return send(token);
  return send(token).pipe(
    catchError((error) => {
      if (!(error instanceof HttpErrorResponse) || error.status !== 401 || !auth.user())
        return throwError(() => error);
      const renewed =
        auth.token() !== token
          ? of(auth.token())
          : auth.refresh().pipe(
              switchMap((s) => of(s.accessToken)),
              catchError((err) => {
                auth.endSession();
                return throwError(() => err);
              }),
            );
      return renewed.pipe(
        switchMap((value) =>
          send(value).pipe(
            catchError((err) => {
              if (err.status === 401) auth.logout();
              return throwError(() => err);
            }),
          ),
        ),
      );
    }),
  );
};
