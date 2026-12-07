package peres.lucas.apifinanceira.infrastructure.persistence.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import peres.lucas.apifinanceira.infrastructure.persistence.entity.MovementEntity;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.Optional;
import java.math.BigDecimal;
import org.springframework.data.domain.Pageable;
import peres.lucas.apifinanceira.domain.model.MovementType;

public interface MovementJpaRepository extends JpaRepository<MovementEntity, UUID> {

    Optional<MovementEntity> findByIdAndUser_Id(UUID id, UUID userId);

    interface Totals {
        MovementType getTipo();
        BigDecimal getTotal();
        BigDecimal getMonthTotal();
        long getMonthCount();
        long getHistoryCount();
    }

    interface MonthlyTotals {
        int getAno();
        int getMes();
        BigDecimal getEntradas();
        BigDecimal getSaidas();
    }

    @Query("select m.tipo as tipo, sum(m.valor) as total, "
            + "sum(case when m.dataMovimentacao >= :start then m.valor else 0 end) as monthTotal, "
            + "sum(case when m.dataMovimentacao >= :start then 1 else 0 end) as monthCount, "
            + "count(m) as historyCount from MovementEntity m "
            + "where m.user.id = :userId and m.dataMovimentacao < :end group by m.tipo")
    List<Totals> summarize(@Param("userId") UUID userId, @Param("start") LocalDate start,
                          @Param("end") LocalDate end);

    @Query("select movement from MovementEntity movement "
            + "where movement.user.id = :userId "
            + "and movement.dataMovimentacao >= :start and movement.dataMovimentacao < :end "
            + "order by movement.dataMovimentacao desc, movement.dataCadastro desc, movement.id desc")
    List<MovementEntity> findForMonth(@Param("userId") UUID userId,
                                      @Param("start") LocalDate start,
                                      @Param("end") LocalDate end, Pageable pageable);

    @Query("select year(m.dataMovimentacao) as ano, month(m.dataMovimentacao) as mes, "
            + "sum(case when m.tipo = peres.lucas.apifinanceira.domain.model.MovementType.ENTRADA then m.valor else 0 end) as entradas, "
            + "sum(case when m.tipo = peres.lucas.apifinanceira.domain.model.MovementType.SAIDA then m.valor else 0 end) as saidas "
            + "from MovementEntity m "
            + "where m.user.id = :userId and m.dataMovimentacao >= :start and m.dataMovimentacao < :end "
            + "group by year(m.dataMovimentacao), month(m.dataMovimentacao) "
            + "order by year(m.dataMovimentacao) asc, month(m.dataMovimentacao) asc")
    List<MonthlyTotals> summarizeByMonth(@Param("userId") UUID userId,
                                         @Param("start") LocalDate start,
                                         @Param("end") LocalDate end);
}
