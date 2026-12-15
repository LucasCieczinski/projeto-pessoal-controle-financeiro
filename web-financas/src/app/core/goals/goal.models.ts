export type GoalStatus = 'EM_ANDAMENTO' | 'CONCLUIDA' | 'CANCELADA';

export interface Goal {
  id: string;
  nome: string;
  valorAlvo: number;
  valorAtual: number;
  prazo: string | null;
  status: GoalStatus;
  dataCriacao: string;
}

export interface GoalRequest {
  nome: string;
  valorAlvo: number;
  valorAtual: number;
  prazo: string | null;
  status: GoalStatus;
}

export interface GoalAmountOperationRequest {
  valor: number;
}
