import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../../environments/environment';
import { Role } from '../../../core/models/auth.model';
import {
  UserAccount,
  UserCreateRequest,
  UserStatusUpdateRequest,
  UserUpdateRequest
} from '../models/user.model';

@Injectable({
  providedIn: 'root'
})
export class UserService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = `${environment.apiUrl}/users`;

  getUsers(role?: Role | '', active?: boolean | null): Observable<UserAccount[]> {
    let params = new HttpParams();
    if (role) {
      params = params.set('role', role);
    }
    if (active !== null && active !== undefined) {
      params = params.set('active', String(active));
    }
    return this.http.get<UserAccount[]>(this.baseUrl, { params });
  }

  getUserById(id: number): Observable<UserAccount> {
    return this.http.get<UserAccount>(`${this.baseUrl}/${id}`);
  }

  createUser(payload: UserCreateRequest): Observable<UserAccount> {
    return this.http.post<UserAccount>(this.baseUrl, payload);
  }

  updateUser(id: number, payload: UserUpdateRequest): Observable<UserAccount> {
    return this.http.put<UserAccount>(`${this.baseUrl}/${id}`, payload);
  }

  updateStatus(id: number, active: boolean): Observable<UserAccount> {
    const body: UserStatusUpdateRequest = { active };
    return this.http.patch<UserAccount>(`${this.baseUrl}/${id}/status`, body);
  }
}
