package peres.lucas.apifinanceira.domain.model;

/**
 * Indica qual fonte alimentou o cálculo da renda mensal base no motor de recomendação.
 */
public enum IncomeSourceType {
    RENDAS_ATIVAS,
    HISTORICO_MOVIMENTACOES,
    SEM_DADOS
}
