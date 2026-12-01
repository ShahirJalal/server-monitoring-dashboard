import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { Application, ApplicationRequest, UptimeSummary } from '../models/application';
import { StatusEvent } from '../models/status-event';
import { environment } from '../../environments/environment';

@Injectable({
  providedIn: 'root'
})
export class ApplicationService {

  private apiUrl = `${environment.apiUrl}/applications`;

  constructor(private http: HttpClient) { }

  getApplications(): Observable<Application[]> {
    return this.http.get<Application[]>(this.apiUrl);
  }

  addApplication(application: ApplicationRequest): Observable<Application> {
    return this.http.post<Application>(this.apiUrl, application);
  }

  updateApplication(id: number, application: ApplicationRequest): Observable<Application> {
    return this.http.put<Application>(`${this.apiUrl}/${id}`, application);
  }

  deleteApplication(id: number): Observable<void> {
    return this.http.delete<void>(`${this.apiUrl}/${id}`);
  }

  getHistory(id: number): Observable<StatusEvent[]> {
    return this.http.get<StatusEvent[]>(`${this.apiUrl}/${id}/history`);
  }

  getUptime(): Observable<UptimeSummary[]> {
    return this.http.get<UptimeSummary[]>(`${this.apiUrl}/uptime`);
  }

  getRecentEvents(): Observable<StatusEvent[]> {
    return this.http.get<StatusEvent[]>(`${this.apiUrl}/events`);
  }

  checkNow(id: number): Observable<Application> {
    return this.http.post<Application>(`${this.apiUrl}/${id}/check`, {});
  }
}
