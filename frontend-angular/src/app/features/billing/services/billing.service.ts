import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../../environments/environment';
import {
  CodCustodyEntry,
  DailyReport,
  Invoice,
  MerchantRemittanceBatch,
  OverdueBuckets,
  PaymentReceipt,
  PublicSimulatedPayment,
  SimulatedPayerType,
  SimulatedPayment,
  SimulatedPaymentPurpose,
  TariffQuote
} from '../models/billing.model';

@Injectable({ providedIn: 'root' })
export class BillingService {
  private readonly http = inject(HttpClient);
  private readonly api = environment.apiUrl;

  getInvoices(): Observable<Invoice[]> {
    return this.http.get<Invoice[]>(`${this.api}/invoices`);
  }

  createInvoice(payload: {
    invoiceNumber: string;
    shipmentId: number;
    clientId: number;
    amount: number;
    currency?: string;
    clientEmail?: string | null;
    clientIce?: string | null;
  }): Observable<Invoice> {
    return this.http.post<Invoice>(`${this.api}/invoices`, {
      ...payload,
      currency: payload.currency || 'MAD'
    });
  }

  issueInvoice(id: number): Observable<Invoice> {
    return this.http.post<Invoice>(`${this.api}/invoices/${id}/issue`, {});
  }

  confirmPayment(id: number): Observable<Invoice> {
    return this.http.post<Invoice>(`${this.api}/invoices/${id}/confirm-payment`, {});
  }

  getOverdue(): Observable<OverdueBuckets> {
    return this.http.get<OverdueBuckets>(`${this.api}/billing/dunning/overdue`);
  }

  calculate(input: { weightKg: number; volumeM3: number; distanceKm: number; priority: string; fuelPercent: number }): Observable<TariffQuote> {
    return new Observable((subscriber) => {
      this.http.post<{ amount: number; currency: string }>(`${this.api}/billing/calculate`, {
        weightKg: input.weightKg,
        volumeM3: input.volumeM3,
        distanceKm: input.distanceKm,
        priority: input.priority
      }).subscribe({
        next: (result) => {
          const baseAmount = Number(result.amount);
          const fuelSurcharge = Math.round((baseAmount * input.fuelPercent / 100) * 100) / 100;
          subscriber.next({
            baseAmount,
            fuelSurcharge,
            totalAmount: Math.round((baseAmount + fuelSurcharge) * 100) / 100,
            billableWeightKg: input.weightKg,
            currency: result.currency || 'MAD'
          });
          subscriber.complete();
        },
        error: (error) => subscriber.error(error)
      });
    });
  }

  downloadInvoice(id: number): Observable<Blob> {
    return this.http.get(`${this.api}/invoices/${id}/pdf`, { responseType: 'blob' });
  }

  createCreditNote(id: number): Observable<Invoice> {
    return this.http.post<Invoice>(`${this.api}/invoices/${id}/credit-note`, {});
  }

  uploadTransferProof(id: number, file: File): Observable<unknown> {
    const body = new FormData();
    body.append('file', file);
    return this.http.post(`${this.api}/invoices/${id}/bank-transfer-proof`, body);
  }

  simulatePayment(id: number): Observable<unknown> {
    return this.http.post(`${this.api}/billing/sandbox/simulate-payment/${id}`, {});
  }

  collectCod(payload: { trackingNumber: string; shipmentId: number; driverId: number; amount: number }): Observable<CodCustodyEntry> {
    return this.http.post<CodCustodyEntry>(`${this.api}/billing/cod/collect`, payload);
  }

  handoverCod(payload: { trackingNumber: string; fromAccount: string; toAccount: string }): Observable<CodCustodyEntry> {
    return this.http.post<CodCustodyEntry>(`${this.api}/billing/cod/handover`, payload);
  }

  generateRemittance(payload: {
    merchantId: number;
    batchNumber: string;
    bankRib24: string;
    shipments: { trackingNumber: string; deliveryFee: number; rtoFee: number }[];
  }): Observable<MerchantRemittanceBatch> {
    return this.http.post<MerchantRemittanceBatch>(`${this.api}/billing/cod/remittances/generate`, payload);
  }

  getReports(): Observable<DailyReport[]> {
    return this.http.get<DailyReport[]>(`${this.api}/reports/daily`);
  }

  triggerReport(): Observable<DailyReport> {
    return this.http.post<DailyReport>(`${this.api}/reports/daily/trigger`, {});
  }

  downloadReport(id: number): Observable<Blob> {
    return this.http.get(`${this.api}/reports/daily/${id}/csv`, { responseType: 'blob' });
  }

  private saveBlob(blob: Blob, filename: string): void {
    const url = URL.createObjectURL(blob);
    const anchor = document.createElement('a');
    anchor.href = url;
    anchor.download = filename;
    anchor.click();
    URL.revokeObjectURL(url);
  }

  saveInvoicePdf(id: number, number: string): void {
    this.downloadInvoice(id).subscribe({ next: (blob) => this.saveBlob(blob, `${number}.pdf`) });
  }

  saveReportCsv(id: number, date: string): void {
    this.downloadReport(id).subscribe({ next: (blob) => this.saveBlob(blob, `rapport-journalier-${date}.csv`) });
  }

  initiatePayment(payload: {
    shipmentId: number;
    invoiceId?: number | null;
    payerType?: SimulatedPayerType;
    purpose: SimulatedPaymentPurpose;
    idempotencyKey?: string;
    generatePublicLink?: boolean;
  }): Observable<SimulatedPayment> {
    return this.http.post<SimulatedPayment>(`${this.api}/billing/payments`, payload);
  }

  getPayments(): Observable<SimulatedPayment[]> {
    return this.http.get<SimulatedPayment[]>(`${this.api}/billing/payments`);
  }

  getPaymentById(id: number): Observable<SimulatedPayment> {
    return this.http.get<SimulatedPayment>(`${this.api}/billing/payments/${id}`);
  }

  getPaymentReceipt(id: number): Observable<PaymentReceipt> {
    return this.http.get<PaymentReceipt>(`${this.api}/billing/payments/${id}/receipt`);
  }

  simulatePaymentOutcome(id: number, succeed: boolean): Observable<SimulatedPayment> {
    return this.http.post<SimulatedPayment>(`${this.api}/billing/payments/${id}/simulate`, { succeed });
  }

  refundPayment(id: number): Observable<SimulatedPayment> {
    return this.http.post<SimulatedPayment>(`${this.api}/billing/payments/${id}/refund`, {});
  }

  getPublicPayment(token: string): Observable<PublicSimulatedPayment> {
    return this.http.get<PublicSimulatedPayment>(`${this.api}/billing/public/pay/${token}`);
  }

  simulatePublicPaymentOutcome(token: string, succeed: boolean): Observable<PublicSimulatedPayment> {
    return this.http.post<PublicSimulatedPayment>(`${this.api}/billing/public/pay/${token}/simulate`, { succeed });
  }
}
