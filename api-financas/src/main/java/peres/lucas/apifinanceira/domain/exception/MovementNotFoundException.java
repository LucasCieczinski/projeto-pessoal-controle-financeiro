package peres.lucas.apifinanceira.domain.exception;

public class MovementNotFoundException extends ResourceNotFoundException {
    public MovementNotFoundException() {
        super("Movimentação não encontrada. Atualize a lista e tente novamente.");
    }
}
