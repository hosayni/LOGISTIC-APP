export type NotificationPreference = 'EMAIL' | 'SMS' | 'BOTH';

export type AddressType = 'SHIPPING' | 'BILLING';

export type AddressValidationStatus = 'PENDING' | 'VERIFIED' | 'WARNING' | 'INVALID';

export type CreditCheckMode = 'WARN' | 'BLOCK';

export type CompanyAccountStatus = 'ACTIVE' | 'SUSPENDED' | 'CLOSED';

export interface Address {
  id: number;
  street: string;
  city: string;
  postalCode?: string | null;
  country: string;
  type: AddressType;
  validationStatus?: AddressValidationStatus;
  latitude?: number | null;
  longitude?: number | null;
  deliveryInstructions?: string | null;
  pudoCode?: string | null;
  clientId: number;
}

export interface AddressRequest {
  street: string;
  city: string;
  postalCode?: string | null;
  country: string;
  type: AddressType;
  latitude?: number | null;
  longitude?: number | null;
  deliveryInstructions?: string | null;
  pudoCode?: string | null;
}

export interface AddressValidationRequest {
  street: string;
  city: string;
  postalCode?: string | null;
  country: string;
  latitude?: number | null;
  longitude?: number | null;
  deliveryInstructions?: string | null;
  pudoCode?: string | null;
}

export interface AddressValidationResponse {
  validationStatus: AddressValidationStatus;
  normalizedStreet: string;
  normalizedCity: string;
  normalizedPostalCode: string | null;
  normalizedCountry: string;
  countryIso: string;
  latitude: number | null;
  longitude: number | null;
  deliveryInstructions: string | null;
  pudoCode: string | null;
  warnings: string[];
}

export interface Client {
  id: number;
  fullName: string;
  email: string;
  phone: string;
  phoneE164?: string | null;
  phoneCountryIso?: string | null;
  phoneVerified?: boolean;
  companyId?: number | null;
  userId?: number | null;
  notificationPreference: NotificationPreference;
  active: boolean;
  createdAt: string;
  addresses: Address[];
}

export interface ClientRequest {
  fullName: string;
  email: string;
  phone: string;
  notificationPreference: NotificationPreference;
  defaultCountry?: string | null;
  companyId?: number | null;
}

export interface CompanyAccount {
  id: number;
  legalName: string;
  taxIdIce: string;
  vatNumber?: string | null;
  creditLimit: number;
  currentExposure: number;
  availableCredit: number;
  creditCheckMode: CreditCheckMode;
  status: CompanyAccountStatus;
  version: number;
  createdAt: string;
  updatedAt: string;
}

export interface CompanyAccountRequest {
  legalName: string;
  taxIdIce: string;
  vatNumber?: string | null;
  creditLimit: number;
  currentExposure?: number;
  creditCheckMode?: CreditCheckMode;
  status?: CompanyAccountStatus;
}

export interface CreditCheckRequest {
  amount: number;
  shipmentReference?: string | null;
}

export interface CreditCheckResponse {
  companyId: number;
  approved: boolean;
  decision: 'APPROVED' | 'APPROVED_WITH_WARNING' | 'BLOCKED' | string;
  creditCheckMode: CreditCheckMode;
  status: CompanyAccountStatus;
  requestedAmount: number;
  currentExposure: number;
  projectedExposure: number;
  creditLimit: number;
  remainingCredit: number;
  message: string;
}
