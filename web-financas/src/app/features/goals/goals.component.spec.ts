import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { of, throwError } from 'rxjs';
import { vi } from 'vitest';
import { AuthService } from '../../core/auth/auth.service';
import { Goal } from '../../core/goals/goal.models';
import { GoalService } from '../../core/goals/goal.service';
import { GoalsComponent } from './goals.component';

describe('GoalsComponent', () => {
  const sampleGoals: Goal[] = [
    {
      id: 'goal-1',
      nome: 'Reserva de Emergência',
      valorAlvo: 10000,
      valorAtual: 2500.5,
      prazo: '2027-12-31',
      status: 'EM_ANDAMENTO',
      dataCriacao: '2026-12-01T10:00:00',
    },
    {
      id: 'goal-2',
      nome: 'Notebook Novo',
      valorAlvo: 5000,
      valorAtual: 5000,
      prazo: null,
      status: 'CONCLUIDA',
      dataCriacao: '2026-11-01T10:00:00',
    },
    {
      id: 'goal-3',
      nome: 'Viagem Cancelada',
      valorAlvo: 3000,
      valorAtual: 400,
      prazo: null,
      status: 'CANCELADA',
      dataCriacao: '2026-10-01T10:00:00',
    },
  ];

  function stubDialogs(page: HTMLElement): void {
    page.querySelectorAll('dialog').forEach((dialog) => {
      Object.defineProperty(dialog, 'showModal', {
        configurable: true,
        value: () => dialog.setAttribute('open', ''),
      });
      Object.defineProperty(dialog, 'close', {
        configurable: true,
        value: () => dialog.removeAttribute('open'),
      });
    });
  }

  it('calcula KPIs em centavos inteiros, exibe sugestão mensal por prazo e filtra por status', async () => {
    await TestBed.configureTestingModule({
      imports: [GoalsComponent],
      providers: [
        provideRouter([]),
        {
          provide: GoalService,
          useValue: {
            listGoals: () => of(sampleGoals),
          },
        },
        { provide: AuthService, useValue: { logout: () => of(void 0) } },
      ],
    }).compileComponents();

    const fixture = TestBed.createComponent(GoalsComponent);
    fixture.detectChanges();
    const component = fixture.componentInstance;
    const page = fixture.nativeElement as HTMLElement;

    // Soma de EM_ANDAMENTO (2500.50) + CONCLUIDA (5000.00), ignorando CANCELADA (400.00)
    expect(component.totalAccumulatedAmount).toBe(7500.5);
    expect(component.totalActiveTargetAmount).toBe(10000);
    expect(component.inProgressCount).toBe(1);
    expect(component.completedCount).toBe(1);
    expect(component.overallProgressPercent).toBe(25);
    expect(
      component.suggestedMonthlyDeposit(sampleGoals[0], new Date(2026, 11, 11)),
    ).toBeGreaterThan(0);
    expect(page.textContent).toContain('Sugestão:');

    component.setStatusFilter('CONCLUIDA');
    fixture.detectChanges();
    expect(component.filteredGoals).toHaveLength(1);
    expect(component.filteredGoals[0].nome).toBe('Notebook Novo');

    component.setStatusFilter('CANCELADA');
    fixture.detectChanges();
    expect(component.filteredGoals).toHaveLength(1);
    expect(component.filteredGoals[0].nome).toBe('Viagem Cancelada');

    component.setStatusFilter('TODOS');
    fixture.detectChanges();
    expect(component.filteredGoals).toHaveLength(3);
  });

  it('aceita valorAtual 0,00 na criação, valida campos obrigatórios e edita meta existente', async () => {
    const createGoal = vi.fn((req) =>
      of({ id: 'goal-new', ...req, dataCriacao: '2026-12-11T12:00:00' }),
    );
    const updateGoal = vi.fn((id, req) => of({ id, ...req, dataCriacao: '2026-12-01T10:00:00' }));
    const listGoals = vi.fn(() => of(sampleGoals));

    await TestBed.configureTestingModule({
      imports: [GoalsComponent],
      providers: [
        provideRouter([]),
        {
          provide: GoalService,
          useValue: { listGoals, createGoal, updateGoal },
        },
        { provide: AuthService, useValue: {} },
      ],
    }).compileComponents();

    const fixture = TestBed.createComponent(GoalsComponent);
    fixture.detectChanges();
    const page = fixture.nativeElement as HTMLElement;
    stubDialogs(page);

    fixture.componentInstance.openGoalEditor();
    fixture.detectChanges();
    fixture.componentInstance.saveGoal();
    expect(createGoal).not.toHaveBeenCalled();

    fixture.componentInstance.goalForm.setValue({
      nome: 'Fundo de Férias',
      valorAlvo: '4.500,00',
      valorAtual: '0,00',
      prazo: '2027-06-30',
      status: 'EM_ANDAMENTO',
    });
    fixture.componentInstance.saveGoal();
    await fixture.whenStable();

    expect(createGoal).toHaveBeenCalledWith({
      nome: 'Fundo de Férias',
      valorAlvo: 4500,
      valorAtual: 0,
      prazo: '2027-06-30',
      status: 'EM_ANDAMENTO',
    });
    expect(fixture.componentInstance.goalEditorOpen()).toBe(false);
    expect(page.textContent).toContain('Meta criada com sucesso.');

    fixture.componentInstance.openGoalEditor(sampleGoals[0]);
    fixture.detectChanges();
    expect(fixture.componentInstance.goalForm.controls.valorAtual.value).toBe('2500,50');
    fixture.componentInstance.goalForm.controls.nome.setValue('Reserva Reforçada');
    fixture.componentInstance.goalForm.controls.prazo.setValue('');
    fixture.componentInstance.saveGoal();
    await fixture.whenStable();

    expect(updateGoal).toHaveBeenCalledWith('goal-1', {
      nome: 'Reserva Reforçada',
      valorAlvo: 10000,
      valorAtual: 2500.5,
      prazo: null,
      status: 'EM_ANDAMENTO',
    });
  });

  it('executa aporte, valida resgate maior que o saldo, realiza resgate válido e exclui meta', async () => {
    const deposit = vi.fn((id: string) =>
      of({
        ...sampleGoals[0],
        id,
        valorAtual: 10000,
        status: 'CONCLUIDA' as const,
      }),
    );
    const withdraw = vi.fn((id: string) =>
      of({
        ...sampleGoals[0],
        id,
        valorAtual: 9000,
        status: 'EM_ANDAMENTO' as const,
      }),
    );
    const deleteGoal = vi.fn(() => of(void 0));

    await TestBed.configureTestingModule({
      imports: [GoalsComponent],
      providers: [
        provideRouter([]),
        {
          provide: GoalService,
          useValue: {
            listGoals: () => of(sampleGoals),
            deposit,
            withdraw,
            deleteGoal,
          },
        },
        { provide: AuthService, useValue: {} },
      ],
    }).compileComponents();

    const fixture = TestBed.createComponent(GoalsComponent);
    fixture.detectChanges();
    const page = fixture.nativeElement as HTMLElement;
    stubDialogs(page);

    // Aporte que conclui a meta
    fixture.componentInstance.openOperationModal(sampleGoals[0], 'deposit');
    fixture.detectChanges();
    fixture.componentInstance.operationForm.controls.valor.setValue('7.499,50');
    fixture.componentInstance.submitOperation();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(deposit).toHaveBeenCalledWith('goal-1', { valor: 7499.5 });
    expect(fixture.componentInstance.goals[0].status).toBe('CONCLUIDA');
    expect(page.textContent).toContain('Meta "Reserva de Emergência" concluída com este aporte!');

    // Resgate excedendo o saldo atual deve ser bloqueado no formulário
    const updatedGoal = fixture.componentInstance.goals[0];
    fixture.componentInstance.openOperationModal(updatedGoal, 'withdraw');
    fixture.detectChanges();
    fixture.componentInstance.operationForm.controls.valor.setValue('15.000,00');
    fixture.componentInstance.submitOperation();
    expect(fixture.componentInstance.operationForm.controls.valor.hasError('exceedsBalance')).toBe(
      true,
    );
    expect(withdraw).not.toHaveBeenCalled();

    // Resgate válido
    fixture.componentInstance.operationForm.controls.valor.setValue('1.000,00');
    fixture.componentInstance.submitOperation();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(withdraw).toHaveBeenCalledWith('goal-1', { valor: 1000 });
    expect(fixture.componentInstance.goals[0].status).toBe('EM_ANDAMENTO');
    expect(page.textContent).toContain('Resgate de');

    // Exclusão
    fixture.componentInstance.requestDeleteGoal(sampleGoals[2]);
    fixture.detectChanges();
    expect(fixture.componentInstance.goalDeleteOpen()).toBe(true);
    fixture.componentInstance.deleteGoal();
    await fixture.whenStable();
    expect(deleteGoal).toHaveBeenCalledWith('goal-3');
    expect(fixture.componentInstance.goalDeleteOpen()).toBe(false);
  });

  it('trata erros HTTP 400, 401 e 0 na listagem, criação e operação no cofrinho', async () => {
    const listGoals = vi
      .fn()
      .mockReturnValueOnce(throwError(() => new HttpErrorResponse({ status: 0 })))
      .mockReturnValue(of(sampleGoals));
    const createGoal = vi.fn(() =>
      throwError(
        () =>
          new HttpErrorResponse({
            status: 400,
            error: { campos: { valorAlvo: 'Valor alvo inválido.' } },
          }),
      ),
    );
    const deposit = vi.fn(() => throwError(() => new HttpErrorResponse({ status: 401 })));

    await TestBed.configureTestingModule({
      imports: [GoalsComponent],
      providers: [
        provideRouter([]),
        {
          provide: GoalService,
          useValue: { listGoals, createGoal, deposit },
        },
        { provide: AuthService, useValue: {} },
      ],
    }).compileComponents();

    const router = TestBed.inject(Router);
    const navigateSpy = vi.spyOn(router, 'navigate').mockResolvedValue(true);

    const fixture = TestBed.createComponent(GoalsComponent);
    fixture.detectChanges();
    const page = fixture.nativeElement as HTMLElement;
    stubDialogs(page);

    expect(fixture.componentInstance.loadError).toContain('Confira sua conexão');
    fixture.componentInstance.loadGoals();
    fixture.detectChanges();
    expect(fixture.componentInstance.loadError).toBe('');

    fixture.componentInstance.openGoalEditor();
    fixture.componentInstance.goalForm.setValue({
      nome: 'Meta Teste',
      valorAlvo: '1.000,00',
      valorAtual: '0,00',
      prazo: '',
      status: 'EM_ANDAMENTO',
    });
    fixture.componentInstance.saveGoal();
    await fixture.whenStable();
    expect(fixture.componentInstance.goalSaveError).toBe('Valor alvo inválido.');

    fixture.componentInstance.openOperationModal(sampleGoals[0], 'deposit');
    fixture.componentInstance.operationForm.controls.valor.setValue('100,00');
    fixture.componentInstance.submitOperation();
    await fixture.whenStable();
    expect(navigateSpy).toHaveBeenCalledWith(['/login']);
  });
});
