package br.com.nexora.jobs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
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

/** Duração em meses da vaga (Ponto 4 da banca): campo opcional, filtro "até N meses" e compatibilidade com vagas antigas. */
@SpringBootTest
@Transactional
class JobDurationTests {

	private static final String JOBS = "/api/v1/jobs";
	private static final String PUBLIC = "/api/v1/public/jobs";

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
	private UUID java;
	private UUID docker;
	private User company;
	private User student;

	@BeforeEach
	void setUp() throws Exception {
		mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
		java = skillId("java");
		docker = skillId("docker");
		company = createCompany("Tech Garanhuns");
		student = createUser(UserRole.STUDENT);
	}

	@Test
	void companyCreatesAJobWithADurationAndReadsItBackEverywhere() throws Exception {
		String id = publish("Com duração", ", \"durationMonths\": 6");

		as(company, get(JOBS + "/" + id)).andExpect(status().isOk()).andExpect(jsonPath("$.durationMonths").value(6));
		as(student, get(JOBS)).andExpect(jsonPath("$.content[0].durationMonths").value(6));
	}

	@Test
	void jobsWithoutADurationStillWorkAndExposeNull() throws Exception {
		String id = publish("Sem duração", "");

		as(company, get(JOBS + "/" + id)).andExpect(status().isOk()).andExpect(jsonPath("$.durationMonths").value(nullValue()));
	}

	@Test
	void updatingReplacesTheDurationAndOmittingItClearsIt() throws Exception {
		String id = publish("Vaga", ", \"durationMonths\": 12");

		as(company, put(JOBS + "/" + id).contentType(MediaType.APPLICATION_JSON).content(body("Vaga", ", \"durationMonths\": 3")))
				.andExpect(status().isOk()).andExpect(jsonPath("$.durationMonths").value(3));
		as(company, put(JOBS + "/" + id).contentType(MediaType.APPLICATION_JSON).content(body("Vaga", "")))
				.andExpect(status().isOk()).andExpect(jsonPath("$.durationMonths").value(nullValue()));
	}

	@Test
	void rejectsZeroNegativeTooLongAndNonIntegerDurations() throws Exception {
		create(", \"durationMonths\": 0").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
		create(", \"durationMonths\": -3").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
		create(", \"durationMonths\": 61").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
		create(", \"durationMonths\": 6.5").andExpect(status().isBadRequest());
		create(", \"durationMonths\": 1").andExpect(status().isCreated());
		create(", \"durationMonths\": 60").andExpect(status().isCreated());
	}

	@Test
	void databaseRejectsAZeroOrNegativeDuration() throws Exception {
		String id = publish("Vaga", "");
		entityManager.flush();
		assertThrows(DataIntegrityViolationException.class,
				() -> jdbcTemplate.update("UPDATE jobs SET duration_months = 0 WHERE id = ?::uuid", id));
	}

	@Test
	void filtersByMaximumDurationAndLeavesOutJobsWithoutOne() throws Exception {
		publish("Três meses", ", \"durationMonths\": 3");
		publish("Seis meses", ", \"durationMonths\": 6");
		publish("Doze meses", ", \"durationMonths\": 12");
		publish("Sem duração", "");

		assertEquals(4, titles(JOBS).size());
		assertEquals(List.of("Seis meses", "Três meses"), sorted(titles(JOBS + "?maxDurationMonths=6")));
		assertEquals(List.of("Três meses"), titles(JOBS + "?maxDurationMonths=5"));
		assertEquals(List.of("Doze meses", "Seis meses", "Três meses"), sorted(titles(JOBS + "?maxDurationMonths=12")));
		assertEquals(List.of(), titles(JOBS + "?maxDurationMonths=2"));
	}

	@Test
	void combinesTheDurationFilterWithShiftStipendAndSkill() throws Exception {
		publish("Java curta manhã", ", \"durationMonths\": 4, \"shift\": \"MORNING\", \"salaryMax\": 1500", java);
		publish("Java longa manhã", ", \"durationMonths\": 12, \"shift\": \"MORNING\", \"salaryMax\": 1500", java);
		publish("Docker curta manhã", ", \"durationMonths\": 4, \"shift\": \"MORNING\", \"salaryMax\": 1500", docker);

		assertEquals(List.of("Java curta manhã"), titles(JOBS + "?maxDurationMonths=6&shift=MORNING&minSalary=1000&skillId=" + java));
		assertEquals(List.of("Docker curta manhã", "Java curta manhã"), sorted(titles(JOBS + "?maxDurationMonths=6&shift=MORNING")));
	}

