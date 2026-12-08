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

/** Turno e bolsa/salário da vaga (Ponto 4 da banca): campos opcionais, filtros e compatibilidade com vagas antigas. */
@SpringBootTest
@Transactional
class JobShiftAndStipendTests {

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
	void companyCreatesAJobWithShiftAndStipendAndReadsItBackEverywhere() throws Exception {
		String id = publish("Com turno e bolsa", ", \"shift\": \"MORNING\", \"salaryMin\": 1000.50, \"salaryMax\": 1500");

		as(company, get(JOBS + "/" + id)).andExpect(status().isOk())
				.andExpect(jsonPath("$.shift").value("MORNING"))
				.andExpect(jsonPath("$.salaryMin").value(1000.50))
				.andExpect(jsonPath("$.salaryMax").value(1500.0));
		as(student, get(JOBS)).andExpect(jsonPath("$.content[0].shift").value("MORNING"))
				.andExpect(jsonPath("$.content[0].salaryMin").value(1000.50));
	}

	@Test
	void jobsWithoutTheNewFieldsStillWorkAndExposeNulls() throws Exception {
		String id = publish("Sem turno nem bolsa", "");

		as(company, get(JOBS + "/" + id)).andExpect(status().isOk())
				.andExpect(jsonPath("$.shift").value(nullValue()))
				.andExpect(jsonPath("$.salaryMin").value(nullValue()))
				.andExpect(jsonPath("$.salaryMax").value(nullValue()));
	}

