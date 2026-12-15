package peres.lucas.apifinanceira.adapter.web.controller;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import peres.lucas.apifinanceira.application.dto.GoalAmountOperationRequestDto;
import peres.lucas.apifinanceira.application.dto.GoalRequestDto;
import peres.lucas.apifinanceira.application.dto.GoalResponseDto;
import peres.lucas.apifinanceira.application.usecase.GoalUseCase;
import peres.lucas.apifinanceira.infrastructure.config.ApiPaths;

import java.security.Principal;
import java.util.List;
import java.util.UUID;

@Tag(name = "Metas", description = "Controle de metas financeiras (cofrinhos) do usuário autenticado")
@SecurityRequirement(name = "cookieAuth")
@RestController
@RequestMapping(ApiPaths.GOALS)
public class GoalController {

    private final GoalUseCase goalUseCase;

    public GoalController(GoalUseCase goalUseCase) {
        this.goalUseCase = goalUseCase;
    }

    @GetMapping
    public List<GoalResponseDto> listar(Principal principal) {
        return goalUseCase.listar(principal.getName());
    }

    @PostMapping
    public ResponseEntity<GoalResponseDto> criar(@Valid @RequestBody GoalRequestDto request,
                                                 Principal principal) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(goalUseCase.criar(request, principal.getName()));
    }

    @PutMapping("/{id}")
    public GoalResponseDto atualizar(@PathVariable UUID id,
                                     @Valid @RequestBody GoalRequestDto request,
                                     Principal principal) {
        return goalUseCase.atualizar(id, request, principal.getName());
    }

    @PatchMapping("/{id}/aportar")
    public GoalResponseDto aportar(@PathVariable UUID id,
                                   @Valid @RequestBody GoalAmountOperationRequestDto request,
                                   Principal principal) {
        return goalUseCase.aportar(id, request, principal.getName());
    }

    @PatchMapping("/{id}/resgatar")
    public GoalResponseDto resgatar(@PathVariable UUID id,
                                    @Valid @RequestBody GoalAmountOperationRequestDto request,
                                    Principal principal) {
        return goalUseCase.resgatar(id, request, principal.getName());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> excluir(@PathVariable UUID id, Principal principal) {
        goalUseCase.excluir(id, principal.getName());
        return ResponseEntity.noContent().build();
    }
}
