import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpErrorResponse, HttpResponse } from '@angular/common/http';
import { Observable, catchError, from, mergeMap, throwError } from 'rxjs';
import { Kind, Filters, Selection } from '../../shared/directory/state';
import { friendlyError } from '../../core/models/api';

export interface ExportRequest {
  type: Kind;
  mode: 'ALL' | 'FILTERED' | 'SELECTED';
  filters?: Filters;
  ids?: number[];
  excludeIds?: number[];
  columns?: string[];
}

export function selectionExport(type: Kind, filters: Filters, selection: Selection): ExportRequest {
  return selection.matching()
    ? { type, mode: 'FILTERED', filters, excludeIds: [...selection.exclusions()] }
    : { type, mode: 'SELECTED', ids: selection.selectedIds() };
}

@Injectable({ providedIn: 'root' })
export class SpreadsheetApi {
  private readonly http = inject(HttpClient);

  export(request: ExportRequest) {
    return this.download(
      this.http.post('/api/v1/exports', request, {
        observe: 'response',
        responseType: 'blob',
      }),
      request.type + '.xlsx',
    );
  }

  get(path: string, filename: string) {
    return this.download(
      this.http.get(path, { observe: 'response', responseType: 'blob' }),
      filename,
    );
  }

  save({ body, headers }: HttpResponse<Blob>, fallback: string) {
    if (!body?.size) throw new Error('The server returned an empty spreadsheet. Try again.');
    const contentType = (headers.get('Content-Type') || body.type).split(';')[0].trim();
    if (
      contentType &&
      contentType !== 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet' &&
      contentType !== 'application/octet-stream'
    ) {
      throw new Error(
        'The server did not return an Excel file. Make sure the updated backend is running.',
      );
    }
    const filename =
      /filename="?([\w.-]+)"?/i.exec(headers.get('Content-Disposition') ?? '')?.[1] ?? fallback;
    const url = URL.createObjectURL(body);
    const link = document.createElement('a');
    link.href = url;
    link.download = filename;
    link.hidden = true;
    document.body.appendChild(link);
    try {
      link.click();
    } finally {
      link.remove();
      setTimeout(() => URL.revokeObjectURL(url), 1000);
    }
  }

  private download(request: Observable<HttpResponse<Blob>>, fallback: string) {
    return request.pipe(
      mergeMap((response) => {
        this.save(response, fallback);
        return [undefined];
      }),
      catchError((error) =>
        from(downloadError(error)).pipe(
          mergeMap((message) => throwError(() => new Error(message))),
        ),
      ),
    );
  }
}

async function downloadError(error: unknown) {
  if (error instanceof HttpErrorResponse && error.error instanceof Blob) {
    try {
      const result: unknown = JSON.parse(await error.error.text());
      if (
        result &&
        typeof result === 'object' &&
        'message' in result &&
        typeof result.message === 'string'
      ) {
        return result.message;
      }
    } catch {
      /* A non-JSON response gets the standard message. */
    }
  }
  if (error instanceof HttpErrorResponse) {
    if (error.status === 401)
      return 'Your session expired. Sign in again to download the spreadsheet.';
    if (error.status === 403) return 'You do not have permission to download spreadsheets.';
    if (error.status === 404)
      return 'Spreadsheet download is not available. Make sure the updated backend is running.';
  }
  if (error instanceof Error && !(error instanceof HttpErrorResponse)) return error.message;
  return friendlyError(error);
}
