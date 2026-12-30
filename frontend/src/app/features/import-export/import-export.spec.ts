import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Selection } from '../../shared/directory/state';
import { ImportExport } from './import-export';
import { SpreadsheetApi, selectionExport } from './spreadsheet-api';

describe('Spreadsheet workflow', () => {
  it('downloads the selected template as a blob with the server filename', async () => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    const fixture = TestBed.createComponent(ImportExport);
    fixture.detectChanges();
    await fixture.whenStable();
    const screen: HTMLElement = fixture.nativeElement;
    const select = screen.querySelector<HTMLSelectElement>('#import-template-type')!;
    select.value = 'franchisees';
    select.dispatchEvent(new Event('change'));
    const button = [...screen.querySelectorAll('button')].find(
      (item) => item.textContent?.trim() === 'Download import template',
    )!;
    const http = TestBed.inject(HttpTestingController);
    const mime = 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet';
    const workbook = new Blob(['workbook'], { type: mime });
    const createUrl = spyOn(URL, 'createObjectURL').and.returnValue('blob:template');
    const click = spyOn(HTMLAnchorElement.prototype, 'click').and.callFake(function (
      this: HTMLAnchorElement,
    ) {
      expect(this.isConnected).toBeTrue();
      expect(this.download).toBe('franchisees-template.xlsx');
      expect(this.href).toBe('blob:template');
    });

    button.click();
    const request = http.expectOne({ method: 'GET', url: '/api/v1/exports/template/franchisees' });
    expect(request.request.responseType).toBe('blob');
    request.flush(workbook, {
      headers: {
        'Content-Type': mime,
        'Content-Disposition': 'attachment; filename="franchisees-template.xlsx"',
      },
    });
    expect(createUrl).toHaveBeenCalledWith(workbook);
    expect(click).toHaveBeenCalledTimes(1);
    fixture.detectChanges();

    button.click();
    http
      .expectOne('/api/v1/exports/template/franchisees')
      .flush(new Blob(['app shell'], { type: 'text/html' }));
    await fixture.whenStable();
    fixture.detectChanges();
    expect(click).toHaveBeenCalledTimes(1);
    expect(screen.querySelector('[role=alert]')?.textContent).toContain(
      'did not return an Excel file',
    );
    http.verify();
  });

  it('sends the chosen Excel header row without skipping it silently', async () => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    const fixture = TestBed.createComponent(ImportExport);
    const component = fixture.componentInstance;
    component.file.set(new File(['workbook'], 'leads.xlsx'));
    component.step.set(1);
    fixture.detectChanges();
    await fixture.whenStable();
    const headerRow = fixture.nativeElement.querySelector('#import-header-row') as HTMLInputElement;
    headerRow.value = '2';
    headerRow.dispatchEvent(new Event('input', { bubbles: true }));
    component.upload();
    const http = TestBed.inject(HttpTestingController);
    const request = http.expectOne({ method: 'POST', url: '/api/v1/imports' });
    expect(request.request.body.get('headerRow')).toBe('2');
    request.flush({ message: 'Mocked upload error' }, { status: 400, statusText: 'Bad Request' });
    http.verify();
  });

  it('exports explicit selections and keeps all-matching exclusions with the URL filters', () => {
    const selection = new Selection();
    selection.toggle(3, true);
    selection.toggle(7, true);
    selection.toggle(3, false);
    expect(selectionExport('students', { city: 'Mumbai' }, selection)).toEqual({
      type: 'students',
      mode: 'SELECTED',
      ids: [7],
    });
    selection.all([2, 7, 9]);
    selection.toggle(9, false);
    expect(selectionExport('students', { city: 'Mumbai' }, selection)).toEqual({
      type: 'students',
      mode: 'FILTERED',
      filters: { city: 'Mumbai' },
      excludeIds: [9],
    });
  });

  it('uploads, maps, previews and confirms using one import job', async () => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    const fixture = TestBed.createComponent(ImportExport);
    const component = fixture.componentInstance;
    const http = TestBed.inject(HttpTestingController);
    const save = spyOn(TestBed.inject(SpreadsheetApi), 'save');
    fixture.detectChanges();
    const element: HTMLElement = fixture.nativeElement;
    const button = (label: string) =>
      [...element.querySelectorAll('button')].find((item) => item.textContent!.trim() === label)!;
    const click = (label: string) => {
      expect(button(label).disabled).toBeFalse();
      button(label).click();
      fixture.detectChanges();
    };
    const picker = element.querySelector<HTMLInputElement>('input[type=file]')!;
    expect(picker.getBoundingClientRect().height).toBeGreaterThan(0);
    expect(picker.accept).toBe('.xlsx,.csv');
    expect(button('Choose record type').disabled).toBeTrue();
    const templateSelect = element.querySelector<HTMLSelectElement>('#import-template-type')!;
    expect([...templateSelect.options].map((option) => option.value)).toEqual([
      'students',
      'schools',
      'mentors',
      'centres',
      'franchisees',
    ]);
    const templateFile = new Blob(['mock template']);
    click('Download import template');
    http.expectOne({ method: 'GET', url: '/api/v1/exports/template/students' }).flush(templateFile);
    expect(save).toHaveBeenCalledWith(
      jasmine.objectContaining({ body: templateFile }),
      'students-template.xlsx',
    );
    const choose = (file: File) => {
      const transfer = new DataTransfer();
      transfer.items.add(file);
      picker.files = transfer.files;
      picker.dispatchEvent(new Event('change', { bubbles: true }));
      fixture.detectChanges();
    };
    choose(new File(['unsupported'], 'students.xls'));
    expect(element.querySelector('[role=alert]')?.textContent).toContain('.xlsx or .csv');
    expect(button('Choose record type').disabled).toBeTrue();
    choose(new File(['mock workbook'], 'students.xlsx'));
    expect(button('Choose record type').disabled).toBeFalse();
    const api = '/api/v1/imports';
    const progress = {
      id: 12,
      total: 1,
      processed: 0,
      created: 0,
      skipped: 0,
      errors: 0,
      counts: {},
    };
    const columns = {
      headers: ['First Name', 'School'],
      sampleRows: [['Riya', 'Greenwood']],
      targets: ['firstName', 'school'],
      required: ['firstName'],
      mapping: { firstName: 0, school: 1 },
      createMissing: false,
    };
    choose(new File(['First Name,School\nRiya,Greenwood'], 'students.csv', { type: 'text/csv' }));
    expect(element.textContent).toContain('Selected: students.csv');
    click('Choose record type');
    const types = [...element.querySelectorAll('.card:first-of-type select option')];
    expect(types.map((option) => (option as HTMLOptionElement).value)).toEqual([
      'students',
      'schools',
      'mentors',
      'centres',
      'franchisees',
    ]);
    click('Upload and map columns');
    const upload = http.expectOne({ url: api, method: 'POST' });
    expect(upload.request.body.get('type')).toBe('students');
    expect(upload.request.body.get('file').name).toBe('students.csv');
    upload.flush({ ...progress, status: 'UPLOADED' });
    http.expectOne(api + '/12/columns').flush(columns);
    expect(component.step()).toBe(2);

    component.mapColumn(0, '');
    expect(component.canMap()).toBeFalse();
    component.saveMapping();
    http.expectNone(api + '/12/mapping');
    component.mapColumn(0, 'firstName');
    component.createMissing = true;
    fixture.detectChanges();
    click('Save mapping');
    const mapping = http.expectOne({ url: api + '/12/mapping', method: 'PUT' });
    expect(mapping.request.body).toEqual({
      mapping: { school: 1, firstName: 0 },
      createMissing: true,
    });
    mapping.flush(columns);

    fixture.detectChanges();
    click('Validate rows');
    http
      .expectOne(api + '/12/validate')
      .flush({ ...progress, status: 'VALIDATED', counts: { WARNING: 1 } });
    http
      .expectOne((request) => request.url === api + '/12/preview')
      .flush({ content: [], page: 0, size: 25, totalElements: 1 });
    expect(component.step()).toBe(4);
    fixture.detectChanges();
    click('Review and confirm');
    click('Confirm import');
    http
      .expectOne({ url: api + '/12/commit', method: 'POST' })
      .flush({ ...progress, status: 'QUEUED' });
    fixture.detectChanges();
    expect(element.querySelector('[aria-label="Import progress"]')).not.toBeNull();
    await new Promise((resolve) => setTimeout(resolve, 10));
    http
      .expectOne({ url: api + '/12', method: 'GET' })
      .flush({ ...progress, status: 'COMPLETE', created: 1, processed: 1 });
    expect(component.step()).toBe(6);
    expect(component.terminal()).toBeTrue();
    expect(component.job()?.created).toBe(1);
    fixture.detectChanges();
    expect(element.textContent).toContain('Created: 1');
    click('Download error report');
    const workbook = new Blob(['mock workbook']);
    http.expectOne(api + '/12/error-report').flush(workbook);
    expect(save).toHaveBeenCalledWith(
      jasmine.objectContaining({ body: workbook }),
      'import-errors.xlsx',
    );
    fixture.detectChanges();
    click('Download Excel');
    const exported = http.expectOne({ url: '/api/v1/exports', method: 'POST' });
    expect(exported.request.body).toEqual({ type: 'students', mode: 'ALL' });
    exported.flush(workbook);
    http.verify();
  });
});
