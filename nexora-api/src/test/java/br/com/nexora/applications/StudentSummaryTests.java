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
class StudentSummaryTests {

	private static final String SUMMARY = "/api/v1/students/me/summary";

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
	private UUID javaSkill;
	private User company;
	private User student;
	private final Instant base = Instant.parse("2026-11-01T12:00:00Z");

	@BeforeEach
	void setUp() throws Exception {
		mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
		javaSkill = jdbcTemplate.queryForObject("SELECT id FROM skills WHERE normalized_name = 'java'", UUID.class);
		company = createCompany("Tech Garanhuns");
		student = studentWithProfile("Ana Souza");
	}

	@Test
	void studentWithNoApplicationsGetsZeros() throws Exception {
		as(student, get(SUMMARY))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalApplications").value(0))
				.andExpect(jsonPath("$.inProgressCount").value(0))
				.andExpect(jsonPath("$.applicationsByStatus.SUBMITTED").value(0))
				.andExpect(jsonPath("$.applicationsByStatus.IN_REVIEW").value(0))
				.andExpect(jsonPath("$.applicationsByStatus.APPROVED").value(0))
				.andExpect(jsonPath("$.applicationsByStatus.REJECTED").value(0))
				.andExpect(jsonPath("$.applicationsByStatus.SUSPENDED").value(0));
	}

	@Test
	void studentWithoutProfileAlsoGetsZeros() throws Exception {
		as(createUser(UserRole.STUDENT), get(SUMMARY)).andExpect(status().isOk()).andExpect(jsonPath("$.totalApplications").value(0));
	}

	@Test
	void distributesTheOwnApplicationsByStatusAndCountsThoseInProgress() throws Exception {
		String[] statuses = { "SUBMITTED", "SUBMITTED", "IN_REVIEW", "APPROVED", "REJECTED", "REJECTED", "SUSPENDED" };
		for (int i = 0; i < statuses.length; i++) {
			insert(student, publishJob(company, "Vaga " + i), statuses[i]);
		}

		as(student, get(SUMMARY))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalApplications").value(7))
				.andExpect(jsonPath("$.inProgressCount").value(3))
				.andExpect(jsonPath("$.applicationsByStatus.SUBMITTED").value(2))
				.andExpect(jsonPath("$.applicationsByStatus.IN_REVIEW").value(1))
				.andExpect(jsonPath("$.applicationsByStatus.APPROVED").value(1))
				.andExpect(jsonPath("$.applicationsByStatus.REJECTED").value(2))
				.andExpect(jsonPath("$.applicationsByStatus.SUSPENDED").value(1));
	}

	@Test
	void neverCountsAnotherStudentsApplications() throws Exception {
		User other = studentWithProfile("Bruno Lima");
		insert(other, publishJob(company, "Vaga do Bruno"), "APPROVED");
		insert(student, publishJob(company, "Minha"), "IN_REVIEW");

		as(student, get(SUMMARY)).andExpect(jsonPath("$.totalApplications").value(1))
				.andExpect(jsonPath("$.applicationsByStatus.APPROVED").value(0));
		as(other, get(SUMMARY)).andExpect(jsonPath("$.totalApplications").value(1))
				.andExpect(jsonPath("$.applicationsByStatus.APPROVED").value(1));
	}

	@Test
	void onlyAnActiveStudentCanRead() throws Exception {
		for (UserRole role : new UserRole[] { UserRole.COMPANY, UserRole.UNIVERSITY, UserRole.ADMIN }) {
			as(createUser(role), get(SUMMARY)).andExpect(status().isForbidden());
		}
		mockMvc.perform(get(SUMMARY)).andExpect(status().isUnauthorized());

		entityManager.flush();
		jdbcTemplate.update("UPDATE users SET status = 'SUSPENDED' WHERE id = ?", student.getId());
		entityManager.clear();
		as(student, get(SUMMARY))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("ACCOUNT_SUSPENDED"));
	}

	@Test
	void summaryUsesAFixedNumberOfStatementsWhateverTheVolume() throws Exception {
		Statistics statistics = entityManager.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
		statistics.setStatisticsEnabled(true);
		insert(student, publishJob(company, "Primeira"), "SUBMITTED");
		long few = statementsForSummary(statistics);

		for (int i = 0; i < 5; i++) {
			insert(student, publishJob(company, "Vaga " + i), "APPROVED");
		}
		long many = statementsForSummary(statistics);

		assertEquals(few, many);
		assertEquals(0, statistics.getEntityFetchCount());
	}

	private long statementsForSummary(Statistics statistics) throws Exception {
		entityManager.flush();
		entityManager.clear();
		statistics.clear();
		as(student, get(SUMMARY)).andExpect(status().isOk());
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

	private User studentWithProfile(String name) throws Exception {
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
