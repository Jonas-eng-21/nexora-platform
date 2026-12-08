package br.com.nexora.universities.dto;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import br.com.nexora.universities.entity.AffiliationStatus;
import io.swagger.v3.oas.annotations.media.Schema;

/** Indicadores dos vínculos acadêmicos da universidade autenticada. Não traz dados de candidaturas. */
public record UniversityAffiliationsSummaryResponse(
		@Schema(description = "Vínculos da instituição, em qualquer situação") long totalAffiliations,
		@Schema(description = "Vínculos por situação; todas aparecem, com 0 quando não há")
		Map<AffiliationStatus, Long> affiliationsByStatus) {

	public static UniversityAffiliationsSummaryResponse of(List<AffiliationStatusCount> counts) {
		Map<AffiliationStatus, Long> byStatus = new EnumMap<>(AffiliationStatus.class);
		for (AffiliationStatus status : AffiliationStatus.values()) {
			byStatus.put(status, 0L);
		}
		counts.forEach(c -> byStatus.merge(c.status(), c.count(), Long::sum));
		return new UniversityAffiliationsSummaryResponse(byStatus.values().stream().mapToLong(Long::longValue).sum(), byStatus);
	}
}
