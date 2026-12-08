package br.com.nexora.applications.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.nexora.applications.dto.CompanySummaryResponse;
import br.com.nexora.applications.service.CompanySummaryService;
import br.com.nexora.shared.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/v1/companies/me/summary")
@PreAuthorize("hasRole('COMPANY')")
@Tag(name = "Empresa")
public class CompanySummaryController {

	private final CompanySummaryService companySummaryService;

	public CompanySummaryController(CompanySummaryService companySummaryService) {
		this.companySummaryService = companySummaryService;
	}

	@GetMapping
	@Operation(summary = "Indicadores da própria empresa",
			description = "Vagas abertas, candidaturas por andamento e taxa de aprovação (aprovadas / decididas, "
					+ "só entre aprovadas e rejeitadas; nula sem decisões). Considera só vagas não excluídas da "
					+ "empresa autenticada. Empresa sem perfil recebe zeros.")
	public CompanySummaryResponse summary(
			@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser principal) {
		return companySummaryService.summarize(principal.id());
	}
}
