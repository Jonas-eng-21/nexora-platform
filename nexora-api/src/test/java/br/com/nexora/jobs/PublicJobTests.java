package br.com.nexora.jobs;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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

/** Consulta pública (visitante anônimo) de vagas: só leitura, só o que é público. */
@SpringBootTest
@Transactional
class PublicJobTests {

	private static final String PUBLIC_JOBS = "/api/v1/public/jobs";
	private static final String JOBS = "/api/v1/jobs";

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

	@BeforeEach
	void setUp() {
		mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
		java = jdbcTemplate.queryForObject("SELECT id FROM skills WHERE normalized_name = 'java'", UUID.class);
	}

	@Test
	void anonymousVisitorListsOnlyOpenNonDeletedJobsFromActiveCompanies() throws Exception {
		User active = createCompany("Tech Garanhuns");
		User suspended = createCompany("Empresa Suspensa");

		String openId = publishJob(active, "Estágio Java", "BACKEND", "Garanhuns, PE", "HYBRID", "INTERNSHIP", "OPEN");
		publishJob(active, "Vaga Fechada", "BACKEND", "Garanhuns, PE", "REMOTE", "JUNIOR", "CLOSED");
		String deletedId = publishJob(active, "Vaga Excluída", "BACKEND", "Garanhuns, PE", "ON_SITE", "JUNIOR", "OPEN");
		as(active, delete(JOBS + "/" + deletedId)).andExpect(status().isNoContent());
		publishJob(suspended, "Vaga de Suspensa", "BACKEND", "Recife, PE", "REMOTE", "JUNIOR", "OPEN");
		entityManager.flush();
		jdbcTemplate.update("UPDATE users SET status = 'SUSPENDED' WHERE id = ?", suspended.getId());
		entityManager.clear();

		mockMvc.perform(get(PUBLIC_JOBS))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content.length()").value(1))
				.andExpect(jsonPath("$.content[0].id").value(openId))
				.andExpect(jsonPath("$.content[0].companyName").value("Tech Garanhuns"))
				.andExpect(jsonPath("$.totalElements").value(1));
	}

	@Test
	void listExposesOnlyPublicSummaryFields() throws Exception {
		User company = createCompany("Tech Garanhuns");
		publishJob(company, "Estágio Java", "BACKEND", "Garanhuns, PE", "HYBRID", "INTERNSHIP", "OPEN");

		mockMvc.perform(get(PUBLIC_JOBS))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content[0].title").value("Estágio Java"))
				.andExpect(jsonPath("$.content[0].area").value("BACKEND"))
				.andExpect(jsonPath("$.content[0].location").value("Garanhuns, PE"))
				.andExpect(jsonPath("$.content[0].workModel").value("HYBRID"))
				.andExpect(jsonPath("$.content[0].level").value("INTERNSHIP"))
				.andExpect(jsonPath("$.content[0].requiredSkills[0]").value("Java"))
				.andExpect(jsonPath("$.content[0].excerpt").exists())
				.andExpect(jsonPath("$.content[0].companyId").doesNotExist())
				.andExpect(jsonPath("$.content[0].status").doesNotExist())
				.andExpect(jsonPath("$.content[0].description").doesNotExist())
				.andExpect(jsonPath("$.content[0].updatedAt").doesNotExist());
	}

