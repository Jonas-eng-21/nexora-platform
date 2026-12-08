package br.com.nexora.applications;

import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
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

@SpringBootTest
@Transactional
class CompanySummaryTests {

	private static final String SUMMARY = "/api/v1/companies/me/summary";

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
	private UUID universityId;
	private UUID javaSkill;
	private User company;
	private final Instant base = Instant.parse("2026-11-01T12:00:00Z");

	@BeforeEach
	void setUp() throws Exception {
		mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
		javaSkill = jdbcTemplate.queryForObject("SELECT id FROM skills WHERE normalized_name = 'java'", UUID.class);
		User universityAccount = createUser(UserRole.UNIVERSITY);
		universityId = jdbcTemplate.queryForObject(
				"INSERT INTO universities (user_id, name, approval_status) VALUES (?, 'UFAPE', 'APPROVED') RETURNING id",
				UUID.class, universityAccount.getId());
		company = createCompany("Tech Garanhuns");
	}

	@Test
	void companyWithNothingGetsZerosAndNoApprovalRate() throws Exception {
		as(company, get(SUMMARY))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.openJobsCount").value(0))
				.andExpect(jsonPath("$.totalApplications").value(0))
				.andExpect(jsonPath("$.applicationsByStatus.SUBMITTED").value(0))
				.andExpect(jsonPath("$.applicationsByStatus.IN_REVIEW").value(0))
				.andExpect(jsonPath("$.applicationsByStatus.APPROVED").value(0))
				.andExpect(jsonPath("$.applicationsByStatus.REJECTED").value(0))
				.andExpect(jsonPath("$.applicationsByStatus.SUSPENDED").value(0))
				.andExpect(jsonPath("$.approvedCount").value(0))
				.andExpect(jsonPath("$.decidedCount").value(0))
				.andExpect(jsonPath("$.approvalRatePercent").value(nullValue()));
	}

	@Test
	void countsOnlyOpenAndNotDeletedJobs() throws Exception {
		publishJob(company, "Aberta 1");
		publishJob(company, "Aberta 2");
		String closed = publishJob(company, "Fechada");
		String deleted = publishJob(company, "Excluída");
		as(company, post("/api/v1/jobs/" + closed + "/close")).andExpect(status().isOk());
		as(company, delete("/api/v1/jobs/" + deleted)).andExpect(status().isNoContent());

		as(company, get(SUMMARY)).andExpect(status().isOk()).andExpect(jsonPath("$.openJobsCount").value(2));
	}

	@Test
	void distributesApplicationsByStatusAndComputesTheApprovalRateOnDecidedOnes() throws Exception {
		String job = publishJob(company, "Vaga A");
		String other = publishJob(company, "Vaga B");
		String[] statuses = { "SUBMITTED", "SUBMITTED", "IN_REVIEW", "APPROVED", "APPROVED", "REJECTED", "SUSPENDED" };
		for (int i = 0; i < statuses.length; i++) {
			insert(validatedStudent("Estudante " + i), i % 2 == 0 ? job : other, statuses[i]);
		}

		as(company, get(SUMMARY))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalApplications").value(7))
				.andExpect(jsonPath("$.applicationsByStatus.SUBMITTED").value(2))
				.andExpect(jsonPath("$.applicationsByStatus.IN_REVIEW").value(1))
				.andExpect(jsonPath("$.applicationsByStatus.APPROVED").value(2))
				.andExpect(jsonPath("$.applicationsByStatus.REJECTED").value(1))
				.andExpect(jsonPath("$.applicationsByStatus.SUSPENDED").value(1))
				.andExpect(jsonPath("$.approvedCount").value(2))
				.andExpect(jsonPath("$.decidedCount").value(3))
				.andExpect(jsonPath("$.approvalRatePercent").value(67));
	}

	@Test
	void approvalRateIsNullWhenNothingWasDecidedEvenWithApplications() throws Exception {
		insert(validatedStudent("Ana"), publishJob(company, "Vaga"), "SUBMITTED");

		as(company, get(SUMMARY))
				.andExpect(jsonPath("$.totalApplications").value(1))
				.andExpect(jsonPath("$.decidedCount").value(0))
				.andExpect(jsonPath("$.approvalRatePercent").value(nullValue()));
	}

