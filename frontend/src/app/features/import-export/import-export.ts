import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { TitleCasePipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatPaginatorModule } from '@angular/material/paginator';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import {
  EMPTY,
  Observable,
  Subject,
  catchError,
  exhaustMap,
  finalize,
  switchMap,
  takeWhile,
  timer,
} from 'rxjs';
import { EmptyState, PageHeader } from '../../shared/components';
import { Kind, types } from '../../shared/directory/state';
import { friendlyError } from '../../core/models/api';
import { SpreadsheetApi } from './spreadsheet-api';

interface Progress {
  id: number;
  status: 'UPLOADED' | 'MAPPED' | 'VALIDATED' | 'QUEUED' | 'RUNNING' | 'COMPLETE' | 'FAILED';
  total: number;
  processed: number;
  created: number;
  skipped: number;
  errors: number;
  counts: Record<string, number>;
}
interface Columns {
  headers: string[];
  sampleRows: string[][];
  targets: string[];
  required: string[];
  mapping: Record<string, number>;
  createMissing: boolean;
}
interface Preview {
  content: { rowNumber: number; cells: string[]; status: string; messages: string[] }[];
  totalElements: number;
  page: number;
  size: number;
}

const api = '/api/v1/imports';

@Component({
  imports: [
    FormsModule,
    TitleCasePipe,
    PageHeader,
    EmptyState,
    MatButtonModule,
    MatProgressBarModule,
    MatPaginatorModule,
  ],
  templateUrl: './import-export.html',
  styleUrl: './import-export.scss',
})
export class ImportExport {
  private readonly http = inject(HttpClient);
  private readonly spreadsheets = inject(SpreadsheetApi);
  private readonly destroy = inject(DestroyRef);
  private readonly pages = new Subject<{ page: number; size: number }>();
  private readonly poll = new Subject<number>();
  readonly steps = [
    'Upload',
    'Choose type',
    'Map columns',
    'Validate',
    'Preview',
    'Confirm',
    'Result',
  ];
  readonly types = types;
  readonly step = signal(0);
  readonly busy = signal(false);
  readonly exportBusy = signal(false);
  readonly error = signal('');
  readonly exportError = signal('');
  readonly previewError = signal('');
  readonly previewLoading = signal(false);
  readonly pollError = signal('');
  readonly file = signal<File | null>(null);
  readonly excelFile = computed(() => /\.xlsx$/i.test(this.file()?.name ?? ''));
  headerRow: number | null = 1;
  readonly job = signal<Progress | null>(null);
  readonly columns = signal<Columns | null>(null);
  readonly preview = signal<Preview | null>(null);
  readonly mapping = signal<Record<string, number>>({});
  readonly percent = computed(() => {
    const job = this.job();
    return job?.total ? Math.round((job.processed / job.total) * 100) : 0;
  });
  readonly terminal = computed(() => ['COMPLETE', 'FAILED'].includes(this.job()?.status ?? ''));
  readonly canMap = computed(() =>
    this.columns()?.required.every((field) => this.mapping()[field] !== undefined),
  );
  readonly rowStatuses = ['VALID', 'WARNING', 'ERROR', 'DUPLICATE'];
  createMissing = false;
  filter = '';
  type: Kind = 'students';
  exportType: Kind = 'students';
  exportMode: 'ALL' | 'FILTERED' = 'ALL';
  exportQuery = '';
  exportCity = '';
  exportStatus = 'ACTIVE';

  constructor() {
    this.pages
      .pipe(
        switchMap(({ page, size }) => {
          this.previewLoading.set(true);
          this.previewError.set('');
          return this.http
            .get<Preview>(this.path('/preview'), { params: { page, size, status: this.filter } })
            .pipe(
              catchError((error) => {
                this.previewError.set(friendlyError(error));
                return EMPTY;
              }),
              finalize(() => this.previewLoading.set(false)),
            );
        }),
        takeUntilDestroyed(this.destroy),
      )
      .subscribe((preview) => this.preview.set(preview));

    this.poll
      .pipe(
        switchMap((id) =>
          timer(0, 1000).pipe(
            exhaustMap(() => this.http.get<Progress>(api + '/' + id)),
            takeWhile((job) => !['COMPLETE', 'FAILED'].includes(job.status), true),
            catchError((error) => {
              this.pollError.set(friendlyError(error));
              return EMPTY;
            }),
          ),
        ),
        takeUntilDestroyed(this.destroy),
      )
      .subscribe((job) => this.job.set(job));
  }

