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

export interface RefreshTokenRequest {
  refreshToken: string;
}

export interface AuthResponse {
  token: string;
  refreshToken?: string;
  expiresIn?: number;
  userId?: number;
  email: string;
  fullName: string;
  role: Role;
}

export interface AuthUser {
  userId?: number;
  email: string;
  fullName: string;
  role: Role;
}
