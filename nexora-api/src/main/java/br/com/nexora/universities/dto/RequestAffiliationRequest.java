package br.com.nexora.universities.dto;

import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record RequestAffiliationRequest(@NotNull UUID universityId,
		@Schema(description = "Mensagem opcional para a universidade, até 500 caracteres. Informativa: não altera "
				+ "nenhuma regra de análise.")
		@Size(max = 500) String requestMessage) {
}
