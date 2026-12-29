import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../../environments/environment';
import {
  Address,
  AddressRequest,
  AddressValidationRequest,
  AddressValidationResponse,
  Client,
  ClientRequest,
  CompanyAccount,
  CompanyAccountRequest,
  CompanyAccountStatus,
  CreditCheckRequest,
  CreditCheckResponse
} from '../models/client.model';

@Injectable({
  providedIn: 'root'
})
export class ClientService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = `${environment.apiUrl}/clients`;
  linkAccount(id: number) {
    return this.http.put<void>(this.baseUrl + '/' + id + '/account', {});
  }

  private readonly companiesUrl = `${environment.apiUrl}/companies`;

  getAll(): Observable<Client[]> {
    return this.http.get<Client[]>(this.baseUrl);
  }

  getById(id: number): Observable<Client> {
    return this.http.get<Client>(`${this.baseUrl}/${id}`);
  }

  create(payload: ClientRequest): Observable<Client> {
    return this.http.post<Client>(this.baseUrl, payload);
  }

  update(id: number, payload: ClientRequest): Observable<Client> {
    return this.http.put<Client>(`${this.baseUrl}/${id}`, payload);
  }

  softDelete(id: number): Observable<void> {
    return this.http.delete<void>(`${this.baseUrl}/${id}`);
  }

  getAddresses(clientId: number): Observable<Address[]> {
    return this.http.get<Address[]>(`${this.baseUrl}/${clientId}/addresses`);
  }

  addAddress(clientId: number, payload: AddressRequest): Observable<Address> {
    return this.http.post<Address>(`${this.baseUrl}/${clientId}/addresses`, payload);
  }

  validateAddress(payload: AddressValidationRequest): Observable<AddressValidationResponse> {
    return this.http.post<AddressValidationResponse>(`${this.baseUrl}/addresses/validate`, payload);
  }

  getCompanies(status?: CompanyAccountStatus | ''): Observable<CompanyAccount[]> {
    let params = new HttpParams();
    if (status) {
      params = params.set('status', status);
    }
    return this.http.get<CompanyAccount[]>(this.companiesUrl, { params });
  }

  getCompanyById(id: number): Observable<CompanyAccount> {
    return this.http.get<CompanyAccount>(`${this.companiesUrl}/${id}`);
  }

  createCompany(payload: CompanyAccountRequest): Observable<CompanyAccount> {
    return this.http.post<CompanyAccount>(this.companiesUrl, payload);
  }

  checkCompanyCredit(id: number, payload: CreditCheckRequest): Observable<CreditCheckResponse> {
    return this.http.post<CreditCheckResponse>(`${this.companiesUrl}/${id}/credit-check`, payload);
  }
}
