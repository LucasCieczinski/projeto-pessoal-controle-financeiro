package peres.lucas.apifinanceira.infrastructure.persistence.adapter;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;
import peres.lucas.apifinanceira.domain.model.MonthlyMovementTotal;
import peres.lucas.apifinanceira.domain.model.Movement;
import peres.lucas.apifinanceira.domain.model.MovementTotals;
import peres.lucas.apifinanceira.domain.port.MovementRepositoryPort;
import peres.lucas.apifinanceira.infrastructure.persistence.entity.MovementEntity;
import peres.lucas.apifinanceira.infrastructure.persistence.repository.MovementJpaRepository;
import peres.lucas.apifinanceira.infrastructure.persistence.repository.UserJpaRepository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Adaptador de infraestrutura JPA que implementa a porta {@link MovementRepositoryPort}.
 * <p>
 * Isola o uso de {@link Pageable}, {@link PageRequest} e entidades JPA na camada
 * de infraestrutura.
 */
@Component
public class MovementPersistenceAdapter implements MovementRepositoryPort {

    private final MovementJpaRepository movementRepository;
    private final UserJpaRepository userRepository;

    public MovementPersistenceAdapter(MovementJpaRepository movementRepository, UserJpaRepository userRepository) {
        this.movementRepository = movementRepository;
        this.userRepository = userRepository;
    }

    @Override
    public Movement save(Movement movement) {
        MovementEntity entity;
        if (movement.getId() != null) {
            entity = movementRepository.findById(movement.getId())
                    .orElseGet(MovementEntity::new);
            entity.setId(movement.getId());
        } else {
            entity = new MovementEntity();
        }
        entity.setUser(userRepository.getReferenceById(movement.getUsuarioId()));
        entity.setDescricao(movement.getDescricao());
        entity.setValor(movement.getValor());
        entity.setTipo(movement.getTipo());
        entity.setCategoria(movement.getCategoria());
        entity.setDataMovimentacao(movement.getDataMovimentacao());

        MovementEntity saved = movementRepository.saveAndFlush(entity);
        return toDomain(saved);
    }

    @Override
    public Optional<Movement> findByIdAndUserId(UUID id, UUID userId) {
        return movementRepository.findByIdAndUser_Id(id, userId).map(this::toDomain);
    }

    @Override
    public void delete(Movement movement) {
        movementRepository.deleteById(movement.getId());
    }

    @Override
    public List<Movement> findForMonth(UUID userId, LocalDate start, LocalDate end) {
        return movementRepository.findForMonth(userId, start, end, Pageable.unpaged())
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public List<Movement> findRecentForMonth(UUID userId, LocalDate start, LocalDate end, int limit) {
        return movementRepository.findForMonth(userId, start, end, PageRequest.of(0, limit))
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public List<MovementTotals> summarize(UUID userId, LocalDate start, LocalDate end) {
        return movementRepository.summarize(userId, start, end)
                .stream()
                .map(t -> new MovementTotals(
                        t.getTipo(),
                        t.getTotal(),
                        t.getMonthTotal(),
                        t.getMonthCount(),
                        t.getHistoryCount()
                ))
                .toList();
    }

    @Override
    public List<MonthlyMovementTotal> summarizeByMonth(UUID userId, LocalDate start, LocalDate end) {
        return movementRepository.summarizeByMonth(userId, start, end)
                .stream()
                .map(t -> new MonthlyMovementTotal(
                        t.getAno(),
                        t.getMes(),
                        t.getEntradas() != null ? t.getEntradas() : BigDecimal.ZERO,
                        t.getSaidas() != null ? t.getSaidas() : BigDecimal.ZERO
                ))
                .toList();
    }

    private Movement toDomain(MovementEntity entity) {
        return new Movement(
                entity.getId(),
                entity.getUser().getId(),
                entity.getDescricao(),
                entity.getValor(),
                entity.getTipo(),
                entity.getCategoria(),
                entity.getDataMovimentacao(),
                entity.getDataCadastro()
        );
    }
}