	@Test
	void filtersBySearchAreaLocationWorkModelAndLevel() throws Exception {
		User company = createCompany("Agreste Digital");
		String backendId = publishJob(company, "Estágio Backend Java", "BACKEND", "Garanhuns, PE", "HYBRID",
				"INTERNSHIP", "OPEN");
		String dataId = publishJob(company, "Analista de Dados Júnior", "DATA", "Recife, PE", "REMOTE", "JUNIOR", "OPEN");

		mockMvc.perform(get(PUBLIC_JOBS).param("search", "java"))
				.andExpect(jsonPath("$.content.length()").value(1))
				.andExpect(jsonPath("$.content[0].id").value(backendId));
		mockMvc.perform(get(PUBLIC_JOBS).param("area", "DATA"))
				.andExpect(jsonPath("$.content.length()").value(1))
				.andExpect(jsonPath("$.content[0].id").value(dataId));
		mockMvc.perform(get(PUBLIC_JOBS).param("location", "garanhuns"))
				.andExpect(jsonPath("$.content[0].id").value(backendId));
		mockMvc.perform(get(PUBLIC_JOBS).param("workModel", "REMOTE"))
				.andExpect(jsonPath("$.content[0].id").value(dataId));
		mockMvc.perform(get(PUBLIC_JOBS).param("level", "INTERNSHIP"))
				.andExpect(jsonPath("$.content[0].id").value(backendId));
		mockMvc.perform(get(PUBLIC_JOBS).param("search", "agreste digital"))
				.andExpect(jsonPath("$.content.length()").value(2));
	}

