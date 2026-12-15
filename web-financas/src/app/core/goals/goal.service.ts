import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable, switchMap } from 'rxjs';
import { environment } from '../../../environments/environment';
import { AuthService } from '../auth/auth.service';
import { Goal, GoalAmountOperationRequest, GoalRequest } from './goal.models';

@Injectable({ providedIn: 'root' })
export class GoalService {
  private readonly http = inject(HttpClient);
  private readonly authService = inject(AuthService);
  private readonly apiUrl = environment.apiUrl;

  listGoals(): Observable<Goal[]> {
    return this.http.get<Goal[]>(`${this.apiUrl}/metas`);
  }

  createGoal(request: GoalRequest): Observable<Goal> {
    return this.authService
      .ensureCsrf()
      .pipe(switchMap(() => this.http.post<Goal>(`${this.apiUrl}/metas`, request)));
  }

  updateGoal(id: string, request: GoalRequest): Observable<Goal> {
    return this.authService
      .ensureCsrf()
      .pipe(switchMap(() => this.http.put<Goal>(`${this.apiUrl}/metas/${id}`, request)));
  }

  deposit(id: string, request: GoalAmountOperationRequest): Observable<Goal> {
    return this.authService
      .ensureCsrf()
      .pipe(switchMap(() => this.http.patch<Goal>(`${this.apiUrl}/metas/${id}/aportar`, request)));
  }

  withdraw(id: string, request: GoalAmountOperationRequest): Observable<Goal> {
    return this.authService
      .ensureCsrf()
      .pipe(switchMap(() => this.http.patch<Goal>(`${this.apiUrl}/metas/${id}/resgatar`, request)));
  }

  deleteGoal(id: string): Observable<void> {
    return this.authService
      .ensureCsrf()
      .pipe(switchMap(() => this.http.delete<void>(`${this.apiUrl}/metas/${id}`)));
  }
}
