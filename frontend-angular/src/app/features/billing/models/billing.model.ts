export type InvoiceStatus = 'PENDING' | 'ISSUED' | 'PAID' | 'OVERDUE';
export type InvoiceDocumentType = 'INVOICE' | 'CREDIT_NOTE';

export interface Invoice {
  id: number;
  invoiceNumber: string;
  shipmentId: number;
  clientId: number;
  amount: number;
  currency: string;
  status: InvoiceStatus;
  documentType?: InvoiceDocumentType;
  originalInvoiceId?: number;
  totalHt?: number;
  vatAmount?: number;
  vatAmount20?: number;
  vatAmount10?: number;
  totalTtc?: number;
  dueDate?: string;
  issuedAt?: string;
}

export interface DailyReport {
  id: number;
  reportDate: string;
  currency: string;
  totalShipments: number;
  deliveredCount: number;
  failedCount?: number | null;
  datedDeliveries?: number | null;
  delayedCount: number;
  onTimeRatePercent: number;
  totalRevenue: number;
}

export interface OverdueInvoice {
  id: number;
  invoiceNumber: string;
  clientId: number;
  amount: number;
  currency: string;
  dueDate: string;
  daysOverdue: number;
}

export type OverdueBuckets = Record<'0-30' | '31-60' | '61-90' | '90+', OverdueInvoice[]>;

export interface CodCustodyEntry {
  id: number;
  trackingNumber: string;
  shipmentId: number;
  fromAccount: string;
  toAccount: string;
  amount: number;
  status: 'COLLECTED' | 'HANDED_OVER' | 'DEPOSITED';
  recordedAt: string;
}

export interface MerchantRemittanceBatch {
  id: number;
  merchantId: number;
  batchNumber: string;
  grossCodCollected: number;
  totalDeliveryFees: number;
  totalRtoFees: number;
  netPayoutAmount: number;
  bankRib24: string;
  status: 'DRAFT' | 'APPROVED' | 'PAID';
}

export interface TariffQuote {
  baseAmount: number;
  fuelSurcharge: number;
  totalAmount: number;
  billableWeightKg: number;
  currency: string;
}

export type SimulatedPaymentStatus = 'PENDING' | 'PAID' | 'FAILED' | 'EXPIRED' | 'REFUNDED';
export type SimulatedPaymentPurpose = 'SHIPPING_FEE' | 'COD' | 'INVOICE';
export type SimulatedPayerType = 'SENDER' | 'RECIPIENT';

export interface SimulatedPayment {
  id: number;
  shipmentId: number;
  trackingCode?: string | null;
  invoiceId?: number | null;
  clientId?: number | null;
  payerType: SimulatedPayerType;
  purpose: SimulatedPaymentPurpose;
  method: 'SIMULATED_ONLINE';
  amount: number;
  currency: string;
  status: SimulatedPaymentStatus;
  idempotencyKey: string;
  publicToken?: string | null;
  expiresAt?: string | null;
  paidAt?: string | null;
  refundedAt?: string | null;
  providerReference?: string | null;
  createdAt: string;
  simulationMode: boolean;
}

export interface PublicSimulatedPayment {
  trackingCode?: string | null;
  purpose: SimulatedPaymentPurpose;
  payerType: SimulatedPayerType;
  amount: number;
  currency: string;
  status: SimulatedPaymentStatus;
  expiresAt?: string | null;
  paidAt?: string | null;
  providerReference?: string | null;
  simulationMode: boolean;
}

export interface PaymentReceipt {
  paymentId: number;
  providerReference: string;
  trackingCode?: string | null;
  purpose: SimulatedPaymentPurpose;
  payerType: SimulatedPayerType;
  amount: number;
  currency: string;
  status: SimulatedPaymentStatus;
  paidAt?: string | null;
  refundedAt?: string | null;
  notice: string;
}
