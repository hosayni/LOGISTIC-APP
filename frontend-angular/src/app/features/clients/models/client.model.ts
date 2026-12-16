export type NotificationPreference = 'EMAIL' | 'SMS' | 'BOTH';

export type AddressType = 'SHIPPING' | 'BILLING';

export interface Address {
  id: number;
  street: string;
  city: string;
  postalCode: string;
  country: string;
  type: AddressType;
  clientId: number;
}

export interface AddressRequest {
  street: string;
  city: string;
  postalCode: string;
  country: string;
  type: AddressType;
}

export interface Client {
  id: number;
  fullName: string;
  email: string;
  phone: string;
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
}
