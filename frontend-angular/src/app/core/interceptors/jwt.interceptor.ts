import { HttpContextToken, HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, switchMap, throwError } from 'rxjs';
import { AuthService } from '../services/auth.service';
import { ToastService } from '../services/toast.service';

const RETRY_AFTER_REFRESH = new HttpContextToken<boolean>(() => false);

export const jwtInterceptor: HttpInterceptorFn = (req, next) => {
  const authService = inject(AuthService);
  const toast = inject(ToastService);

  const isPublicAuthEndpoint =
    req.url.includes('/auth/login') ||
    req.url.includes('/auth/register') ||
    req.url.includes('/auth/refresh') ||
    req.url.includes('/auth/logout') ||
    req.url.includes('/tracking/public/');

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
        const alreadyRetried = req.context.get(RETRY_AFTER_REFRESH);
        if (error.status === 401 && !isPublicAuthEndpoint) {
          if (!alreadyRetried && authService.getRefreshToken()) {
            return authService.refreshAccessToken().pipe(
              switchMap((newToken) => {
                const retriedReq = req.clone({
                  setHeaders: {
                    Authorization: `Bearer ${newToken}`
                  },
                  context: req.context.set(RETRY_AFTER_REFRESH, true)
                });
                return next(retriedReq);
              }),
              catchError((refreshError) => {
                authService.logout();
                return throwError(() => refreshError);
              })
            );
          }
          authService.logout();
        } else if (error.status === 403) {
          toast.error('Accès refusé pour cette action.');
        }
      }
      return throwError(() => error);
    })
  );
};
