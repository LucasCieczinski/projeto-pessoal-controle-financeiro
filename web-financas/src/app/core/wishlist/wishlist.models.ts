export type WishlistPriority = 'BAIXA' | 'MEDIA' | 'ALTA';
export type WishlistStatus = 'DESEJADO' | 'COMPRADO' | 'CANCELADO';

export interface WishlistItem {
  id: string;
  nome: string;
  valorEstimado: number;
  prioridade: WishlistPriority;
  status: WishlistStatus;
  observacao: string | null;
  dataCriacao: string;
}

export interface WishlistItemRequest {
  nome: string;
  valorEstimado: number;
  prioridade: WishlistPriority;
  status: WishlistStatus;
  observacao: string | null;
}
