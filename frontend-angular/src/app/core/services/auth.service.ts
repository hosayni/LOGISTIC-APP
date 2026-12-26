import { Injectable, computed, inject, signal } from '@angular/core';
import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Router } from '@angular/router';
import { Observable, catchError, finalize, map, shareReplay, tap, throwError } from 'rxjs';
import { environment } from '../../../environments/environment';
import {
  AuthResponse,
  AuthUser,
  LoginRequest,
  RefreshTokenRequest,
  RegisterRequest,
  Role
} from '../models/auth.model';

const TOKEN_STORAGE_KEY = 'smartlogistics_jwt';
const REFRESH_TOKEN_STORAGE_KEY = 'smartlogistics_refresh_jwt';

interface JwtPayload {
  sub?: string;
  userId?: number;
  role?: Role;
  fullName?: string;
  exp?: number;
}

@Injectable({
  providedIn: 'root'
})
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  private readonly authApiUrl = `${environment.apiUrl}/auth`;

  private readonly currentUserSignal = signal<AuthUser | null>(this.restoreUserFromStorage());
  private refreshInFlight$: Observable<string> | null = null;

  readonly currentUser = this.currentUserSignal.asReadonly();
  readonly isAuthenticated = computed(
    () => this.currentUserSignal() !== null && (this.getToken() !== null || this.getRefreshToken() !== null)
  );
  readonly userRole = computed<Role | null>(() => this.currentUserSignal()?.role ?? null);

  login(payload: LoginRequest): Observable<AuthResponse> {
    return this.http.post<AuthResponse>(`${this.authApiUrl}/login`, payload).pipe(
      tap((res) => this.storeSession(res))
    );
  }

  register(payload: RegisterRequest): Observable<AuthResponse> {
    return this.http.post<AuthResponse>(`${this.authApiUrl}/register`, payload).pipe(
      tap((res) => this.storeSession(res))
    );
  }

  refreshAccessToken(): Observable<string> {
    if (this.refreshInFlight$) {
      return this.refreshInFlight$;
    }

    const refreshToken = this.getRefreshToken();
    if (!refreshToken) {
      return throwError(() => new Error('No refresh token available'));
    }

    const body: RefreshTokenRequest = { refreshToken };
    this.refreshInFlight$ = this.http
      .post<AuthResponse>(`${this.authApiUrl}/refresh`, body)
      .pipe(
        tap((res) => this.storeSession(res)),
        map((res) => res.token),
        catchError((err) => {
          this.clearSession();
          return throwError(() => err);
        }),
        finalize(() => {
          this.refreshInFlight$ = null;
        }),
        shareReplay(1)
      );

    return this.refreshInFlight$;
  }

  logout(): void {
    const accessToken = localStorage.getItem(TOKEN_STORAGE_KEY);
    const refreshToken = localStorage.getItem(REFRESH_TOKEN_STORAGE_KEY);

    if (accessToken || refreshToken) {
      const headers = accessToken
        ? new HttpHeaders({ Authorization: `Bearer ${accessToken}` })
        : undefined;
      this.http
        .post(`${this.authApiUrl}/logout`, { refreshToken }, { headers })
        .pipe(catchError(() => throwError(() => null)))
        .subscribe({ error: () => {} });
    }

    this.clearSession();
    this.router.navigate(['/login']);
  }

  getToken(): string | null {
    const token = localStorage.getItem(TOKEN_STORAGE_KEY);
    if (!token) {
      return null;
    }
    const decoded = this.decodePayload(token);
    if (!decoded || this.isExpired(decoded)) {
      localStorage.removeItem(TOKEN_STORAGE_KEY);
      if (!this.getRefreshToken()) {
        this.currentUserSignal.set(null);
      }
      return null;
    }
    return token;
  }

  getRefreshToken(): string | null {
    const refreshToken = localStorage.getItem(REFRESH_TOKEN_STORAGE_KEY);
    if (!refreshToken) {
      return null;
    }
    const decoded = this.decodePayload(refreshToken);
    if (!decoded || this.isExpired(decoded)) {
      localStorage.removeItem(REFRESH_TOKEN_STORAGE_KEY);
      return null;
    }
    return refreshToken;
  }

  hasRole(allowedRoles: Role[]): boolean {
    const role = this.userRole();
    return role !== null && allowedRoles.includes(role);
  }

  private storeSession(response: AuthResponse): void {
    localStorage.setItem(TOKEN_STORAGE_KEY, response.token);
    if (response.refreshToken) {
      localStorage.setItem(REFRESH_TOKEN_STORAGE_KEY, response.refreshToken);
    }
    this.currentUserSignal.set({
      userId: response.userId,
      email: response.email,
      fullName: response.fullName,
      role: response.role
    });
  }

  private clearSession(): void {
    localStorage.removeItem(TOKEN_STORAGE_KEY);
    localStorage.removeItem(REFRESH_TOKEN_STORAGE_KEY);
    this.currentUserSignal.set(null);
  }

  private restoreUserFromStorage(): AuthUser | null {
    const token = localStorage.getItem(TOKEN_STORAGE_KEY);
    if (token) {
      const payload = this.decodePayload(token);
      if (payload && !this.isExpired(payload) && payload.sub && payload.role) {
        return {
          userId: payload.userId,
          email: payload.sub,
          fullName: payload.fullName ?? payload.sub,
          role: payload.role
        };
      }
      localStorage.removeItem(TOKEN_STORAGE_KEY);
    }

    const refreshToken = localStorage.getItem(REFRESH_TOKEN_STORAGE_KEY);
    if (refreshToken) {
      const payload = this.decodePayload(refreshToken);
      if (payload && !this.isExpired(payload) && payload.sub && payload.role) {
        return {
          userId: payload.userId,
          email: payload.sub,
          fullName: payload.fullName ?? payload.sub,
          role: payload.role
        };
      }
      localStorage.removeItem(REFRESH_TOKEN_STORAGE_KEY);
    }

    return null;
  }

  private decodePayload(token: string): JwtPayload | null {
    try {
      const parts = token.split('.');
      if (parts.length !== 3) {
        return null;
      }
      const base64Url = parts[1].replace(/-/g, '+').replace(/_/g, '/');
      const padded = base64Url.padEnd(base64Url.length + ((4 - (base64Url.length % 4)) % 4), '=');
      const binary = atob(padded);
      const bytes = Uint8Array.from(binary, (c) => c.charCodeAt(0));
      const json = new TextDecoder().decode(bytes);
      return JSON.parse(json) as JwtPayload;
    } catch {
      return null;
    }
  }

  private isExpired(payload: JwtPayload): boolean {
    if (!payload.exp) {
      return false;
    }
    return Date.now() >= payload.exp * 1000;
  }
}
