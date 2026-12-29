import { Component, DestroyRef, inject, input, signal } from '@angular/core';
import { DatePipe, JsonPipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import {
  EMPTY,
  Observable,
  Subject,
  catchError,
  finalize,
  forkJoin,
  map,
  of,
  startWith,
  switchMap,
} from 'rxjs';
import { EmptyState } from '../../shared/components';
import { Choice, Task, api, stages } from '../../shared/crm';
import { errorText } from '../../shared/directory/state';

interface Pipeline {
  version: number;
  stage: string;
  lostReason: string | null;
  leadSource: string | null;
  priority: string | null;
  assignedToUserId: number | null;
  owner: string | null;
  tags: Choice[];
}
interface Activity {
  id: number;
  activityType: string;
  summary: string;
  details: string | null;
  occurredAt: string;
  createdBy: string;
}
interface Audit {
  id: number;
  action: string;
  userEmail: string | null;
  createdAt: string;
  oldValues: string | null;
  newValues: string | null;
}
interface Panel {
  pipeline?: Pipeline;
  timeline?: Activity[];
  tasks?: Task[];
  audit?: Audit[];
  owners?: Choice[];
  tags?: Choice[];
}

@Component({
  selector: 'app-profile-crm',
  imports: [FormsModule, MatButtonModule, DatePipe, JsonPipe, EmptyState],
  templateUrl: './profile-crm.html',
  styleUrl: './profile.scss',
})
export class ProfileCrm {
  readonly id = input.required<number>();
  readonly section = input.required<string>();
  readonly writable = input(false);
  private readonly http = inject(HttpClient);
  private readonly destroy = inject(DestroyRef);
  private readonly reload = new Subject<void>();
  readonly data = signal<Panel | null>(null);
  readonly loadError = signal('');
  readonly error = signal('');
  readonly busy = signal(false);
  readonly stages = stages;
  readonly priorities = ['LOW', 'MEDIUM', 'HIGH'];
  readonly sources = ['WEBSITE', 'REFERRAL', 'SCHOOL_EVENT', 'WALK_IN', 'PARTNER', 'OTHER'];
  readonly activityTypes = ['NOTE', 'CALL_LOG', 'MEETING', 'STATUS_CHANGE'];
  tagIds: number[] = [];
  tagName = '';
  activity = { activityType: 'NOTE', summary: '', details: '' };
  task = {
    title: '',
    description: '',
    dueDate: '',
    assignedTo: null as number | null,
    priority: 'MEDIUM',
  };

  ngOnInit() {
    this.reload
      .pipe(
        startWith(undefined),
        switchMap(() => {
          this.data.set(null);
          this.loadError.set('');
          return this.load().pipe(
            catchError((error) => {
              this.loadError.set(errorText(error));
              return EMPTY;
            }),
          );
        }),
        takeUntilDestroyed(this.destroy),
      )
      .subscribe((data) => {
        this.tagIds = data.pipeline?.tags.map((tag) => tag.id) ?? [];
        this.data.set(data);
      });
  }

  private load(): Observable<Panel> {
    const contact = api + 'contacts/' + this.id();
    const owners = this.writable() ? this.http.get<Choice[]>(api + 'assignees') : of([]);
    switch (this.section()) {
      case 'crm':
        return forkJoin({
          pipeline: this.http.get<Pipeline>(contact + '/crm'),
          owners,
          tags: this.writable() ? this.http.get<Choice[]>(api + 'tags') : of([]),
        });
      case 'timeline':
        return this.http
          .get<Activity[]>(contact + '/activities')
          .pipe(map((timeline) => ({ timeline })));
      case 'tasks':
        return forkJoin({
          tasks: this.http.get<Task[]>(api + 'tasks', { params: { contactId: this.id() } }),
          owners,
        });
      case 'audit':
        return this.http.get<Audit[]>(contact + '/audit').pipe(map((audit) => ({ audit })));
      default:
        return of<Panel>({});
    }
  }

  retry() {
    this.error.set('');
    this.reload.next();
  }

  savePipeline(pipeline: Pipeline) {
    const { version, stage, lostReason, leadSource, priority, assignedToUserId } = pipeline;
    this.write('PATCH', 'contacts/' + this.id() + '/crm', {
      version,
      stage: stage === 'ACTIVE_CLIENT' ? null : stage,
      lostReason: lostReason?.trim() || null,
      leadSource,
      priority,
      assignedToUserId,
      tagIds: this.tagIds,
    });
  }

  createTag() {
    const name = this.tagName.trim();
    if (!name) return;
    this.write<Choice>('POST', 'tags', { name }, (tag) => {
      this.tagName = '';
      this.tagIds = [...this.tagIds, tag.id];
      this.data.update((data) => data && { ...data, tags: [...(data.tags ?? []), tag] });
    });
  }

  logActivity() {
    const { summary, details, activityType } = this.activity;
    if (!summary.trim()) return;
    this.write(
      'POST',
      'contacts/' + this.id() + '/activities',
      { summary: summary.trim(), details: details.trim() || null, activityType },
      () => {
        this.activity = { activityType: 'NOTE', summary: '', details: '' };
        this.retry();
      },
    );
  }

  addTask() {
    if (!this.task.title.trim() || !this.task.dueDate || !this.task.assignedTo) return;
    this.write(
      'POST',
      'tasks',
      { ...this.task, title: this.task.title.trim(), contactId: this.id() },
      () => {
        this.task = {
          title: '',
          description: '',
          dueDate: '',
          assignedTo: null,
          priority: 'MEDIUM',
        };
        this.retry();
      },
    );
  }

  updateTask(task: Task, status: string) {
    if (!task.dueDate || !task.assignedTo) return;
    this.write('PATCH', 'tasks/' + task.id, {
      version: task.version,
      assignedTo: task.assignedTo,
      dueDate: task.dueDate,
      status,
    });
  }

  snapshot(value: string | null): unknown {
    if (!value) return null;
    try {
      return JSON.parse(value);
    } catch {
      return null;
    }
  }

  private write<T>(
    method: string,
    path: string,
    body: object,
    done: (result: T) => void = () => this.retry(),
  ) {
    if (!this.writable() || this.busy()) return;
    this.busy.set(true);
    this.error.set('');
    this.http
      .request<T>(method, api + path, { body })
      .pipe(
        takeUntilDestroyed(this.destroy),
        finalize(() => this.busy.set(false)),
      )
      .subscribe({ next: done, error: (error) => this.error.set(errorText(error)) });
  }
}
