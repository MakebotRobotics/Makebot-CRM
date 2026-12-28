import { computed, inject, Injectable, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Router } from '@angular/router';
import { catchError, finalize, Observable, of, shareReplay, tap } from 'rxjs';
import { Session } from '../models/api';

@Injectable({ providedIn: 'root' })
export class AuthService {
  private http = inject(HttpClient);
  private router = inject(Router);
  private session = signal<Session | null>(null);
  readonly user = computed(() => this.session()?.user ?? null);
  readonly token = computed(() => this.session()?.accessToken ?? null);
  private pending?: Observable<Session>;
  private generation = 0;

  login(email: string, password: string) {
    return this.http
      .post<Session>('/api/v1/auth/login', { email, password })
      .pipe(tap((s) => this.session.set(s)));
  }
  refresh(): Observable<Session> {
    if (!this.pending) {
      const generation = this.generation;
      this.pending = this.http.post<Session>('/api/v1/auth/refresh', {}).pipe(
        tap((s) => {
          if (generation === this.generation) this.session.set(s);
        }),
        finalize(() => (this.pending = undefined)),
        shareReplay({ bufferSize: 1, refCount: false }),
      );
    }
    return this.pending;
  }
  logout() {
    this.http
      .post<void>('/api/v1/auth/logout', {})
      .pipe(catchError(() => of(null)))
      .subscribe();
    this.endSession();
  }
  endSession() {
    this.generation++;
    this.session.set(null);
    void this.router.navigateByUrl('/login');
  }
}
