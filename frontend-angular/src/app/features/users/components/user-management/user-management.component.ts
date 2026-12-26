import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { DatePipe } from '@angular/common';
import { Role } from '../../../../core/models/auth.model';
import { AuthService } from '../../../../core/services/auth.service';
import { ConfirmDialogService } from '../../../../core/services/confirm-dialog.service';
import { ToastService } from '../../../../core/services/toast.service';
import { UserAccount, UserCreateRequest, UserUpdateRequest } from '../../models/user.model';
import { UserService } from '../../services/user.service';

@Component({
  selector: 'app-user-management',
  standalone: true,
  imports: [ReactiveFormsModule, DatePipe],
  templateUrl: './user-management.component.html'
})
export class UserManagementComponent implements OnInit {
  private readonly userService = inject(UserService);
  private readonly authService = inject(AuthService);
  private readonly confirmDialog = inject(ConfirmDialogService);
  private readonly toast = inject(ToastService);
  private readonly fb = inject(FormBuilder);

  readonly roles: Role[] = ['ADMIN', 'CLIENT', 'DRIVER'];
  readonly users = signal<UserAccount[]>([]);
  readonly loading = signal(true);
  readonly saving = signal(false);
  readonly errorMessage = signal<string | null>(null);
  readonly successMessage = signal<string | null>(null);

  readonly roleFilter = signal<Role | ''>('');
  readonly statusFilter = signal<'ALL' | 'ACTIVE' | 'INACTIVE'>('ALL');
  readonly searchTerm = signal('');

  readonly modalOpen = signal(false);
  readonly editingUser = signal<UserAccount | null>(null);
  readonly currentUserEmail = computed(() => this.authService.currentUser()?.email?.toLowerCase() ?? '');

  readonly filteredUsers = computed(() => {
    const query = this.searchTerm().trim().toLowerCase();
    if (!query) {
      return this.users();
    }
    return this.users().filter(
      (u) =>
        u.fullName.toLowerCase().includes(query) ||
        u.email.toLowerCase().includes(query) ||
        u.role.toLowerCase().includes(query)
    );
  });

  readonly userForm = this.fb.nonNullable.group({
    fullName: ['', [Validators.required, Validators.minLength(2), Validators.maxLength(120)]],
    email: ['', [Validators.required, Validators.email, Validators.maxLength(150)]],
    role: ['CLIENT' as Role, [Validators.required]],
    password: ['']
  });

  ngOnInit(): void {
    this.loadUsers();
  }

  loadUsers(): void {
    this.loading.set(true);
    this.errorMessage.set(null);

    const role = this.roleFilter();
    const active =
      this.statusFilter() === 'ALL' ? null : this.statusFilter() === 'ACTIVE';

    this.userService.getUsers(role, active).subscribe({
      next: (data) => {
        this.users.set(data);
        this.loading.set(false);
      },
      error: (err) => {
        this.loading.set(false);
        this.errorMessage.set(
          err?.error?.message ?? 'Impossible de charger les comptes utilisateurs.'
        );
      }
    });
  }

  onRoleFilterChange(event: Event): void {
    this.roleFilter.set((event.target as HTMLSelectElement).value as Role | '');
    this.loadUsers();
  }

  onStatusFilterChange(event: Event): void {
    this.statusFilter.set((event.target as HTMLSelectElement).value as 'ALL' | 'ACTIVE' | 'INACTIVE');
    this.loadUsers();
  }

  onSearch(event: Event): void {
    this.searchTerm.set((event.target as HTMLInputElement).value);
  }

  openCreateModal(): void {
    this.editingUser.set(null);
    this.errorMessage.set(null);
    this.successMessage.set(null);
    this.userForm.reset({ fullName: '', email: '', role: 'CLIENT', password: '' });
    this.userForm.controls.password.setValidators([Validators.required, Validators.minLength(6)]);
    this.userForm.controls.password.updateValueAndValidity();
    this.modalOpen.set(true);
  }

  openEditModal(user: UserAccount): void {
    this.editingUser.set(user);
    this.errorMessage.set(null);
    this.successMessage.set(null);
    this.userForm.reset({
      fullName: user.fullName,
      email: user.email,
      role: user.role,
      password: ''
    });
    this.userForm.controls.password.setValidators([Validators.minLength(6)]);
    this.userForm.controls.password.updateValueAndValidity();
    this.modalOpen.set(true);
  }

  closeModal(): void {
    this.modalOpen.set(false);
    this.editingUser.set(null);
  }

  onSubmit(): void {
    if (this.userForm.invalid) {
      this.userForm.markAllAsTouched();
      return;
    }

    this.saving.set(true);
    this.errorMessage.set(null);
    const raw = this.userForm.getRawValue();
    const target = this.editingUser();

    if (target) {
      const payload: UserUpdateRequest = {
        fullName: raw.fullName,
        email: raw.email,
        role: raw.role
      };
      if (raw.password.trim()) {
        payload.password = raw.password;
      }

      this.userService.updateUser(target.id, payload).subscribe({
        next: () => {
          this.saving.set(false);
          this.successMessage.set('Compte utilisateur mis à jour.');
          this.closeModal();
          this.loadUsers();
        },
        error: (err) => {
          this.saving.set(false);
          this.errorMessage.set(err?.error?.message ?? 'Erreur lors de la mise à jour.');
        }
      });
      return;
    }

    const createPayload: UserCreateRequest = {
      fullName: raw.fullName,
      email: raw.email,
      role: raw.role,
      password: raw.password
    };

    this.userService.createUser(createPayload).subscribe({
      next: () => {
        this.saving.set(false);
        this.successMessage.set('Compte utilisateur créé avec succès.');
        this.closeModal();
        this.loadUsers();
      },
      error: (err) => {
        this.saving.set(false);
        this.errorMessage.set(err?.error?.message ?? 'Erreur lors de la création.');
      }
    });
  }

  async toggleStatus(user: UserAccount): Promise<void> {
    const nextActive = !user.active;
    const actionLabel = nextActive ? 'activer' : 'désactiver';
    const confirmed = await this.confirmDialog.confirm({
      title: `${nextActive ? 'Activer' : 'Désactiver'} le compte`,
      message: `Voulez-vous vraiment ${actionLabel} le compte "${user.email}" ?`,
      confirmLabel: nextActive ? 'Activer' : 'Désactiver',
      variant: nextActive ? 'primary' : 'danger'
    });
    if (!confirmed) {
      return;
    }

    this.errorMessage.set(null);
    this.successMessage.set(null);

    this.userService.updateStatus(user.id, nextActive).subscribe({
      next: (updated) => {
        this.users.update((list) =>
          list.map((item) => (item.id === updated.id ? updated : item))
        );
        const msg = `Compte ${updated.email} ${updated.active ? 'activé' : 'désactivé'}.`;
        this.successMessage.set(msg);
        this.toast.success(msg);
      },
      error: (err) => {
        const msg = err?.error?.message ?? 'Impossible de modifier le statut du compte.';
        this.errorMessage.set(msg);
        this.toast.error(msg);
      }
    });
  }

  isSelf(user: UserAccount): boolean {
    return user.email.toLowerCase() === this.currentUserEmail();
  }

  roleBadgeClass(role: Role): string {
    switch (role) {
      case 'ADMIN':
        return 'bg-emsi text-white';
      case 'DRIVER':
        return 'bg-amber-100 text-amber-800';
      default:
        return 'bg-emsi-soft text-emsi';
    }
  }
}
