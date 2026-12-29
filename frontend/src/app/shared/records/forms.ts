import { FormControl, FormGroup, ValidatorFn, Validators } from '@angular/forms';
export interface School {
  id: number;
  name: string;
  city: string | null;
}
export type Kind = 'School' | 'Student' | 'Mentor' | 'Centre' | 'Franchisee';
export const genders = ['MALE', 'FEMALE', 'OTHER', 'PREFER_NOT_TO_SAY'] as const;
export const franchiseTiers = ['STANDARD', 'MASTER', 'FOFO', 'FOCO'] as const;
const today = () => {
  const d = new Date();
  return new Date(d.getTime() - d.getTimezoneOffset() * 60000).toISOString().slice(0, 10);
};
const past: ValidatorFn = (c) =>
  !c.value ||
  (c.value <= today() &&
    /^\d{4}-\d\d-\d\d$/.test(c.value) &&
    !isNaN(Date.parse(c.value)) &&
    new Date(c.value).toISOString().startsWith(c.value))
    ? null
    : { date: true };
const website: ValidatorFn = (c) =>
  !c.value || (/^https?:\/\/[^\s/]+/i.test(c.value) && !/\s/.test(c.value) && URL.canParse(c.value))
    ? null
    : { url: true };
const required = [Validators.required, Validators.pattern(/\S/)];
const field = (max: number, ...rules: ValidatorFn[]) =>
  new FormControl('', { nonNullable: true, validators: [Validators.maxLength(max), ...rules] });
function contact() {
  return {
    email: field(255, Validators.email),
    phone: field(30),
    address: field(500),
    city: field(100),
    state: field(100),
    notes: field(2000),
  };
}
export function schoolForm() {
  return new FormGroup({
    name: field(255, ...required),
    board: field(100),
    ...contact(),
    pinCode: field(6, Validators.pattern(/^\d{6}$/)),
    website: field(255, website),
  });
}
export function studentForm() {
  return new FormGroup({
    firstName: field(100, ...required),
    lastName: field(100),
    ...contact(),
    dateOfBirth: field(10, past),
    gender: new FormControl<(typeof genders)[number] | null>(null),
    gradeClass: field(30),
    parentName: field(150),
    parentEmail: field(255, Validators.email),
    parentPhone: field(30),
    schoolId: new FormControl<number | null>(null),
  });
}
export function mentorForm() {
  return new FormGroup({
    firstName: field(100, ...required),
    lastName: field(100),
    email: field(255, ...required, Validators.email),
    phone: field(30),
    designation: field(100),
    specialisation: field(150),
    experienceYears: new FormControl<number | null>(null, [Validators.min(0)]),
    city: field(100),
    notes: field(2000),
  });
}
export function centreForm() {
  return new FormGroup({
    name: field(255, ...required),
    centreType: field(100),
    ...contact(),
    managerName: field(150),
    franchiseeId: new FormControl<number | null>(null),
    pinCode: field(6, Validators.pattern(/^\d{6}$/)),
  });
}
const agreementDates: ValidatorFn = (group) => {
  const start = group.get('agreementStartDate')?.value;
  const end = group.get('agreementEndDate')?.value;
  return start && end && end < start ? { dates: true } : null;
};

export function franchiseeForm() {
  return new FormGroup(
    {
      name: field(255, ...required),
      ...contact(),
      pinCode: field(6, Validators.pattern(/^\d{6}$/)),
      legalEntityName: field(255),
      ownerName: field(150),
      franchiseCode: field(50),
      territory: field(150),
      gstin: field(15, Validators.minLength(15)),
      pan: field(10, Validators.minLength(10)),
      onboardingDate: field(10),
      agreementStartDate: field(10),
      agreementEndDate: field(10),
      franchiseTier: new FormControl<(typeof franchiseTiers)[number] | null>(null),
    },
    { validators: agreementDates },
  );
}
export const factories = {
  School: schoolForm,
  Student: studentForm,
  Mentor: mentorForm,
  Centre: centreForm,
  Franchisee: franchiseeForm,
};
type Key =
  | keyof ReturnType<typeof mentorForm>['controls']
  | keyof ReturnType<typeof centreForm>['controls']
  | keyof ReturnType<typeof schoolForm>['controls']
  | keyof ReturnType<typeof studentForm>['controls']
  | keyof ReturnType<typeof franchiseeForm>['controls'];
export const labels: Record<Key, string> = {
  name: 'School name',
  board: 'Board',
  centreType: 'Centre type',
  managerName: 'Manager name',
  experienceYears: 'Experience (years)',
  designation: 'Designation',
  specialisation: 'Specialisation',
  email: 'Email',
  phone: 'Phone',
  address: 'Address',
  city: 'City',
  state: 'State',
  pinCode: 'PIN code',
  website: 'Website',
  notes: 'Notes',
  firstName: 'First name',
  lastName: 'Last name',
  dateOfBirth: 'Date of birth',
  gender: 'Gender',
  gradeClass: 'Grade / class',
  parentName: 'Parent name',
  parentEmail: 'Parent email',
  parentPhone: 'Parent phone',
  schoolId: 'School',
  franchiseeId: 'Franchisee',
  legalEntityName: 'Legal entity name',
  ownerName: 'Owner name',
  franchiseCode: 'Franchise code',
  territory: 'Territory',
  gstin: 'GSTIN',
  pan: 'PAN',
  onboardingDate: 'Onboarding date',
  agreementStartDate: 'Agreement start date',
  agreementEndDate: 'Agreement end date',
  franchiseTier: 'Franchise tier',
};
export const fields: Record<Kind, Key[]> = {
  Mentor: [
    'firstName',
    'lastName',
    'email',
    'phone',
    'designation',
    'specialisation',
    'experienceYears',
    'city',
    'notes',
  ],
  Centre: [
    'name',
    'centreType',
    'email',
    'phone',
    'address',
    'city',
    'state',
    'pinCode',
    'managerName',
    'franchiseeId',
    'notes',
  ],
  Franchisee: [
    'name',
    'legalEntityName',
    'ownerName',
    'franchiseCode',
    'territory',
    'franchiseTier',
    'email',
    'phone',
    'address',
    'city',
    'state',
    'pinCode',
    'gstin',
    'pan',
    'onboardingDate',
    'agreementStartDate',
    'agreementEndDate',
    'notes',
  ],
  School: [
    'name',
    'board',
    'email',
    'phone',
    'address',
    'city',
    'state',
    'pinCode',
    'website',
    'notes',
  ],
  Student: [
    'firstName',
    'lastName',
    'email',
    'phone',
    'dateOfBirth',
    'gender',
    'gradeClass',
    'parentName',
    'parentEmail',
    'parentPhone',
    'schoolId',
    'address',
    'city',
    'state',
    'notes',
  ],
};
export function payload(form: FormGroup) {
  return Object.fromEntries(
    Object.entries(form.getRawValue()).map(([key, value]) => [
      key,
      typeof value === 'string' ? value.trim() || null : value,
    ]),
  );
}
