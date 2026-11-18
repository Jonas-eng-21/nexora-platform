package br.com.nexora.matching.semantic;

import java.util.List;
import java.util.UUID;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Controle de acesso ao matching semântico ({@code nexora.matching.semantic.access}).
 * <p>
 * Existe por causa da camada GRATUITA da Gemini API, que usa o conteúdo enviado para melhorar produtos do Google e
 * pede que não se enviem dados pessoais. Com {@code restrictToAllowlist=true}, só as contas cujo <b>ID imutável</b> esteja em
 * {@code allowedUserIds} têm texto enviado ao provedor; todas as outras ficam no matching estruturado. Lista vazia com a
 * restrição ligada = ninguém (falha fechada).
 * <p>
 * Por que ID e não e-mail: o titular pode trocar o próprio e-mail ({@code PATCH /users/me}); com allowlist por e-mail, o
 * endereço liberado poderia ser registrado por outra pessoa e herdar o acesso. O ID (UUID) nunca é reatribuído.
 * Reversível por configuração: {@code restrictToAllowlist=false} (só com camada paga e termos de dados revisados).
 */
@ConfigurationProperties("nexora.matching.semantic.access")
public record SemanticAccessProperties(boolean restrictToAllowlist, List<String> allowedUserIds) {

	public SemanticAccessProperties {
		allowedUserIds = allowedUserIds == null ? List.of()
				: allowedUserIds.stream().map(v -> v == null ? "" : v.trim()).filter(v -> !v.isEmpty())
						.map(v -> UUID.fromString(v).toString()).distinct().toList(); // valor inválido: a aplicação não sobe
	}

	public java.util.Set<UUID> userIds() {
		return allowedUserIds.stream().map(UUID::fromString).collect(java.util.stream.Collectors.toUnmodifiableSet());
	}
}
