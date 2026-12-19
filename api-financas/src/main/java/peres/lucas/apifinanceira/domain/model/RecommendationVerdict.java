package peres.lucas.apifinanceira.domain.model;

/**
 * Veredito determinístico emitido pelo motor de recomendação de compra.
 */
public enum RecommendationVerdict {
    COMPRAR_A_VISTA,
    COMPRAR_PARCELADO,
    COMPRAR_COM_CAUTELA,
    AGUARDAR
}
