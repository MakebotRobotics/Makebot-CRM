import { Kind, Row } from '../../shared/directory/state';
import { InfoField, RelatedRecord } from '../../shared/profile/components';

export const profileTypes = {
  student: 'students',
  school: 'schools',
  mentor: 'mentors',
  centre: 'centres',
  franchisee: 'franchisees',
} as const;

export function profileType(value: string | null | undefined): Kind | undefined {
  if (!value) return undefined;
  return (
    Object.values(profileTypes).find((type) => type === value) ??
    Object.entries(profileTypes).find(([alias]) => alias === value)?.[1]
  );
}

export const labels: Record<Kind, string> = {
  students: 'Student',
  schools: 'School',
  mentors: 'Mentor',
  centres: 'Centre',
  franchisees: 'Franchisee',
};

export interface ProfileRecord extends Omit<Row, 'school' | 'centres'> {
  version: number;
  school?: { id: number; name: string } | null;
  schools?: RelatedRecord[];
  centres?: (RelatedRecord | (Omit<RelatedRecord, 'id'> & { centreId: number }))[];
  franchiseeId?: number | null;
  gradeClass?: string | null;
}

export interface ContactPerson {
  id: number;
  name: string;
  designation: string | null;
  email: string | null;
  phone: string | null;
  primary: boolean;
}

export const relatedTypes: Partial<Record<string, Kind>> = {
  students: 'students',
  mentors: 'mentors',
  'operated-centres': 'centres',
};

const contact = {
  email: 'Email',
  phone: 'Phone',
  address: 'Address',
  city: 'City',
  state: 'State',
};
const notes = { notes: 'Notes' };
const fields: Record<Kind, Record<string, string>> = {
  students: {
    dateOfBirth: 'Date of birth',
    gender: 'Gender',
    gradeClass: 'Grade / class',
    ...contact,
    ...notes,
  },
  schools: { board: 'Board', ...contact, pinCode: 'PIN code', website: 'Website', ...notes },
  mentors: {
    designation: 'Designation',
    specialisation: 'Specialisation',
    experienceYears: 'Experience (years)',
    email: 'Email',
    phone: 'Phone',
    city: 'City',
    ...notes,
  },
  centres: { centreType: 'Centre type', ...contact, managerName: 'Manager name', ...notes },
  franchisees: {
    legalEntityName: 'Legal entity name',
    ownerName: 'Owner',
    franchiseCode: 'Franchise code',
    territory: 'Territory',
    franchiseTier: 'Tier',
    ...contact,
    pinCode: 'PIN code',
    gstin: 'GSTIN',
    pan: 'PAN',
    onboardingDate: 'Onboarding date',
    agreementStartDate: 'Agreement start',
    agreementEndDate: 'Agreement end',
    ...notes,
  },
};
export const parentFields = { parentName: 'Name', parentEmail: 'Email', parentPhone: 'Phone' };

export function info(record: ProfileRecord, keys: Record<string, string>): InfoField[] {
  return Object.entries(keys).map(([key, label]) => {
    const raw: unknown = Reflect.get(record, key);
    const value = typeof raw === 'string' || typeof raw === 'number' ? raw : null;
    const href =
      key === 'website' &&
      typeof value === 'string' &&
      /^https?:\/\//i.test(value) &&
      URL.canParse(value)
        ? value
        : undefined;
    return { label, value, href };
  });
}

export function details(type: Kind, record: ProfileRecord): InfoField[] {
  const items = info(record, fields[type]);
  const dob = items.find((item) => item.label === 'Date of birth')?.value;
  if (typeof dob === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(dob)) {
    const now = new Date();
    const [year, month, day] = dob.split('-').map(Number);
    const beforeBirthday =
      now.getMonth() + 1 < month || (now.getMonth() + 1 === month && now.getDate() < day);
    items.splice(1, 0, {
      label: 'Age',
      value: Math.max(0, now.getFullYear() - year - Number(beforeBirthday)),
    });
  }
  return items;
}
