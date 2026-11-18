package br.com.nexora.matching;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import com.jayway.jsonpath.JsonPath;

import br.com.nexora.matching.semantic.FakeEmbeddingProvider;
import br.com.nexora.matching.semantic.SemanticTestConfig;
import br.com.nexora.shared.security.TokenService;
import br.com.nexora.users.entity.AccountStatus;
import br.com.nexora.users.entity.User;
import br.com.nexora.users.entity.UserRole;
import br.com.nexora.users.repository.UserRepository;

/** Falha fechada: restrição ligada e lista VAZIA = ninguém tem texto enviado ao provedor (ligar a flag não basta). */
@SpringBootTest(properties = {
		"nexora.matching.semantic.enabled=true",
		"nexora.matching.semantic.model=" + SemanticTestConfig.MODEL,
		"nexora.matching.semantic.dimensions=" + SemanticTestConfig.DIMENSIONS,
		"nexora.matching.semantic.access.restrict-to-allowlist=true",
		"nexora.matching.semantic.access.allowed-user-ids=",
		"GEMINI_API_KEY=test-key-not-real" })
@Import(SemanticTestConfig.class)
@Transactional
class SemanticAllowlistFailClosedTests {

	@Autowired private WebApplicationContext context;
	@Autowired private UserRepository userRepository;
	@Autowired private TokenService tokenService;
	@Autowired private JdbcTemplate jdbcTemplate;
	@Autowired private FakeEmbeddingProvider provider;
	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		provider.reset();
		mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
	}

	@Test
	void emptyAllowlistSendsNothingToTheProvider() throws Exception {
		UUID java = jdbcTemplate.queryForObject("SELECT id FROM skills WHERE normalized_name = ?", UUID.class, "java");
		User company = userRepository.saveAndFlush(new User(UUID.randomUUID() + "@c.test", "hash", UserRole.COMPANY, AccountStatus.ACTIVE));
		as(company, put("/api/v1/companies/me").contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"E\"}")).andExpect(status().isOk());
		String job = JsonPath.read(as(company, post("/api/v1/jobs").contentType(MediaType.APPLICATION_JSON).content("""
				{"title": "Vaga", "description": "Descricao", "area": "BACKEND", "location": "Recife - PE",
				 "workModel": "HYBRID", "level": "INTERNSHIP", "requiredSkillIds": ["%s"]}
				""".formatted(java))).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
		User student = userRepository.saveAndFlush(new User(UUID.randomUUID() + "@s.test", "hash", UserRole.STUDENT, AccountStatus.ACTIVE));
		as(student, put("/api/v1/students/me").contentType(MediaType.APPLICATION_JSON)
				.content("{\"fullName\": \"Ana\", \"location\": \"Recife, PE\", \"summary\": \"Java\"}")).andExpect(status().isOk());
		as(student, put("/api/v1/students/me/resume").contentType(MediaType.APPLICATION_JSON).content("{\"interestAreas\": [\"BACKEND\"]}")).andExpect(status().isOk());
		as(student, put("/api/v1/students/me/skills").contentType(MediaType.APPLICATION_JSON).content("{\"skillIds\": [\"" + java + "\"]}")).andExpect(status().isOk());

		as(student, get("/api/v1/matching/jobs/" + job)).andExpect(status().isOk())
				.andExpect(jsonPath("$.match.scoreType").value("STRUCTURED"));
		as(student, get("/api/v1/matching/jobs")).andExpect(status().isOk());
		assertThat(provider.calls()).isEmpty();
	}

	private ResultActions as(User user, MockHttpServletRequestBuilder request) throws Exception {
		return mockMvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenService.issue(user)));
	}
}
