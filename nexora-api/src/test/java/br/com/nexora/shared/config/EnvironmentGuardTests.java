package br.com.nexora.shared.config;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class EnvironmentGuardTests {

	@Test
	void matchingEnvironmentsStart() {
		assertThatCode(() -> EnvironmentGuard.verify(true, "production")).doesNotThrowAnyException();
		assertThatCode(() -> EnvironmentGuard.verify(false, "development")).doesNotThrowAnyException();
	}

	@Test
	void undeclaredEnvironmentIsNotChecked() {
		assertThatCode(() -> EnvironmentGuard.verify(false, "")).doesNotThrowAnyException();
		assertThatCode(() -> EnvironmentGuard.verify(true, null)).doesNotThrowAnyException();
	}

	@Test
	void productionVariablesWithoutProdProfileAreRefused() {
		assertThatThrownBy(() -> EnvironmentGuard.verify(false, "production"))
				.isInstanceOf(IllegalStateException.class).hasMessageContaining("mismatch");
	}

	@Test
	void developmentVariablesWithProdProfileAreRefused() {
		assertThatThrownBy(() -> EnvironmentGuard.verify(true, "development"))
				.isInstanceOf(IllegalStateException.class).hasMessageContaining("mismatch");
	}

	@Test
	void unknownValuesAreRefused() {
		assertThatThrownBy(() -> EnvironmentGuard.verify(true, "staging")).isInstanceOf(IllegalStateException.class);
	}
}
