import {Component,inject,signal} from '@angular/core';
import {HttpClient} from '@angular/common/http';
import {FormsModule} from '@angular/forms';
import {User} from '../../core/models/api';
import {errorText} from '../../shared/directory/state';
import {api} from '../../shared/crm';
import {finalize} from 'rxjs';
@Component({imports:[FormsModule],styleUrl:'../../shared/workspace.scss',template:`
<section class="card"><h1>User administration</h1>
<p role="status">{{message()}}</p>
<h2>Create user</h2><form #newUser="ngForm" (ngSubmit)="save('POST','',newUser.value);">
<label>Name<input name="fullName" maxlength="150" required ngModel></label><label>Email<input name="email" type="email" required email ngModel></label>
<label>Role<select name="role" ngModel="STAFF">@for(role of roles;track role){<option>{{role}}</option>}</select></label>
<label>Initial password<input name="password" autocomplete="new-password" type="password" minlength="8" required ngModel></label>
<button type="submit" [disabled]="busy()||newUser.invalid">Create</button></form>
@for(u of users();track u){
<article><b>{{u.fullName}} · {{u.enabled?'Enabled':'Disabled'}}</b>
<form #edit="ngForm" (ngSubmit)="save('PUT','/'+u.id,edit.value)">
<label>Name<input name="fullName" maxlength="150" required [ngModel]="u.fullName"></label>
<label>Email<input type="email" name="email" email required [ngModel]="u.email"></label>
<button type="submit" [disabled]="busy()||edit.invalid">Save</button></form>
<div class="row"><label>Role<select [disabled]="busy()" [ngModel]="u.role" (ngModelChange)="save('PATCH','/'+u.id+'/role',{role:$event})">@for(role of roles;track role){<option>{{role}}</option>}</select></label>
<button [disabled]="busy()" (click)="save('PATCH','/'+u.id+'/enabled',{enabled:!u.enabled})">{{u.enabled?'Disable':'Enable'}}</button>
<input type="password" #pwd autocomplete="new-password" placeholder="New password (8+)" (input)="0">
<button [disabled]="busy()||pwd.value.length<8" (click)="save('POST','/'+u.id+'/reset-password',{password:pwd.value});pwd.value=''">Reset password</button></div></article>}
</section>`})
export class Users{
 private http=inject(HttpClient);readonly roles=['ADMIN','STAFF','VIEWER'];users=signal<User[]>([]);message=signal('');busy=signal(false);
 constructor(){this.load()}
 load(){this.http.get<User[]>(api+'users').subscribe({next:u=>this.users.set(u),error:e=>this.message.set(errorText(e))})}
 save(method:string,path:string,body:object){
 if(this.busy())return;this.busy.set(true);
 this.http.request(method,api+'users'+path,{body}).pipe(finalize(()=>this.busy.set(false))).subscribe({
 next:()=>{this.message.set('Account saved');this.load()},error:e=>{this.message.set(errorText(e));this.load()}})
 }
}
