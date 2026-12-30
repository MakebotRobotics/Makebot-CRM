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
    if (!body) return;
    const filename =
      /filename="?([\w.-]+)"?/i.exec(headers.get('Content-Disposition') ?? '')?.[1] ?? fallback;
    const url = URL.createObjectURL(body);
    const link = document.createElement('a');
    link.href = url;
    link.download = filename;
    link.click();
    setTimeout(() => URL.revokeObjectURL(url), 1000);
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
  return friendlyError(error);
}
