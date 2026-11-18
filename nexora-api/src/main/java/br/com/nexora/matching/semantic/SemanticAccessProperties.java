package br.com.nexora.matching.semantic;

import java.util.List;
import java.util.Locale;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Controle de acesso ao matching semântico ({@code nexora.matching.semantic.access}).
 * <p>
 * Existe por causa da camada GRATUITA da Gemini API, que usa o conteúdo enviado para melhorar produtos do Google e
 * pede que não se enviem dados pessoais. Com {@code restrictToAllowlist=true}, só contas cujo e-mail esteja em
 * {@code allowedEmails} (e-mails exatos, sem diferenciar maiúsculas) têm texto enviado ao provedor; todas as outras ficam
 * no matching estruturado. Lista vazia com a restrição ligada = ninguém (falha fechada). Para voltar ao comportamento
 * geral (ex.: camada paga e termos revisados), basta {@code restrictToAllowlist=false}: é reversível por configuração.
 */
@ConfigurationProperties("nexora.matching.semantic.access")
public record SemanticAccessProperties(boolean restrictToAllowlist, List<String> allowedEmails) {

	public SemanticAccessProperties {
		allowedEmails = allowedEmails == null ? List.of()
				: allowedEmails.stream().map(e -> e == null ? "" : e.trim().toLowerCase(Locale.ROOT))
						.filter(e -> !e.isEmpty()).distinct().toList();
	}
}
