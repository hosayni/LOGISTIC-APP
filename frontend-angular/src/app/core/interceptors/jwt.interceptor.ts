import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, throwError } from 'rxjs';
import { AuthService } from '../services/auth.service';

export const jwtInterceptor: HttpInterceptorFn = (req, next) => {
  const authService = inject(AuthService);
  const router = inject(Router);

  const isPublicAuthEndpoint =
    req.url.includes('/auth/login') || req.url.includes('/auth/register') || req.url.includes('/tracking/public/');

  const token = isPublicAuthEndpoint ? null : authService.getToken();
  const outgoingRequest = token
    ? req.clone({
        setHeaders: {
          Authorization: `Bearer ${token}`
        }
      })
    : req;

  return next(outgoingRequest).pipe(
    catchError((error: unknown) => {
      if (error instanceof HttpErrorResponse) {
        if (error.status === 401 && !isPublicAuthEndpoint) {
          authService.logout();
        } else if (error.status === 403) {
          router.navigate(['/unauthorized']);
        }
      }
      return throwError(() => error);
    })
  );
};
