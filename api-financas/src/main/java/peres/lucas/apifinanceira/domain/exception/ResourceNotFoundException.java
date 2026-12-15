package peres.lucas.apifinanceira.domain.exception;

/**
 * Exceção base para recursos de domínio não encontrados ou inacessíveis ao usuário autenticado.
 */
public abstract class ResourceNotFoundException extends RuntimeException {

    protected ResourceNotFoundException(String message) {
        super(message);
    }
}
