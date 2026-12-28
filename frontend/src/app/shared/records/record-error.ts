import { HttpErrorResponse } from '@angular/common/http';
import { FormGroup } from '@angular/forms';
import { ApiError } from '../../core/models/api';
import { Kind } from './forms';
export interface Warning {
  message: string;
  id?: number;
}
function safe(value: unknown) {
  return typeof value === 'string' && !/^\s*[<{\[]/.test(value) ? value : '';
}
export function recordError(err: HttpErrorResponse, form: FormGroup, kind: Kind): Warning {
  const body: Partial<ApiError> & {
    error?: string;
    details?: string[];
    existingRecordId?: number;
  } = err.error ?? {};
  const message = safe(body.message);
  if (err.status === 403) return { message: 'You do not have permission' };
  if (err.status >= 500)
    return { message: 'The server could not complete your request. Please try again.' };
  if (err.status === 401) return { message: 'Please sign in again.' };
  const errors = Array.isArray(body.fieldErrors) ? body.fieldErrors : [];
  if (err.status === 409) {
    if ((body.code || body.error || '').includes('CONCURRENT'))
      return { message: 'Someone else changed this record. Reload and try again.' };
    const id =
      Number(
        body.existingRecordId ?? errors.find((e) => e.field === 'existingRecordId')?.message,
      ) || undefined;
    const city = form.get('city')?.value?.trim();
    return {
      id,
      message:
        kind === 'Student'
          ? 'A student with this email already exists.'
          : city
            ? 'A school with this name already exists in ' + city + '.'
            : message || 'A school with this name already exists.',
    };
  }
  const legacy = Array.isArray(body.details)
    ? body.details.map((field) => ({ field, message: message || 'Check this field.' }))
    : [];
  for (const entry of [...errors, ...legacy]) {
    if (typeof entry?.field !== 'string') continue;
    const c = form.get(entry.field);
    c?.setErrors({ ...c.errors, server: safe(entry.message) || 'Check this field.' });
    c?.markAsTouched();
  }
  return { message: message || 'Could not complete the request. Please try again.' };
}
