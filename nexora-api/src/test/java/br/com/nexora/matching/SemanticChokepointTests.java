package br.com.nexora.matching;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Constructor;
import java.lang.reflect.Parameter;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

/**
 * Ponto único de elegibilidade: nenhuma outra classe pode alcançar o provedor de embeddings, o cache ou o serviço de
 * similaridade sem passar pelo MatchingService (onde a SemanticAccessPolicy é aplicada). Se alguém criar um caminho novo
 * (outro controller/serviço injetando esses componentes), este teste falha e obriga a revisar a política.
 */
@SpringBootTest
class SemanticChokepointTests {

	@Autowired
	private ApplicationContext context;

	private List<String> dependentsOf(String simpleName) throws Exception {
		List<String> found = new ArrayList<>();
		for (String name : context.getBeanDefinitionNames()) {
			Class<?> type = context.getType(name) == null ? null : org.springframework.util.ClassUtils.getUserClass(context.getType(name));
			if (type == null || !type.getName().startsWith("br.com.nexora")) {
				continue;
			}
			for (Constructor<?> constructor : type.getDeclaredConstructors()) {
				for (Parameter parameter : constructor.getParameters()) {
					if (parameter.getParameterizedType().getTypeName().contains(simpleName)) {
						found.add(type.getSimpleName());
					}
				}
			}
			for (var field : type.getDeclaredFields()) {
				if (field.getGenericType().getTypeName().contains(simpleName)) {
					found.add(type.getSimpleName());
				}
			}
		}
		return found.stream().distinct().sorted().toList();
	}

	@Test
	void onlyMatchingServiceReachesTheSimilarityService() throws Exception {
		assertThat(dependentsOf("SemanticSimilarityService")).containsExactly("MatchingService");
	}

	@Test
	void onlyTheSimilarityServiceReachesTheEmbeddingService() throws Exception {
		assertThat(dependentsOf("EmbeddingService")).containsExactly("SemanticSimilarityService");
	}

	@Test
	void onlyTheEmbeddingServiceReachesTheProviderAndTheCache() throws Exception {
		assertThat(dependentsOf("SemanticEmbeddingProvider")).containsExactlyInAnyOrder("EmbeddingService");
		assertThat(dependentsOf("EmbeddingStore")).containsExactlyInAnyOrder("EmbeddingService");
	}

	@Test
	void matchingServiceAppliesThePolicy() throws Exception {
		assertThat(dependentsOf("SemanticAccessPolicy")).contains("MatchingService");
	}
}
