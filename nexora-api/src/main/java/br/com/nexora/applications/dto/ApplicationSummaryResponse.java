package br.com.nexora.applications.dto;

import java.time.Instant;
import java.util.UUID;

import br.com.nexora.applications.entity.Application;
import br.com.nexora.applications.entity.ApplicationStatus;
import br.com.nexora.applications.entity.ResumeType;
import br.com.nexora.applications.entity.SuspensionReason;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Item da lista de candidaturas do estudante. De propósito, não traz o snapshot nem dados do PDF: o documento
 * enviado é lido em {@code GET /api/v1/applications/{id}/resume}. Montado dentro da transação.
 */
public record ApplicationSummaryResponse(UUID id, UUID jobId, String jobTitle, String companyName,
		ApplicationStatus status, ResumeType resumeType,
		@Schema(description = "Quando a candidatura foi enviada") Instant appliedAt, Instant updatedAt,
		@Schema(description = "Causa da suspensão automática; nulo se a candidatura não está suspensa")
		SuspensionReason suspensionReason,
		@Schema(description = "Quando a candidatura foi suspensa; nulo se não está suspensa") Instant suspendedAt,
		@Schema(description = "Motivo informado pela empresa ao rejeitar; nulo se não foi rejeitada ou sem motivo. "
				+ "Motivos de outras mudanças de andamento não são expostos ao estudante")
		String statusReason,
		@Schema(description = "Nota estruturada (0 a 100) calculada no momento do envio; nula em candidaturas "
				+ "anteriores ao registro ou quando o currículo-base não tinha dados para comparar. "
				+ "É um registro daquele instante, não a nota atual")
		Integer matchScoreAtApplication) {

	public static ApplicationSummaryResponse from(Application application) {
		return new ApplicationSummaryResponse(application.getId(), application.getJob().getId(),
				application.getJob().getTitle(), application.getJob().getCompany().getName(),
				application.getStatus(), application.getResumeType(), application.getCreatedAt(),
				application.getUpdatedAt(), application.getSuspensionReason(), application.getSuspendedAt(),
				application.getStatus() == ApplicationStatus.REJECTED ? application.getStatusReason() : null,
				application.getMatchScoreAtApplication());
	}
}
