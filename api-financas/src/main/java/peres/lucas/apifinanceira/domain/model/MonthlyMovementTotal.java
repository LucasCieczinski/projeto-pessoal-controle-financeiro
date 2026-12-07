package peres.lucas.apifinanceira.domain.model;

import peres.lucas.apifinanceira.domain.exception.InvalidRequestException;

import java.math.BigDecimal;

/**
 * Projeção de domínio pura para totais agregados por ano e mês.
 */
public record MonthlyMovementTotal(
        int ano,
        int mes,
        BigDecimal entradas,
        BigDecimal saidas
) {
    public MonthlyMovementTotal {
        if (mes < 1 || mes > 12) {
            throw new InvalidRequestException("Mês inválido para histórico mensal");
        }
        entradas = entradas == null ? BigDecimal.ZERO : entradas;
        saidas = saidas == null ? BigDecimal.ZERO : saidas;
    }

    public BigDecimal resultado() {
        return entradas.subtract(saidas);
    }
}
