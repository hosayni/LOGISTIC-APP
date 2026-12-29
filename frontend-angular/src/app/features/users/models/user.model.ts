import { Role } from '../../../core/models/auth.model';

export interface UserAccount {
  id: number;
  fullName: string;
  email: string;
  role: Role;
  active: boolean;
  createdAt: string;
}

export interface UserCreateRequest {
  fullName: string;
  email: string;
  password: string;
  role: Role;
}

export interface UserUpdateRequest {
  fullName: string;
  email: string;
  role: Role;
  password?: string;
}

export interface UserStatusUpdateRequest {
  active: boolean;
}