	@Test
	void updatingReplacesShiftAndStipendAndOmittingThemClearsThem() throws Exception {
		String id = publish("Vaga", ", \"shift\": \"EVENING\", \"salaryMin\": 900");

		as(company, put(JOBS + "/" + id).contentType(MediaType.APPLICATION_JSON).content(body("Vaga", ", \"shift\": \"FLEXIBLE\", \"salaryMax\": 2000")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.shift").value("FLEXIBLE"))
				.andExpect(jsonPath("$.salaryMin").value(nullValue()))
				.andExpect(jsonPath("$.salaryMax").value(2000.0));
		as(company, put(JOBS + "/" + id).contentType(MediaType.APPLICATION_JSON).content(body("Vaga", "")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.shift").value(nullValue()))
				.andExpect(jsonPath("$.salaryMax").value(nullValue()));
	}

	@Test
	void rejectsAnInvertedRangeANegativeValueAnUnknownShiftAndTooManyDecimals() throws Exception {
		create(", \"salaryMin\": 2000, \"salaryMax\": 1000").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_SALARY_RANGE"));
		create(", \"salaryMin\": -1").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
		create(", \"salaryMin\": 100.123").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
		create(", \"shift\": \"NIGHT\"").andExpect(status().isBadRequest());
		create(", \"salaryMin\": 1000, \"salaryMax\": 1000").andExpect(status().isCreated());
	}

	@Test
	void databaseRejectsInvertedOrNegativeStipends() throws Exception {
		String id = publish("Vaga", "");
		entityManager.flush();
		assertThrows(DataIntegrityViolationException.class,
				() -> jdbcTemplate.update("UPDATE jobs SET salary_min = 2000, salary_max = 1000 WHERE id = ?::uuid", id));
	}

	@Test
	void databaseRejectsANegativeStipend() throws Exception {
		String id = publish("Vaga", "");
		entityManager.flush();
		assertThrows(DataIntegrityViolationException.class,
				() -> jdbcTemplate.update("UPDATE jobs SET salary_min = -5 WHERE id = ?::uuid", id));
	}

	@Test
	void filtersByShiftAndLeavesOutJobsWithoutShift() throws Exception {
		publish("Manhã", ", \"shift\": \"MORNING\"");
		publish("Noite", ", \"shift\": \"EVENING\"");
		publish("Sem turno", "");

		assertEquals(List.of("Manhã"), titles(JOBS + "?shift=MORNING"));
		assertEquals(3, titles(JOBS).size());
		as(student, get(JOBS + "?shift=NIGHT")).andExpect(status().isBadRequest());
	}

	@Test
	void filtersByMinimumStipendUsingTheHighestFigureTheJobStatesAndLeavesOutJobsWithoutOne() throws Exception {
		publish("A faixa", ", \"salaryMin\": 1000, \"salaryMax\": 1500");
		publish("B só mínimo", ", \"salaryMin\": 800");
		publish("C só máximo", ", \"salaryMax\": 2000");
		publish("D sem bolsa", "");

		assertEquals(4, titles(JOBS).size());
		assertEquals(List.of("A faixa", "B só mínimo", "C só máximo"), sorted(titles(JOBS + "?minSalary=800")));
		assertEquals(List.of("A faixa", "C só máximo"), sorted(titles(JOBS + "?minSalary=1000")));
		assertEquals(List.of("C só máximo"), titles(JOBS + "?minSalary=1600"));
		assertEquals(List.of(), titles(JOBS + "?minSalary=3000"));
	}

	@Test
	void combinesShiftAndStipendWithTheOtherFiltersIncludingSkill() throws Exception {
		publish("Java manhã paga", ", \"shift\": \"MORNING\", \"salaryMax\": 1500", java);
		publish("Java manhã sem bolsa", ", \"shift\": \"MORNING\"", java);
		publish("Docker manhã paga", ", \"shift\": \"MORNING\", \"salaryMax\": 1500", docker);

		assertEquals(List.of("Java manhã paga"), titles(JOBS + "?shift=MORNING&minSalary=1000&skillId=" + java));
		assertEquals(List.of("Docker manhã paga", "Java manhã paga"), sorted(titles(JOBS + "?shift=MORNING&minSalary=1000")));
	}

	@Test
	void publicCatalogExposesAndFiltersShiftAndStipendWithoutLeakingInternalData() throws Exception {
		String id = publish("Pública", ", \"shift\": \"AFTERNOON\", \"salaryMin\": 1200, \"salaryMax\": 1800");
		publish("Pública sem dados", "");

		mockMvc.perform(get(PUBLIC + "?shift=AFTERNOON&minSalary=1500")).andExpect(status().isOk())
				.andExpect(jsonPath("$.content.length()").value(1))
				.andExpect(jsonPath("$.content[0].title").value("Pública"))
				.andExpect(jsonPath("$.content[0].shift").value("AFTERNOON"))
				.andExpect(jsonPath("$.content[0].salaryMin").value(1200.0))
				.andExpect(jsonPath("$.content[0].salaryMax").value(1800.0))
				.andExpect(jsonPath("$.content[0].companyId").doesNotExist())
				.andExpect(jsonPath("$.content[0].status").doesNotExist());
		mockMvc.perform(get(PUBLIC)).andExpect(jsonPath("$.content.length()").value(2));
		mockMvc.perform(get(PUBLIC + "/" + id)).andExpect(status().isOk())
				.andExpect(jsonPath("$.shift").value("AFTERNOON"))
				.andExpect(jsonPath("$.salaryMax").value(1800.0))
				.andExpect(jsonPath("$.company.id").doesNotExist());
	}

	@Test
	void shiftAndStipendNeverChangeTheMatchScore() throws Exception {
		as(student, put("/api/v1/students/me").contentType(MediaType.APPLICATION_JSON).content("{\"fullName\": \"Ana\"}")).andExpect(status().isOk());
		as(student, put("/api/v1/students/me/skills").contentType(MediaType.APPLICATION_JSON).content("{\"skillIds\": [\"%s\"]}".formatted(java)))
				.andExpect(status().isOk());
		String plain = publish("Igual", "");
		String withData = publish("Igual", ", \"shift\": \"EVENING\", \"salaryMin\": 500, \"salaryMax\": 9000");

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