  choose(event: Event) {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0] ?? null;
    this.error.set('');
    this.file.set(null);
    this.headerRow = 1;
    if (!file) return;
    if (!/\.(xlsx|csv)$/i.test(file.name) || !file.size || file.size > 10 * 1024 * 1024) {
      this.error.set('Choose a nonempty .xlsx or .csv file of at most 10 MB.');
      input.value = '';
      return;
    }
    this.file.set(file);
  }

  upload() {
    const file = this.file();
    if (!file || (this.excelFile() && !this.validHeaderRow())) return;
    const data = new FormData();
    data.append('file', file);
    data.append('type', this.type);
    if (this.excelFile()) data.append('headerRow', String(this.headerRow));
    this.run(
      this.http.post<Progress>(api, data).pipe(
        switchMap((job) => {
          this.job.set(job);
          return this.http.get<Columns>(this.path('/columns'));
        }),
      ),
      (columns) => {
        this.columns.set(columns);
        this.mapping.set(columns.mapping);
        this.createMissing = columns.createMissing;
        this.step.set(2);
      },
    );
  }

  validHeaderRow() {
    return (
      this.headerRow !== null &&
      Number.isInteger(this.headerRow) &&
      this.headerRow >= 1 &&
      this.headerRow <= 100
    );
  }

  target(column: number): string {
    return Object.entries(this.mapping()).find(([, mapped]) => mapped === column)?.[0] ?? '';
  }

  mapColumn(column: number, field: string) {
    const current = { ...this.mapping() };
    const previous = this.target(column);
    if (previous) delete current[previous];
    if (field) current[field] = column;
    this.mapping.set(current);
  }

  saveMapping() {
    if (!this.canMap()) return;
    this.run(
      this.http.put<Columns>(this.path('/mapping'), {
        mapping: this.mapping(),
        createMissing: this.createMissing,
      }),
      () => this.step.set(3),
    );
  }

  validateRows() {
    this.run(this.http.post<Progress>(this.path('/validate'), {}), (job) => {
      this.job.set(job);
      this.preview.set(null);
      this.filter = '';
      this.step.set(4);
      this.page(0, 25);
    });
  }

  page(page: number, size: number) {
    this.pages.next({ page, size });
  }

  commit() {
    this.run(this.http.post<Progress>(this.path('/commit'), {}), (job) => {
      this.job.set(job);
      this.step.set(6);
      if (!this.terminal()) this.resume();
    });
  }

  resume() {
    this.pollError.set('');
    const job = this.job();
    if (job) this.poll.next(job.id);
  }

  errorReport() {
    this.download(this.spreadsheets.get(this.path('/error-report'), 'import-errors.xlsx'));
  }

  template() {
    this.download(
      this.spreadsheets.get('/api/v1/exports/template/' + this.type, this.type + '-template.xlsx'),
      this.error,
    );
  }

  downloadExport() {
    const filters = {
      q: this.exportQuery.trim(),
      city: this.exportCity.trim(),
      status: this.exportStatus,
    };
    this.download(
      this.spreadsheets.export({
        type: this.exportType,
        mode: this.exportMode,
        ...(this.exportMode === 'FILTERED' ? { filters } : {}),
      }),
    );
  }

  restart() {
    this.step.set(0);
    this.file.set(null);
    this.job.set(null);
    this.preview.set(null);
    this.error.set('');
  }

  private path(suffix: string) {
    return api + '/' + this.job()?.id + suffix;
  }

  private run<T>(request: Observable<T>, done: (value: T) => void) {
    if (this.busy()) return;
    this.busy.set(true);
    this.error.set('');
    request
      .pipe(
        takeUntilDestroyed(this.destroy),
        finalize(() => this.busy.set(false)),
      )
      .subscribe({ next: done, error: (error) => this.error.set(friendlyError(error)) });
  }

  private download(request: Observable<unknown>, errorState = this.exportError) {
    if (this.exportBusy()) return;
    this.exportBusy.set(true);
    errorState.set('');
    request
      .pipe(
        takeUntilDestroyed(this.destroy),
        finalize(() => this.exportBusy.set(false)),
      )
      .subscribe({ error: (error) => errorState.set(error.message) });
  }
}
