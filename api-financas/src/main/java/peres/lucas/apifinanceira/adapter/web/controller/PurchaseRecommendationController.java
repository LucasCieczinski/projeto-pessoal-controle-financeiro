package peres.lucas.apifinanceira.adapter.web.controller;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import peres.lucas.apifinanceira.application.dto.PurchaseSimulationRequestDto;
import peres.lucas.apifinanceira.application.dto.PurchaseSimulationResponseDto;
import peres.lucas.apifinanceira.application.dto.RecommendationOverviewResponseDto;
import peres.lucas.apifinanceira.application.usecase.PurchaseRecommendationUseCase;
import peres.lucas.apifinanceira.infrastructure.config.ApiPaths;

import java.security.Principal;

@Tag(name = "Recomendações de Compra", description = "Motor determinístico de análise de capacidade financeira e simulação de compras")
@SecurityRequirement(name = "cookieAuth")
@RestController
@RequestMapping(ApiPaths.RECOMMENDATIONS)
public class PurchaseRecommendationController {

    private final PurchaseRecommendationUseCase purchaseRecommendationUseCase;

    public PurchaseRecommendationController(PurchaseRecommendationUseCase purchaseRecommendationUseCase) {
        this.purchaseRecommendationUseCase = purchaseRecommendationUseCase;
    }

    @GetMapping("/panorama")
    public RecommendationOverviewResponseDto obterPanorama(Principal principal) {
        return purchaseRecommendationUseCase.obterPanorama(principal.getName());
    }

    @PostMapping("/simular")
    public PurchaseSimulationResponseDto simular(@Valid @RequestBody PurchaseSimulationRequestDto request,
                                                 Principal principal) {
        return purchaseRecommendationUseCase.simular(request, principal.getName());
    }
}
