package br.com.nexora.applications.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.nexora.applications.dto.StudentApplicationsSummaryResponse;
import br.com.nexora.applications.service.StudentSummaryService;
import br.com.nexora.shared.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/v1/students/me/summary")
@PreAuthorize("hasRole('STUDENT')")
@Tag(name = "Candidaturas")
public class StudentSummaryController {

	private final StudentSummaryService studentSummaryService;

	public StudentSummaryController(StudentSummaryService studentSummaryService) {
		this.studentSummaryService = studentSummaryService;
	}

	@GetMapping
	@Operation(summary = "Indicadores das próprias candidaturas",
			description = "Total, em andamento (Enviada + Em análise) e distribuição por andamento. Só conta as "
					+ "candidaturas do estudante autenticado; sem perfil ou sem candidaturas, tudo zero.")
	public StudentApplicationsSummaryResponse summary(
			@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser principal) {
		return studentSummaryService.summarize(principal.id());
	}
}
