package peres.lucas.apifinanceira.domain.model;

import peres.lucas.apifinanceira.domain.exception.InvalidRequestException;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Parâmetros validados de uma simulação de compra no domínio.
 */
public record PurchaseSimulationInput(
        String descricao,
        BigDecimal valor,
        PaymentMethod formaPagamento,
        int parcelas,
        UUID cartaoId,
        boolean considerarSaldoMetas
) {
    public PurchaseSimulationInput {
        if (descricao == null) {
            throw new InvalidRequestException("Descrição da compra é obrigatória");
        }
        String descricaoLimpa = descricao.trim();
        if (descricaoLimpa.isEmpty() || descricaoLimpa.length() > 120) {
            throw new InvalidRequestException("Descrição da compra deve ter entre 1 e 120 caracteres");
        }
        if (valor == null || valor.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidRequestException("Valor da compra deve ser maior que zero");
        }
        if (formaPagamento == null) {
            throw new InvalidRequestException("Forma de pagamento é obrigatória");
        }
        if (parcelas < 1 || parcelas > 48) {
            throw new InvalidRequestException("Número de parcelas deve estar entre 1 e 48");
        }
        if (formaPagamento == PaymentMethod.A_VISTA && parcelas != 1) {
            throw new InvalidRequestException("Compra à vista deve ter exatamente 1 parcela");
        }
        descricao = descricaoLimpa;
    }
}
