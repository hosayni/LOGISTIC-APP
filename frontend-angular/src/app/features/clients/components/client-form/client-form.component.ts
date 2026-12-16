import { Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { NotificationPreference } from '../../models/client.model';
import { ClientService } from '../../services/client.service';

@Component({
  selector: 'app-client-form',
  standalone: true,
  imports: [ReactiveFormsModule, RouterLink],
  templateUrl: './client-form.component.html'
})
export class ClientFormComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly clientService = inject(ClientService);

  readonly isEditMode = signal(false);
  readonly clientId = signal<number | null>(null);
  readonly loading = signal(false);
  readonly errorMessage = signal<string | null>(null);

  readonly preferences: NotificationPreference[] = ['EMAIL', 'SMS', 'BOTH'];

  readonly clientForm = this.fb.nonNullable.group({
    fullName: ['', [Validators.required, Validators.minLength(2), Validators.maxLength(120)]],
    email: ['', [Validators.required, Validators.email]],
    phone: ['', [Validators.required, Validators.minLength(6), Validators.maxLength(30)]],
    notificationPreference: ['BOTH' as NotificationPreference, [Validators.required]]
  });

  ngOnInit(): void {
    const idParam = this.route.snapshot.paramMap.get('id');
    if (idParam) {
      const id = Number(idParam);
      this.isEditMode.set(true);
      this.clientId.set(id);
      this.loadClient(id);
    }
  }

  private loadClient(id: number): void {
    this.loading.set(true);
    this.clientService.getById(id).subscribe({
      next: (client) => {
        this.clientForm.patchValue({
          fullName: client.fullName,
          email: client.email,
          phone: client.phone,
          notificationPreference: client.notificationPreference
        });
        this.loading.set(false);
      },
      error: (err) => {
        this.loading.set(false);
        this.errorMessage.set(err?.error?.message ?? 'Client introuvable.');
      }
    });
  }

  onSubmit(): void {
    if (this.clientForm.invalid) {
      this.clientForm.markAllAsTouched();
      return;
    }

    this.loading.set(true);
    this.errorMessage.set(null);
    const payload = this.clientForm.getRawValue();
    const id = this.clientId();

    const request$ =
      this.isEditMode() && id !== null
        ? this.clientService.update(id, payload)
        : this.clientService.create(payload);

    request$.subscribe({
      next: (saved) => {
        this.loading.set(false);
        this.router.navigate(['/clients', saved.id]);
      },
      error: (err) => {
        this.loading.set(false);
        this.errorMessage.set(err?.error?.message ?? "Erreur lors de l'enregistrement.");
      }
    });
  }
}
