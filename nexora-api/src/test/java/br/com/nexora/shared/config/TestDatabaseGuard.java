package br.com.nexora.shared.config;

import java.util.List;
import java.util.regex.Pattern;

import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.test.context.ContextConfigurationAttributes;
import org.springframework.test.context.ContextCustomizer;
import org.springframework.test.context.ContextCustomizerFactory;
import org.springframework.test.context.MergedContextConfiguration;

/**
 * Trava dos testes automatizados: nenhum contexto Spring de teste sobe se o datasource não for um banco descartável
 * (nome terminando em "_test", como nexora_test). Impede que uma variável SPRING_DATASOURCE_URL herdada do shell
 * aponte a suíte para o banco de desenvolvimento ou de produção. Registrada em META-INF/spring.factories.
 */
public class TestDatabaseGuard implements ContextCustomizerFactory {

	private static final Pattern DISPOSABLE = Pattern.compile(".*/[A-Za-z0-9_]*_test([?;].*)?$");

	@Override
	public ContextCustomizer createContextCustomizer(Class<?> testClass,
			List<ContextConfigurationAttributes> configAttributes) {
		return new ContextCustomizer() {
			@Override
			public void customizeContext(ConfigurableApplicationContext context, MergedContextConfiguration config) {
				verify(context.getEnvironment().getProperty("spring.datasource.url"));
			}

			@Override
			public boolean equals(Object other) {
				return other != null && other.getClass() == getClass();
			}

			@Override
			public int hashCode() {
				return getClass().hashCode();
			}
		};
	}

	static void verify(String jdbcUrl) {
		if (jdbcUrl == null || jdbcUrl.isBlank() || jdbcUrl.startsWith("jdbc:h2:mem")) {
			return;
		}
		if (!DISPOSABLE.matcher(jdbcUrl).matches()) {
			throw new IllegalStateException(
					"Refusing to run tests against a non-disposable database (the name must end with _test, e.g. nexora_test)");
		}
	}
}
