package br.com.nexora.shared.config;

import java.util.Arrays;

import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * Trava de isolamento entre ambientes: se NEXORA_ENV foi informado, ele precisa combinar com o perfil Spring ativo.
 * Um container de desenvolvimento que receba por engano as variáveis de produção (ou o contrário) não sobe, em vez de
 * operar contra o banco errado. Sem NEXORA_ENV (testes, execução local simples) a trava não se aplica; o compose.prod.yaml
 * e o compose.yaml sempre o definem.
 */
@Component
public class EnvironmentGuard {

	public EnvironmentGuard(Environment environment) {
		verify(Arrays.asList(environment.getActiveProfiles()).contains("prod"),
				environment.getProperty("NEXORA_ENV", ""));
	}

	static void verify(boolean prodProfileActive, String declaredEnvironment) {
		String declared = declaredEnvironment == null ? "" : declaredEnvironment.trim();
		if (declared.isEmpty()) {
			return;
		}
		boolean declaresProduction = declared.equals("production");
		if (!declaresProduction && !declared.equals("development")) {
			throw new IllegalStateException("NEXORA_ENV must be 'development' or 'production'");
		}
		if (declaresProduction != prodProfileActive) {
			throw new IllegalStateException("Environment mismatch: NEXORA_ENV=" + declared
					+ " but the Spring 'prod' profile is " + (prodProfileActive ? "active" : "not active")
					+ "; refusing to start to protect the other environment's data");
		}
	}
}
