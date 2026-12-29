import { franchiseeForm, centreForm, payload } from '../../shared/records/forms';
import { Selection, readState, params } from '../../shared/directory/state';
describe('Standalone directory', () => {
  it('validates franchise identity, dates and tax identifier lengths', () => {
    const form = franchiseeForm();
    expect(form.invalid).toBeTrue();
    form.patchValue({
      name: 'West Robotics',
      agreementStartDate: '2026-02-01',
      agreementEndDate: '2026-01-01',
      pan: 'short',
    });
    expect(form.hasError('dates')).toBeTrue();
    expect(form.controls.pan.invalid).toBeTrue();
    form.patchValue({ agreementEndDate: '2026-02-01', pan: 'ABCDE1234F' });
    expect(form.valid).toBeTrue();
    const centre = centreForm();
    centre.patchValue({ franchiseeId: 17 });
    expect(payload(centre)['franchiseeId']).toBe(17);
  });
  it('keeps franchisee and centre filters on the right tabs', () => {
    const query = {
      territory: 'West',
      franchiseTier: 'MASTER',
      franchiseeId: '7',
      page: '2',
      sort: 'city,desc',
    };
    const franchisees = readState('franchisees', query, false);
    expect(franchisees.filters).toEqual({ territory: 'West', franchiseTier: 'MASTER' });
    expect(params(franchisees)).toEqual(
      jasmine.objectContaining({ page: 2, size: 25, sort: 'city,desc' }),
    );
    expect(readState('centres', query, false).filters).toEqual({ franchiseeId: '7' });
    expect(readState('franchisees', { franchiseTier: 'unknown' }, false).filters).toEqual({});
    const s = new Selection();
    s.all([1, 4, 9]);
    s.toggle(4, false);
    expect([1, 4, 9].filter((id) => s.has(id))).toEqual([1, 9]);
  });
});
