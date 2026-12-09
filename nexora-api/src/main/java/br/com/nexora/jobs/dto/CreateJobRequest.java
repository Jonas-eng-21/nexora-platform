package br.com.nexora.jobs.dto;

import java.math.BigDecimal;
import java.util.Set;
import java.util.UUID;

import br.com.nexora.jobs.entity.JobLevel;
import br.com.nexora.jobs.entity.JobShift;
import br.com.nexora.jobs.entity.JobStatus;
import br.com.nexora.shared.domain.ProfessionalArea;
import br.com.nexora.shared.domain.WorkModel;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** A empresa dona não faz parte do contrato: ela vem do usuário autenticado. */
public record CreateJobRequest(
		@NotBlank @Size(max = 150) String title,
		@NotBlank @Size(max = 5000) String description,
		@Schema(description = "Área de atuação, do catálogo fixo (GET /api/v1/areas).")
		@NotNull ProfessionalArea area,
		@Size(max = 150) String location,
		@NotNull WorkModel workModel,
		@NotNull JobLevel level,
		@Schema(description = "Opcional; padrão OPEN.") JobStatus status,
		@Schema(description = "Turno (opcional). Informativo: não entra no cálculo de compatibilidade.") JobShift shift,
		@Schema(description = "Bolsa/salário mínimo em reais (opcional), até 2 casas decimais.")
		@DecimalMin("0.00") @Digits(integer = 8, fraction = 2) BigDecimal salaryMin,
		@Schema(description = "Bolsa/salário máximo em reais (opcional); não pode ser menor que o mínimo.")
		@DecimalMin("0.00") @Digits(integer = 8, fraction = 2) BigDecimal salaryMax,
		@Schema(description = "Duração em meses (opcional), de 1 a 60. Informativa: não entra no cálculo de compatibilidade.")
		// BigDecimal só para o Jackson não truncar 6.5 para 6 em silêncio: @Digits(fraction = 0) recusa fração.
		@Min(1) @Max(60) @Digits(integer = 2, fraction = 0) BigDecimal durationMonths,
		@Schema(description = "IDs do catálogo de competências. Ao menos uma.")
		@NotEmpty @Size(max = 30) Set<@NotNull UUID> requiredSkillIds,
		@Schema(description = "IDs do catálogo de competências. Não podem repetir as obrigatórias.")
		@Size(max = 30) Set<@NotNull UUID> desiredSkillIds) {
}

