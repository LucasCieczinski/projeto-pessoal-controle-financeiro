package peres.lucas.apifinanceira.adapter.web.controller;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import peres.lucas.apifinanceira.infrastructure.config.ApiPaths;
import peres.lucas.apifinanceira.application.dto.CreateMovementRequestDto;
import peres.lucas.apifinanceira.application.dto.MovementHistoryResponseDto;
import peres.lucas.apifinanceira.application.dto.MovementResponseDto;
import peres.lucas.apifinanceira.application.dto.MovementSummaryDto;
import peres.lucas.apifinanceira.domain.exception.InvalidRequestException;
import peres.lucas.apifinanceira.application.usecase.MovementUseCase;

import java.security.Principal;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.UUID;

@Tag(name = "Movimentações", description = "CRUD de entradas e saídas do usuário autenticado")
@SecurityRequirement(name = "cookieAuth")
@RestController
@RequestMapping(ApiPaths.MOVEMENTS)
public class MovementController {

    private final MovementUseCase movementUseCase;

    public MovementController(MovementUseCase movementUseCase) {
        this.movementUseCase = movementUseCase;
    }

    @GetMapping
    public List<MovementResponseDto> findForMonth(@RequestParam(defaultValue = "") String mes, Principal principal) {
        return movementUseCase.findForMonth(principal.getName(), parseMonth(mes));
    }

    @GetMapping("/resumo")
    public MovementSummaryDto summary(@RequestParam(defaultValue = "") String mes, Principal principal) {
        return movementUseCase.summary(principal.getName(), parseMonth(mes));
    }

    @GetMapping("/historico")
    public MovementHistoryResponseDto history(
            @RequestParam(required = false) String mes,
            @RequestParam(defaultValue = "12") int meses,
            Principal principal) {
        YearMonth referencia = (mes == null || mes.isBlank()) ? null : parseMonth(mes);
        return movementUseCase.historicoMensal(referencia, meses, principal.getName());
    }

    @PutMapping("/{id}")
    public MovementResponseDto update(@PathVariable UUID id, @Valid @RequestBody CreateMovementRequestDto request,
                                      Principal principal) {
        return movementUseCase.update(principal.getName(), id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id, Principal principal) {
        movementUseCase.delete(principal.getName(), id);
        return ResponseEntity.noContent().build();
    }

    private YearMonth parseMonth(String mes) {
        try {
            if (!mes.matches("[0-9]{4}-(0[1-9]|1[0-2])") || mes.startsWith("0000")) {
                throw new InvalidRequestException("Informe um mês válido no formato AAAA-MM");
            }
            return YearMonth.parse(mes);
        } catch (DateTimeParseException e) {
            throw new InvalidRequestException("Informe um mês válido no formato AAAA-MM");
        }
    }

    @PostMapping
    public ResponseEntity<MovementResponseDto> create(@Valid @RequestBody CreateMovementRequestDto request,
                                                       Principal principal) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(movementUseCase.create(principal.getName(), request));
    }
}
