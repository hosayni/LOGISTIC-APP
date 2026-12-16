export type Role = 'ADMIN' | 'CLIENT' | 'DRIVER';

export interface LoginRequest {
  email: string;
  password: string;
}

export interface RegisterRequest {
  fullName: string;
  email: string;
  password: string;
  role: Role;
}

export interface AuthResponse {
  token: string;
  email: string;
  fullName: string;
  role: Role;
}

export interface AuthUser {
  email: string;
  fullName: string;
  role: Role;
}
