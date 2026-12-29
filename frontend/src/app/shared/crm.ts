import {inject,Injectable,signal} from '@angular/core';
import {HttpClient} from '@angular/common/http';
import {AuthService} from '../core/auth/auth.service';
import {Subject,switchMap,catchError,of} from 'rxjs';
import {takeUntilDestroyed} from '@angular/core/rxjs-interop';

export const api='/api/v1/';
export const stages=['NEW_INQUIRY','CONTACTED','DEMO_SCHEDULED','PROPOSAL_SENT','ENROLLED_PARTNERED','LOST_DROPPED'];
export interface Choice {id:number;name:string}
export interface Task {id:number;title:string;assignedTo:number;assignee:string;contactId?:number;type:string;contactName:string;description:string;status:string;dueDate:string;priority:string;overdue:boolean;version:number}
@Injectable({providedIn:'root'})
export class Reminders{
 readonly refresh=new Subject<void>();
 private http=inject(HttpClient);
 private auth=inject(AuthService);
 readonly open=signal<Task[]>([]);
 readonly failed=signal(false);
 constructor(){
 this.refresh.pipe(switchMap(()=>{const id=this.auth.user()?.id;this.failed.set(false);
 return id?this.http.get<Task[]>(api+'tasks',{params:{assignedTo:id,status:'OPEN'}}).pipe(catchError(()=>{this.failed.set(true);return of([])})):of([])}),takeUntilDestroyed()).subscribe(list=>this.open.set(list))
 }
}
