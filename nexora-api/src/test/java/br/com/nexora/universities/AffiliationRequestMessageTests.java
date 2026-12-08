package br.com.nexora.universities;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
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

import br.com.nexora.shared.security.TokenService;
import br.com.nexora.users.entity.AccountStatus;
import br.com.nexora.users.entity.User;
import br.com.nexora.users.entity.UserRole;
import br.com.nexora.users.repository.UserRepository;
import jakarta.persistence.EntityManager;

/** Mensagem opcional do estudante no pedido de vínculo (Ponto 5, nível 3 da banca): informativa, sem efeito nas regras. */
@SpringBootTest
@Transactional
class AffiliationRequestMessageTests {

	private static final String AFFILIATIONS = "/api/v1/affiliations";

	@Autowired
	private WebApplicationContext context;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private TokenService tokenService;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private EntityManager entityManager;

	private MockMvc mockMvc;
	private User universityAccount;
	private UUID universityId;
	private User student;

	@BeforeEach
	void setUp() throws Exception {
		mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
		universityAccount = createUser(UserRole.UNIVERSITY);
		universityId = jdbcTemplate.queryForObject(
				"INSERT INTO universities (user_id, name, acronym) VALUES (?, 'UFAPE', 'UF') RETURNING id", UUID.class,
				universityAccount.getId());
		student = createUser(UserRole.STUDENT);
		as(student, put("/api/v1/students/me").contentType(MediaType.APPLICATION_JSON).content("{\"fullName\": \"Ana\"}"))
				.andExpect(status().isOk());
		entityManager.flush();
	}

	@Test
	void requestWithAMessageStoresItTrimmedAndEveryoneWhoMaySeeItSeesIt() throws Exception {
		String body = request("  Fui revogada por engano; já regularizei a matrícula.  ").andExpect(status().isCreated())
				.andExpect(jsonPath("$.requestMessage").value("Fui revogada por engano; já regularizei a matrícula."))
				.andExpect(jsonPath("$.status").value("PENDING"))
				.andReturn().getResponse().getContentAsString();
		String id = JsonPath.read(body, "$.id");
		entityManager.flush();
		assertThat(jdbcTemplate.queryForObject("SELECT request_message FROM university_affiliations WHERE id = ?::uuid", String.class, id))
				.isEqualTo("Fui revogada por engano; já regularizei a matrícula.");

		as(student, get(AFFILIATIONS + "/me")).andExpect(jsonPath("$[0].requestMessage").value("Fui revogada por engano; já regularizei a matrícula."));
		as(universityAccount, get(AFFILIATIONS + "/received?status=PENDING"))
				.andExpect(jsonPath("$.content[0].requestMessage").value("Fui revogada por engano; já regularizei a matrícula."));
		as(createUser(UserRole.ADMIN), get("/api/v1/admin/affiliations"))
				.andExpect(jsonPath("$.content[0].requestMessage").value("Fui revogada por engano; já regularizei a matrícula."));
	}

	@Test
	void requestWithoutOrWithABlankMessageHasNullEverywhere() throws Exception {
		as(student, post(AFFILIATIONS).contentType(MediaType.APPLICATION_JSON).content("{\"universityId\": \"%s\"}".formatted(universityId)))
				.andExpect(status().isCreated()).andExpect(jsonPath("$.requestMessage").value(nullValue()));
		as(universityAccount, get(AFFILIATIONS + "/received")).andExpect(jsonPath("$.content[0].requestMessage").value(nullValue()));
	}

	@Test
	void aBlankMessageIsStoredAsNull() throws Exception {
		request("   ").andExpect(status().isCreated()).andExpect(jsonPath("$.requestMessage").value(nullValue()));
	}

	@Test
	void messageUpTo500CharactersIsAcceptedAndLongerIsRejected() throws Exception {
		request("x".repeat(500)).andExpect(status().isCreated());
		User other = createStudent();
		request(other, "x".repeat(501)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
		entityManager.flush();
		assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM university_affiliations", Integer.class)).isEqualTo(1);
	}

	@Test
	void theMessageStaysAfterTheDecisionAndDoesNotChangeTheRules() throws Exception {
		String id = JsonPath.read(request("Peço a validação.").andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");

		as(universityAccount, post(AFFILIATIONS + "/" + id + "/approve").contentType(MediaType.APPLICATION_JSON).content("{}"))
				.andExpect(status().isOk()).andExpect(jsonPath("$.status").value("APPROVED"))
				.andExpect(jsonPath("$.requestMessage").value("Peço a validação."));
		as(student, get(AFFILIATIONS + "/me/eligibility")).andExpect(jsonPath("$.eligible").value(true));
		// A segunda solicitação continua barrada pela regra de sempre, com ou sem mensagem.
		request("Outra tentativa").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("AFFILIATION_ALREADY_APPROVED"));
	}

	private ResultActions request(String message) throws Exception {
		return request(student, message);
	}

	private ResultActions request(User user, String message) throws Exception {
		return as(user, post(AFFILIATIONS).contentType(MediaType.APPLICATION_JSON)
				.content("{\"universityId\": \"%s\", \"requestMessage\": \"%s\"}".formatted(universityId, message)));
	}

	private User createStudent() throws Exception {
		User other = createUser(UserRole.STUDENT);
		as(other, put("/api/v1/students/me").contentType(MediaType.APPLICATION_JSON).content("{\"fullName\": \"Bia\"}")).andExpect(status().isOk());
		entityManager.flush();
		return other;
	}

	private User createUser(UserRole role) {
		return userRepository.saveAndFlush(new User(UUID.randomUUID() + "@nexora.test", "hash", role, AccountStatus.ACTIVE));
	}

	private ResultActions as(User user, MockHttpServletRequestBuilder request) throws Exception {
		return mockMvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenService.issue(user)));
	}
}
