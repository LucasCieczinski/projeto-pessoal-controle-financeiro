import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable, switchMap } from 'rxjs';
import { environment } from '../../../environments/environment';
import { AuthService } from '../auth/auth.service';
import {
  PurchaseSimulationRequest,
  PurchaseSimulationResponse,
  RecommendationOverviewResponse,
} from './recommendation.models';

@Injectable({ providedIn: 'root' })
export class RecommendationService {
  private readonly http = inject(HttpClient);
  private readonly authService = inject(AuthService);
  private readonly apiUrl = environment.apiUrl;

  getOverview(): Observable<RecommendationOverviewResponse> {
    return this.http.get<RecommendationOverviewResponse>(`${this.apiUrl}/recomendacoes/panorama`);
  }

  simulate(request: PurchaseSimulationRequest): Observable<PurchaseSimulationResponse> {
    return this.authService
      .ensureCsrf()
      .pipe(
        switchMap(() =>
          this.http.post<PurchaseSimulationResponse>(
            `${this.apiUrl}/recomendacoes/simular`,
            request,
          ),
        ),
      );
  }
}