	@Test
	void applicationsOfOtherCompaniesAndOfDeletedJobsAreNeverCounted() throws Exception {
		User other = createCompany("Outra Empresa");
		insert(validatedStudent("Bruno"), publishJob(other, "Vaga da outra"), "APPROVED");
		String deleted = publishJob(company, "Excluída");
		insert(validatedStudent("Carla"), deleted, "REJECTED");
		as(company, delete("/api/v1/jobs/" + deleted)).andExpect(status().isNoContent());
		insert(validatedStudent("Davi"), publishJob(company, "Minha"), "IN_REVIEW");

		as(company, get(SUMMARY))
				.andExpect(jsonPath("$.totalApplications").value(1))
				.andExpect(jsonPath("$.applicationsByStatus.IN_REVIEW").value(1))
				.andExpect(jsonPath("$.decidedCount").value(0));
		as(other, get(SUMMARY))
				.andExpect(jsonPath("$.totalApplications").value(1))
				.andExpect(jsonPath("$.approvedCount").value(1))
				.andExpect(jsonPath("$.approvalRatePercent").value(100));
	}

	@Test
	void onlyAnActiveCompanyCanRead() throws Exception {
		for (UserRole role : new UserRole[] { UserRole.STUDENT, UserRole.UNIVERSITY, UserRole.ADMIN }) {
			as(createUser(role), get(SUMMARY)).andExpect(status().isForbidden());
		}
		mockMvc.perform(get(SUMMARY)).andExpect(status().isUnauthorized());

		entityManager.flush();
		jdbcTemplate.update("UPDATE users SET status = 'SUSPENDED' WHERE id = ?", company.getId());
		entityManager.clear();
		as(company, get(SUMMARY))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("ACCOUNT_SUSPENDED"));
	}

	@Test
	void summaryUsesAFixedNumberOfStatementsWhateverTheVolume() throws Exception {
		Statistics statistics = entityManager.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
		statistics.setStatisticsEnabled(true);
		insert(validatedStudent("Ana"), publishJob(company, "Primeira"), "SUBMITTED");
		long few = statementsForSummary(statistics);

		for (int i = 0; i < 5; i++) {
			insert(validatedStudent("Estudante " + i), publishJob(company, "Vaga " + i), "APPROVED");
		}
		long many = statementsForSummary(statistics);

		assertEquals(few, many);
		assertEquals(0, statistics.getEntityFetchCount());
	}

	private long statementsForSummary(Statistics statistics) throws Exception {
		entityManager.flush();
		entityManager.clear();
		statistics.clear();
		as(company, get(SUMMARY)).andExpect(status().isOk());
		return statistics.getPrepareStatementCount();
	}

	/** Insere direto no banco para controlar o status; o envio pela API é coberto nos testes de candidatura. */
	private void insert(User owner, String job, String status) {
		entityManager.flush();
		UUID studentId = jdbcTemplate.queryForObject("SELECT id FROM students WHERE user_id = ?", UUID.class, owner.getId());
		Timestamp when = Timestamp.from(base);
		jdbcTemplate.update("""
				INSERT INTO applications (student_id, job_id, resume_type, status, resume_snapshot, created_at, updated_at,
				                          suspended_from_status, suspension_reason, suspended_at)
				VALUES (?, ?, 'PLATFORM', ?, '{}'::jsonb, ?, ?,
				        CASE WHEN ?::text = 'SUSPENDED' THEN 'SUBMITTED' END,
				        CASE WHEN ?::text = 'SUSPENDED' THEN 'ACADEMIC_AFFILIATION_REVOKED' END,
				        CASE WHEN ?::text = 'SUSPENDED' THEN ?::timestamptz END)
				""", studentId, UUID.fromString(job), status, when, when, status, status, status, when);
	}

	private User validatedStudent(String name) throws Exception {
		User owner = createUser(UserRole.STUDENT);
		as(owner, put("/api/v1/students/me").contentType(MediaType.APPLICATION_JSON)
				.content("{\"fullName\": \"%s\"}".formatted(name))).andExpect(status().isOk());
		entityManager.flush();
		return owner;
	}

	private String publishJob(User owner, String title) throws Exception {
		String response = as(owner, post("/api/v1/jobs").contentType(MediaType.APPLICATION_JSON).content("""
				{"title": "%s", "description": "Descrição da vaga.", "area": "BACKEND", "location": null,
				 "workModel": "REMOTE", "level": "INTERNSHIP", "requiredSkillIds": ["%s"], "desiredSkillIds": []}
				""".formatted(title, javaSkill)))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		return JsonPath.read(response, "$.id");
	}

	private User createUser(UserRole role) {
		return userRepository.saveAndFlush(
				new User(UUID.randomUUID() + "@nexora.test", "hash", role, AccountStatus.ACTIVE));
	}

	private User createCompany(String name) throws Exception {
		User owner = createUser(UserRole.COMPANY);
		as(owner, put("/api/v1/companies/me").contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\": \"%s\"}".formatted(name)))
				.andExpect(status().isOk());
		return owner;
	}

	private ResultActions as(User user, AbstractMockHttpServletRequestBuilder<?> request) throws Exception {
		return mockMvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenService.issue(user)));
	}
}
