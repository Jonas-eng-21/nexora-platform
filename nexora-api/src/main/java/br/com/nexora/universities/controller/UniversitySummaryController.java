package br.com.nexora.universities.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.nexora.shared.security.AuthenticatedUser;
import br.com.nexora.universities.dto.UniversityAffiliationsSummaryResponse;
import br.com.nexora.universities.service.UniversitySummaryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/v1/universities/me/summary")
@PreAuthorize("hasRole('UNIVERSITY')")
@Tag(name = "Universidade")
public class UniversitySummaryController {

	private final UniversitySummaryService universitySummaryService;

	public UniversitySummaryController(UniversitySummaryService universitySummaryService) {
		this.universitySummaryService = universitySummaryService;
	}

	@GetMapping
	@Operation(summary = "Indicadores dos vínculos da própria universidade",
			description = "Total e distribuição por situação (pendente, aprovado, rejeitado, revogado) dos vínculos "
					+ "endereçados à instituição autenticada. Não inclui dados de candidaturas dos estudantes.")
	public UniversityAffiliationsSummaryResponse summary(
			@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser principal) {
		return universitySummaryService.summarize(principal.id());
	}
}
