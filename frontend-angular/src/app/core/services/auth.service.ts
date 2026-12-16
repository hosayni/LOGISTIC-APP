import { Injectable, computed, inject, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Router } from '@angular/router';
import { Observable, tap } from 'rxjs';
import { environment } from '../../../environments/environment';
import {
  AuthResponse,
  AuthUser,
  LoginRequest,
  RegisterRequest,
  Role
} from '../models/auth.model';

const TOKEN_STORAGE_KEY = 'smartlogistics_jwt';

interface JwtPayload {
  sub?: string;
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

  readonly currentUser = this.currentUserSignal.asReadonly();
  readonly isAuthenticated = computed(() => this.currentUserSignal() !== null && this.getToken() !== null);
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

  logout(): void {
    localStorage.removeItem(TOKEN_STORAGE_KEY);
    this.currentUserSignal.set(null);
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
      this.currentUserSignal.set(null);
      return null;
    }
    return token;
  }

  hasRole(allowedRoles: Role[]): boolean {
    const role = this.userRole();
    return role !== null && allowedRoles.includes(role);
  }

  private storeSession(response: AuthResponse): void {
    localStorage.setItem(TOKEN_STORAGE_KEY, response.token);
    this.currentUserSignal.set({
      email: response.email,
      fullName: response.fullName,
      role: response.role
    });
  }

  private restoreUserFromStorage(): AuthUser | null {
    const token = localStorage.getItem(TOKEN_STORAGE_KEY);
    if (!token) {
      return null;
    }
    const payload = this.decodePayload(token);
    if (!payload || this.isExpired(payload) || !payload.sub || !payload.role) {
      localStorage.removeItem(TOKEN_STORAGE_KEY);
      return null;
    }
    return {
      email: payload.sub,
      fullName: payload.fullName ?? payload.sub,
      role: payload.role
    };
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