	@Test
	void publicCatalogExposesAndFiltersTheDurationWithoutLeakingInternalData() throws Exception {
		String id = publish("Pública", ", \"durationMonths\": 6");
		publish("Pública sem dados", "");

		mockMvc.perform(get(PUBLIC + "?maxDurationMonths=6")).andExpect(status().isOk())
				.andExpect(jsonPath("$.content.length()").value(1))
				.andExpect(jsonPath("$.content[0].title").value("Pública"))
				.andExpect(jsonPath("$.content[0].durationMonths").value(6))
				.andExpect(jsonPath("$.content[0].companyId").doesNotExist())
				.andExpect(jsonPath("$.content[0].status").doesNotExist());
		mockMvc.perform(get(PUBLIC)).andExpect(jsonPath("$.content.length()").value(2));
		mockMvc.perform(get(PUBLIC + "/" + id)).andExpect(status().isOk())
				.andExpect(jsonPath("$.durationMonths").value(6))
				.andExpect(jsonPath("$.company.id").doesNotExist());
	}

	@Test
	void theDurationNeverChangesTheMatchScore() throws Exception {
		as(student, put("/api/v1/students/me").contentType(MediaType.APPLICATION_JSON).content("{\"fullName\": \"Ana\"}")).andExpect(status().isOk());
		as(student, put("/api/v1/students/me/skills").contentType(MediaType.APPLICATION_JSON).content("{\"skillIds\": [\"%s\"]}".formatted(java)))
				.andExpect(status().isOk());
		String plain = publish("Igual", "");
		String withData = publish("Igual", ", \"durationMonths\": 24");

		int a = JsonPath.read(as(student, get("/api/v1/matching/jobs/" + plain)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), "$.match.score");
		int b = JsonPath.read(as(student, get("/api/v1/matching/jobs/" + withData)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), "$.match.score");
		assertEquals(a, b);
	}

	private List<String> titles(String url) throws Exception {
		String body = as(student, get(url)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
		return JsonPath.read(body, "$.content[*].title");
	}

	private static List<String> sorted(List<String> values) {
		return values.stream().sorted().toList();
	}

	private ResultActions create(String extra) throws Exception {
		return as(company, post(JOBS).contentType(MediaType.APPLICATION_JSON).content(body("Teste", extra)));
	}

	private String publish(String title, String extra) throws Exception {
		return publish(title, extra, java);
	}

	private String publish(String title, String extra, UUID skill) throws Exception {
		String response = as(company, post(JOBS).contentType(MediaType.APPLICATION_JSON).content(body(title, extra, skill)))
				.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		return JsonPath.read(response, "$.id");
	}

	private String body(String title, String extra) {
		return body(title, extra, java);
	}

	private String body(String title, String extra, UUID skill) {
		return """
				{"title": "%s", "description": "Descrição da vaga.", "area": "BACKEND", "location": null,
				 "workModel": "REMOTE", "level": "INTERNSHIP", "requiredSkillIds": ["%s"], "desiredSkillIds": []%s}
				""".formatted(title, skill, extra);
	}

	private UUID skillId(String normalizedName) {
		return jdbcTemplate.queryForObject("SELECT id FROM skills WHERE normalized_name = ?", UUID.class, normalizedName);
	}

	private User createUser(UserRole role) {
		return userRepository.saveAndFlush(new User(UUID.randomUUID() + "@nexora.test", "hash", role, AccountStatus.ACTIVE));
	}

	private User createCompany(String name) throws Exception {
		User owner = createUser(UserRole.COMPANY);
		as(owner, put("/api/v1/companies/me").contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"%s\"}".formatted(name)))
				.andExpect(status().isOk());
		return owner;
	}

	private ResultActions as(User user, MockHttpServletRequestBuilder request) throws Exception {
		return mockMvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenService.issue(user)));
	}
}
