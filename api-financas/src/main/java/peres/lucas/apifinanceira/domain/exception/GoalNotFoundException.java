package peres.lucas.apifinanceira.domain.exception;

/**
 * Exceção lançada quando uma meta financeira não existe ou não pertence ao usuário autenticado.
 */
public class GoalNotFoundException extends ResourceNotFoundException {

    public GoalNotFoundException() {
        super("Meta não encontrada");
    }

    public GoalNotFoundException(String message) {
        super(message);
    }
}
