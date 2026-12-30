import { Component, computed, inject, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { RouterLink } from '@angular/router';
import { DecimalPipe, TitleCasePipe } from '@angular/common';
import { MatButtonModule } from '@angular/material/button';
import { Dashboard as ContactOverview } from './dashboard';
import { AuthService } from '../../core/auth/auth.service';
import { friendlyError } from '../../core/models/api';

interface Lead {
  id: number;
  name: string;
  type: string;
  age: number;
  stage: string;
  priority: string;
  source: string;
  owner: string;
  city: string;
  state: string;
  followup: string;
  updated: string;
}
const dimensions = ['owner', 'source', 'stage', 'priority', 'city', 'state', 'type'] as const;
type Dimension = (typeof dimensions)[number];
const stages = ['NEW_INQUIRY', 'CONTACTED', 'DEMO_SCHEDULED', 'PROPOSAL_SENT'];
const open = (r: Lead) => stages.includes(r.stage);
const won = (r: Lead) => r.stage === 'ENROLLED_PARTNERED';
const percent = (n: number, d: number) => (d ? Math.round((1000 * n) / d) / 10 : 0);
const tally = (rows: Lead[], key: keyof Lead, value: string) =>
  rows.filter((r) => r[key] === value).length;

@Component({
  imports: [RouterLink, DecimalPipe, TitleCasePipe, MatButtonModule, ContactOverview],
  templateUrl: './leads-dashboard.html',
  styleUrl: './leads-dashboard.scss',
})
export class LeadsDashboard {
  readonly auth = inject(AuthService);
  private http = inject(HttpClient);
  readonly records = signal<Lead[]>([]);
  readonly loading = signal(true);
  readonly error = signal('');
  readonly overview = signal(false);
  readonly days = signal(90);
  readonly filters = signal<Partial<Record<Dimension, string>>>({});
  readonly more = signal(false);
  readonly rate = signal(false);
  readonly selection = signal<Lead | null>(null);
  readonly focus = signal<{ label: string; test: (r: Lead) => boolean } | null>(null);
  readonly tab = signal('Overdue');
  readonly limit = signal(10);
  readonly stages = stages;
  readonly priorityColors: Record<string, string> = {
    HIGH: '#ce5759',
    MEDIUM: '#d89526',
    LOW: '#6188bf',
    UNSPECIFIED: '#a4afbc',
  };
  readonly stageColors = ['#487ed2', '#5594bc', '#299caa', '#078776'];
  readonly taskNames = ['Overdue', 'Due today', 'Upcoming', 'No next task'];
  readonly taskColors = ['#ce5759', '#e3a43f', '#0c9281', '#aebed1'];
  readonly tabs = ['Overdue', 'No next task', 'Unassigned', 'Recently updated', 'All matches'];
  readonly dimensions = dimensions;
  readonly choices = computed(() =>
    Object.fromEntries(
      dimensions.map((k) => [
        k,
        [
          ...new Set(
            this.records()
              .filter((r) => r.age < this.days())
              .map((r) => r[k]),
          ),
        ].sort(),
      ]),
    ),
  );
  readonly scoped = computed(() =>
    this.records().filter(
      (r) =>
        Object.entries(this.filters()).every(([k, v]) => r[k as Dimension] === v) &&
        (!this.focus() || this.focus()!.test(r)),
    ),
  );
  readonly rows = computed(() => this.scoped().filter((r) => r.age < this.days()));
  readonly active = computed(() => this.rows().filter(open));
  readonly wins = computed(() => this.rows().filter(won).length);
  readonly winRate = computed(() =>
    this.rows().length ? percent(this.wins(), this.rows().length) + '%' : '—',
  );
  readonly overdue = computed(() => this.active().filter((r) => r.followup === 'Overdue').length);
  readonly pipeline = computed(() =>
    stages.map((name, i) => ({
      name,
      n: tally(this.active(), 'stage', name),
      color: this.stageColors[i],
    })),
  );
  readonly priorities = computed(() =>
    Object.entries(this.priorityColors)
      .map(([name, color]) => ({ name, color, n: tally(this.active(), 'priority', name) }))
      .filter((x) => x.name !== 'UNSPECIFIED' || x.n),
  );
  readonly ring = computed(() => {
    let start = 0;
    const parts = this.priorities().map((x) => {
      const end = start + (100 * x.n) / (this.active().length || 1);
      const part = x.color + ' ' + start + '% ' + end + '%';
      start = end;
      return part;
    });
    return this.active().length ? 'conic-gradient(' + parts.join(',') + ')' : '#e8edf1';
  });
  readonly sources = computed(() =>
    [...new Set(this.rows().map((r) => r.source))]
      .map((name) => {
        const rows = this.rows().filter((r) => r.source === name);
        return { name, n: rows.length, rate: percent(rows.filter(won).length, rows.length) };
      })
      .sort((a, b) => (this.rate() ? b.rate - a.rate : b.n - a.n)),
  );
  readonly ages = computed(() =>
    [
      [0, 7],
      [8, 14],
      [15, 30],
      [31, Infinity],
    ].map(([lo, hi]) => {
      const rows = this.active().filter((r) => r.age >= lo && r.age <= hi);
      return {
        label: hi === Infinity ? '31+ days' : lo + '–' + hi + ' days',
        lo,
        hi,
        n: rows.length,
        counts: stages.map((s) => tally(rows, 'stage', s)),
      };
    }),
  );
  readonly owners = computed(() =>
    [...new Set(this.active().map((r) => r.owner))]
      .map((name) => {
        const rows = this.active().filter((r) => r.owner === name);
        return {
          name,
          n: rows.length,
          counts: this.taskNames.map((s) => tally(rows, 'followup', s)),
        };
      })
      .sort((a, b) => b.n - a.n),
  );
  readonly volume = computed(() => {
    const days = this.days(),
      bins = Math.ceil(days / 7);
    return Array.from({ length: bins }, (_, i) => {
      const hi = days - i * 7,
        lo = Math.max(0, hi - 7);
      const total = (offset: number) =>
        this.scoped().filter((r) => r.age >= lo + offset && r.age < hi + offset).length;
      const date = new Date();
      date.setUTCDate(date.getUTCDate() - (hi - 1));
      return {
        lo,
        hi,
        label: date.toLocaleDateString('en-GB', {
          day: 'numeric',
          month: 'short',
          timeZone: 'UTC',
        }),
        n: total(0),
        previous: total(days),
      };
    });
  });
  readonly peak = computed(() => Math.max(1, ...this.volume().flatMap((x) => [x.n, x.previous])));
  readonly trend = computed(() =>
    this.volume()
      .map(
        (v, i) =>
          ((i + 0.5) * 100) / this.volume().length + ',' + (100 - (100 * v.previous) / this.peak()),
      )
      .join(' '),
  );
  readonly attention = computed(() =>
    this.rows().filter((r) =>
      this.tab() === 'Unassigned'
        ? r.owner === 'Unassigned'
        : this.taskNames.includes(this.tab())
          ? open(r) && r.followup === this.tab()
          : true,
    ),
  );
  readonly percent = percent;
  readonly max = (rows: { n: number }[]) => Math.max(1, ...rows.map((x) => x.n));
  constructor() {
    this.load();
  }
  load() {
    this.loading.set(true);
    this.error.set('');
    this.http.get<Lead[]>('/api/v1/dashboard/leads').subscribe({
      next: (rows) => {
        this.records.set(rows);
        this.loading.set(false);
      },
      error: (e) => {
        this.error.set(friendlyError(e));
        this.loading.set(false);
      },
    });
  }
  label(value: string) {
    return value.replaceAll('_', ' ').toLowerCase();
  }
  filter(key: Dimension, value: string) {
    this.filters.update((old) => {
      const next = { ...old };
      if (value) next[key] = value;
      else delete next[key];
      return next;
    });
    this.limit.set(10);
  }
  reset() {
    this.filters.set({});
    this.focus.set(null);
    this.days.set(90);
    this.tab.set('Overdue');
  }
  range(label: string, lo: number, hi: number, onlyOpen = false) {
    this.focus.set({ label, test: (r) => r.age >= lo && r.age <= hi && (!onlyOpen || open(r)) });
    this.tab.set('All matches');
  }
  inspect(kind: string) {
    this.focus.set(
      kind === 'Open leads'
        ? { label: kind, test: open }
        : kind === 'Won' || kind === 'Win rate'
          ? { label: 'Won', test: won }
          : kind === 'Overdue'
            ? { label: kind, test: (r) => open(r) && r.followup === 'Overdue' }
            : null,
    );
    this.tab.set('All matches');
  }
  breakdown(k: Dimension, value: string, onlyOpen = false) {
    this.filter(k, value);
    if (onlyOpen) this.focus.set({ label: 'Open leads', test: open });
    this.tab.set('All matches');
  }
  task(owner: string, status: string) {
    this.filter('owner', owner);
    this.focus.set({ label: status, test: (r) => open(r) && r.followup === status });
    this.tab.set('All matches');
  }
}
