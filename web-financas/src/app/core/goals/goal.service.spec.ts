import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { vi } from 'vitest';
import { environment } from '../../../environments/environment';
import { AuthService } from '../auth/auth.service';
import { GoalRequest } from './goal.models';
import { GoalService } from './goal.service';

describe('GoalService', () => {
  it('gerencia metas, aportes e resgates preparando CSRF antes de todas as mutações', () => {
    const ensureCsrf = vi.fn(() => of(void 0));
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: AuthService, useValue: { ensureCsrf } },
      ],
    });
    const service = TestBed.inject(GoalService);
    const http = TestBed.inject(HttpTestingController);

    service.listGoals().subscribe();
    const listRequest = http.expectOne(`${environment.apiUrl}/metas`);
    expect(listRequest.request.method).toBe('GET');
    listRequest.flush([]);
    expect(ensureCsrf).not.toHaveBeenCalled();

    const goalRequest: GoalRequest = {
      nome: 'Reserva de Emergência',
      valorAlvo: 10000,
      valorAtual: 1500,
      prazo: '2027-12-31',
      status: 'EM_ANDAMENTO',
    };
    service.createGoal(goalRequest).subscribe();
    expect(ensureCsrf).toHaveBeenCalledTimes(1);
    const createRequest = http.expectOne(`${environment.apiUrl}/metas`);
    expect(createRequest.request.method).toBe('POST');
    expect(createRequest.request.body).toEqual(goalRequest);
    createRequest.flush({ id: 'goal-1', ...goalRequest, dataCriacao: '2026-12-11T10:00:00' });

    service.updateGoal('goal-1', { ...goalRequest, nome: 'Reserva Atualizada' }).subscribe();
    expect(ensureCsrf).toHaveBeenCalledTimes(2);
    const updateRequest = http.expectOne(`${environment.apiUrl}/metas/goal-1`);
    expect(updateRequest.request.method).toBe('PUT');
    expect(updateRequest.request.body).toEqual({ ...goalRequest, nome: 'Reserva Atualizada' });
    updateRequest.flush({
      id: 'goal-1',
      ...goalRequest,
      nome: 'Reserva Atualizada',
      dataCriacao: '2026-12-11T10:00:00',
    });

    service.deposit('goal-1', { valor: 500 }).subscribe();
    expect(ensureCsrf).toHaveBeenCalledTimes(3);
    const depositRequest = http.expectOne(`${environment.apiUrl}/metas/goal-1/aportar`);
    expect(depositRequest.request.method).toBe('PATCH');
    expect(depositRequest.request.body).toEqual({ valor: 500 });
    depositRequest.flush({
      id: 'goal-1',
      ...goalRequest,
      valorAtual: 2000,
      dataCriacao: '2026-12-11T10:00:00',
    });

    service.withdraw('goal-1', { valor: 250 }).subscribe();
    expect(ensureCsrf).toHaveBeenCalledTimes(4);
    const withdrawRequest = http.expectOne(`${environment.apiUrl}/metas/goal-1/resgatar`);
    expect(withdrawRequest.request.method).toBe('PATCH');
    expect(withdrawRequest.request.body).toEqual({ valor: 250 });
    withdrawRequest.flush({
      id: 'goal-1',
      ...goalRequest,
      valorAtual: 1750,
      dataCriacao: '2026-12-11T10:00:00',
    });

    service.deleteGoal('goal-1').subscribe();
    expect(ensureCsrf).toHaveBeenCalledTimes(5);
    const deleteRequest = http.expectOne(`${environment.apiUrl}/metas/goal-1`);
    expect(deleteRequest.request.method).toBe('DELETE');
    deleteRequest.flush(null);

    http.verify();
  });
});
