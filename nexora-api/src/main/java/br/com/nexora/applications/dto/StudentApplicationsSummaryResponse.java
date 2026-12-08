package br.com.nexora.applications.dto;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import br.com.nexora.applications.entity.ApplicationStatus;
import io.swagger.v3.oas.annotations.media.Schema;

/** Indicadores das candidaturas do estudante autenticado. */
public record StudentApplicationsSummaryResponse(
		@Schema(description = "Candidaturas enviadas, em qualquer andamento") long totalApplications,
		@Schema(description = "Candidaturas em andamento: Enviada + Em análise") long inProgressCount,
		@Schema(description = "Candidaturas por andamento; todos os andamentos aparecem, com 0 quando não há")
		Map<ApplicationStatus, Long> applicationsByStatus) {

	public static StudentApplicationsSummaryResponse of(List<ApplicationStatusCount> counts) {
		Map<ApplicationStatus, Long> byStatus = new EnumMap<>(ApplicationStatus.class);
		for (ApplicationStatus status : ApplicationStatus.values()) {
			byStatus.put(status, 0L);
		}
		counts.forEach(c -> byStatus.merge(c.status(), c.count(), Long::sum));
		long total = byStatus.values().stream().mapToLong(Long::longValue).sum();
		long inProgress = byStatus.get(ApplicationStatus.SUBMITTED) + byStatus.get(ApplicationStatus.IN_REVIEW);
		return new StudentApplicationsSummaryResponse(total, inProgress, byStatus);
	}
}
