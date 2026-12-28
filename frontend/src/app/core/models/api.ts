import { HttpErrorResponse } from '@angular/common/http';
import { FormGroup } from '@angular/forms';

export type Role = 'ADMIN' | 'STAFF' | 'VIEWER';
export interface User {
  id: number;
  email: string;
  fullName: string;
  role: Role;
  enabled: boolean;
}
export interface Session {
  accessToken: string;
  user: User;
}
export interface ApiError {
  timestamp: string;
  status: number;
  code: string;
  message: string;
  path: string;
  fieldErrors: { field: string; message: string }[];
}
export function friendlyError(error: unknown, form?: FormGroup): string {
  if (!(error instanceof HttpErrorResponse)) return 'Something went wrong. Please try again.';
  const body: Partial<ApiError> | null = error.error;
  if (Array.isArray(body?.fieldErrors))
    for (const item of body.fieldErrors) {
      const control = form?.get(item.field);
      control?.setErrors({ ...control.errors, server: item.message });
      control?.markAsTouched();
    }
  return (
    body?.message ||
    (error.status === 0
      ? 'Cannot reach the server. Check your connection.'
      : 'The request failed. Please try again.')
  );
}