	@Test
	void searchTreatsLikeWildcardsAsLiteralText() throws Exception {
		User company = createCompany("Agreste Digital");
		publishJob(company, "Estágio Backend Java", "BACKEND", "Garanhuns, PE", "HYBRID", "INTERNSHIP", "OPEN");

		mockMvc.perform(get(PUBLIC_JOBS).param("search", "%"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content.length()").value(0));
		mockMvc.perform(get(PUBLIC_JOBS).param("search", "Est_gio"))
				.andExpect(jsonPath("$.content.length()").value(0));
	}

	@Test
	void paginatesNewestFirstAndCapsPageSize() throws Exception {
		User company = createCompany("Agreste Digital");
		for (int i = 1; i <= 3; i++) {
			publishJob(company, "Vaga " + i, "BACKEND", "Garanhuns, PE", "REMOTE", "JUNIOR", "OPEN");
		}

		mockMvc.perform(get(PUBLIC_JOBS).param("size", "2").param("page", "0"))
				.andExpect(jsonPath("$.content.length()").value(2))
				.andExpect(jsonPath("$.totalElements").value(3))
				.andExpect(jsonPath("$.totalPages").value(2));
		mockMvc.perform(get(PUBLIC_JOBS).param("size", "2").param("page", "1"))
				.andExpect(jsonPath("$.content.length()").value(1));
		mockMvc.perform(get(PUBLIC_JOBS).param("size", "5000"))
				.andExpect(jsonPath("$.size").value(50));
	}

	@Test
	void detailShowsPublicJobAndCompanyAndHidesInternalFields() throws Exception {
		User company = createUser(UserRole.COMPANY);
		as(company, put("/api/v1/companies/me").contentType(MediaType.APPLICATION_JSON).content("""
				{"name": "Tech Garanhuns", "sector": "Software", "description": "Sistemas para o Agreste.",
				 "location": "Garanhuns, PE"}"""))
				.andExpect(status().isOk());
		String id = publishJob(company, "Estágio Java", "BACKEND", "Garanhuns, PE", "HYBRID", "INTERNSHIP", "OPEN");

		mockMvc.perform(get(PUBLIC_JOBS + "/" + id))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(id))
				.andExpect(jsonPath("$.description").value("Descrição da vaga."))
				.andExpect(jsonPath("$.requiredSkills[0]").value("Java"))
				.andExpect(jsonPath("$.company.name").value("Tech Garanhuns"))
				.andExpect(jsonPath("$.company.sector").value("Software"))
				.andExpect(jsonPath("$.company.description").value("Sistemas para o Agreste."))
				.andExpect(jsonPath("$.company.location").value("Garanhuns, PE"))
				.andExpect(jsonPath("$.company.id").doesNotExist())
				.andExpect(jsonPath("$.company.userId").doesNotExist())
				.andExpect(jsonPath("$.companyId").doesNotExist())
				.andExpect(jsonPath("$.status").doesNotExist());
	}

	@Test
	void detailReturns404ForClosedDeletedSuspendedOrUnknownJobs() throws Exception {
		User active = createCompany("Tech Garanhuns");
		User suspended = createCompany("Empresa Suspensa");
		String closedId = publishJob(active, "Fechada", "BACKEND", "Garanhuns, PE", "REMOTE", "JUNIOR", "CLOSED");
		String deletedId = publishJob(active, "Excluída", "BACKEND", "Garanhuns, PE", "REMOTE", "JUNIOR", "OPEN");
		as(active, delete(JOBS + "/" + deletedId)).andExpect(status().isNoContent());
		String suspendedJobId = publishJob(suspended, "De suspensa", "BACKEND", "Recife, PE", "REMOTE", "JUNIOR", "OPEN");
		entityManager.flush();
		jdbcTemplate.update("UPDATE users SET status = 'SUSPENDED' WHERE id = ?", suspended.getId());
		entityManager.clear();

		for (String id : new String[] { closedId, deletedId, suspendedJobId, UUID.randomUUID().toString() }) {
			mockMvc.perform(get(PUBLIC_JOBS + "/" + id))
					.andExpect(status().isNotFound())
					.andExpect(jsonPath("$.code").value("JOB_NOT_FOUND"));
		}
	}

	@Test
	void publicAreasCatalogIsAvailableToVisitors() throws Exception {
		mockMvc.perform(get("/api/v1/public/areas"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].code").exists())
				.andExpect(jsonPath("$[0].label").exists());
	}

	@Test
	void publicApiIsReadOnlyForVisitors() throws Exception {
		mockMvc.perform(post(PUBLIC_JOBS).contentType(MediaType.APPLICATION_JSON).content("{}"))
				.andExpect(status().isUnauthorized());
		mockMvc.perform(put(PUBLIC_JOBS + "/" + UUID.randomUUID()).contentType(MediaType.APPLICATION_JSON).content("{}"))
				.andExpect(status().isUnauthorized());
		mockMvc.perform(delete(PUBLIC_JOBS + "/" + UUID.randomUUID()))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void privateJobRoutesStillRequireAuthentication() throws Exception {
		mockMvc.perform(get(JOBS)).andExpect(status().isUnauthorized());
		mockMvc.perform(get(JOBS + "/" + UUID.randomUUID())).andExpect(status().isUnauthorized());
		mockMvc.perform(get(JOBS + "/mine")).andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/v1/areas")).andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/v1/skills")).andExpect(status().isUnauthorized());
		mockMvc.perform(post(JOBS).contentType(MediaType.APPLICATION_JSON).content("{}"))
				.andExpect(status().isUnauthorized());
	}

	private String publishJob(User company, String title, String area, String location, String workModel,
			String level, String status) throws Exception {
		String response = as(company, post(JOBS).contentType(MediaType.APPLICATION_JSON).content("""
				{"title": "%s", "description": "Descrição da vaga.", "area": "%s", "location": "%s",
				 "workModel": "%s", "level": "%s", "status": "%s",
				 "requiredSkillIds": ["%s"], "desiredSkillIds": []}
				""".formatted(title, area, location, workModel, level, status, java)))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		return JsonPath.read(response, "$.id");
	}

	private User createUser(UserRole role) {
		return userRepository.saveAndFlush(
				new User(UUID.randomUUID() + "@nexora.test", "hash", role, AccountStatus.ACTIVE));
	}

	private User createCompany(String name) throws Exception {
		User company = createUser(UserRole.COMPANY);
		as(company, put("/api/v1/companies/me").contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\": \"%s\"}".formatted(name)))
				.andExpect(status().isOk());
		return company;
	}

	private ResultActions as(User user, MockHttpServletRequestBuilder request) throws Exception {
		return mockMvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenService.issue(user)));
	}
}
