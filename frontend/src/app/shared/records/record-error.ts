import { HttpErrorResponse } from '@angular/common/http';
import { FormGroup } from '@angular/forms';
import { ApiError } from '../../core/models/api';
import { Kind } from './forms';
export interface Warning {
  message: string;
  id?: number;
  conflict?: boolean;
  links?: Partial<Record<'schools' | 'centres', string>>;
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
    if (safe(body.code || body.error).includes('CONCURRENT') || /changed by another/i.test(message))
      return {
        conflict: true,
        message: 'Someone else changed this record. Reload to see the latest.',
      };
    const id =
      Number(
        body.existingRecordId ?? errors.find((e) => e.field === 'existingRecordId')?.message,
      ) || undefined;
    const city = form.get('city')?.value?.trim();
    return {
      id,
      message: kind === 'Franchisee' && message ? message : duplicateMessage(kind, city),
    };
  }
  const legacy = Array.isArray(body.details)
    ? body.details.map((field) => ({ field, message: message || 'Check this field.' }))
    : [];
  const links: Warning['links'] = {};
  for (const entry of [...errors, ...legacy]) {
    if (typeof entry?.field !== 'string') continue;
    if (entry.field.startsWith('schoolIds'))
      links.schools = safe(entry.message) || 'Check the selected schools.';
    if (/^(centreIds|centres|joinedOn|primary|leftOn)/.test(entry.field))
      links.centres = safe(entry.message) || 'Check the selected centres.';
    const c = form.get(entry.field);
    c?.setErrors({ ...c.errors, server: safe(entry.message) || 'Check this field.' });
    c?.markAsTouched();
  }
  return { links, message: message || 'Could not complete the request. Please try again.' };
}

export function duplicateMessage(kind: Kind, city?: string) {
  if (kind === 'Franchisee')
    return 'A franchisee with this name and city or franchise code already exists.';
  const person = kind === 'Student' || kind === 'Mentor';
  return (
    'A ' +
    kind.toLowerCase() +
    (person
      ? ' with this email already exists'
      : ' with this name already exists' + (city ? ' in ' + city : '')) +
    '.'
  );
}
