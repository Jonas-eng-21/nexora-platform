package br.com.nexora.applications.dto;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import br.com.nexora.applications.entity.ApplicationStatus;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Indicadores da empresa autenticada. Todos os números são calculados no backend com o mesmo critério: vagas não
 * excluídas da própria empresa.
 */
public record CompanySummaryResponse(
		@Schema(description = "Vagas abertas e não excluídas") long openJobsCount,
		@Schema(description = "Candidaturas recebidas, em qualquer andamento") long totalApplications,
		@Schema(description = "Candidaturas por andamento; todos os andamentos aparecem, com 0 quando não há")
		Map<ApplicationStatus, Long> applicationsByStatus,
		@Schema(description = "Candidaturas aprovadas") long approvedCount,
		@Schema(description = "Candidaturas decididas: aprovadas + rejeitadas") long decidedCount,
		@Schema(description = "Aprovadas / decididas, em %, arredondado; nulo quando nenhuma foi decidida")
		Integer approvalRatePercent) {

	public static CompanySummaryResponse of(long openJobsCount, List<ApplicationStatusCount> counts) {
		Map<ApplicationStatus, Long> byStatus = new EnumMap<>(ApplicationStatus.class);
		for (ApplicationStatus status : ApplicationStatus.values()) {
			byStatus.put(status, 0L);
		}
		counts.forEach(c -> byStatus.merge(c.status(), c.count(), Long::sum));
		long total = byStatus.values().stream().mapToLong(Long::longValue).sum();
		long approved = byStatus.get(ApplicationStatus.APPROVED);
		long decided = approved + byStatus.get(ApplicationStatus.REJECTED);
		Integer rate = decided == 0 ? null : (int) Math.round(100.0 * approved / decided);
		return new CompanySummaryResponse(openJobsCount, total, byStatus, approved, decided, rate);
	}
}
