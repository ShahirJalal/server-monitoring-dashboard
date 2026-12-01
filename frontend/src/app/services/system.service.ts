import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../environments/environment';
import { AlertStatus, DockerContainer, DockerUsage, HostMetrics, ServerCheck } from '../models/system';

@Injectable({
  providedIn: 'root'
})
export class SystemService {

  private apiUrl = `${environment.apiUrl}/system`;

  constructor(private http: HttpClient) { }

  getMetrics(): Observable<HostMetrics> {
    return this.http.get<HostMetrics>(`${this.apiUrl}/metrics`);
  }

  getContainers(): Observable<DockerContainer[]> {
    return this.http.get<DockerContainer[]>(`${this.apiUrl}/containers`);
  }

  getDockerUsage(): Observable<DockerUsage> {
    return this.http.get<DockerUsage>(`${this.apiUrl}/docker-usage`);
  }

  getChecks(): Observable<ServerCheck[]> {
    return this.http.get<ServerCheck[]>(`${this.apiUrl}/checks`);
  }

  getAlertStatus(): Observable<AlertStatus> {
    return this.http.get<AlertStatus>(`${this.apiUrl}/alerts`);
  }

  sendTestAlert(): Observable<void> {
    return this.http.post<void>(`${this.apiUrl}/alerts/test`, {});
  }
}
