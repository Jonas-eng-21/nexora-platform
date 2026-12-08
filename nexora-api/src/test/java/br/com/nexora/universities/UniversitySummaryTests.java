package br.com.nexora.universities;

import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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


import br.com.nexora.shared.security.TokenService;
import br.com.nexora.users.entity.AccountStatus;
import br.com.nexora.users.entity.User;
import br.com.nexora.users.entity.UserRole;
import br.com.nexora.users.repository.UserRepository;
import jakarta.persistence.EntityManager;

@SpringBootTest
@Transactional
class UniversitySummaryTests {

	private static final String SUMMARY = "/api/v1/universities/me/summary";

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

	@BeforeEach
	void setUp() throws Exception {
		mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
		universityAccount = createUser(UserRole.UNIVERSITY);
		universityId = insertUniversity(universityAccount);
	}

	@Test
	void universityWithNoAffiliationsGetsZeros() throws Exception {
		as(universityAccount, get(SUMMARY))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalAffiliations").value(0))
				.andExpect(jsonPath("$.affiliationsByStatus.PENDING").value(0))
				.andExpect(jsonPath("$.affiliationsByStatus.APPROVED").value(0))
				.andExpect(jsonPath("$.affiliationsByStatus.REJECTED").value(0))
				.andExpect(jsonPath("$.affiliationsByStatus.REVOKED").value(0));
	}

	@Test
	void distributesTheAffiliationsOfThisUniversityByStatus() throws Exception {
		String[] statuses = { "PENDING", "PENDING", "APPROVED", "APPROVED", "APPROVED", "REJECTED", "REVOKED" };
		for (String status : statuses) {
			affiliate(newStudent(), universityId, status);
		}

		as(universityAccount, get(SUMMARY))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalAffiliations").value(7))
				.andExpect(jsonPath("$.affiliationsByStatus.PENDING").value(2))
				.andExpect(jsonPath("$.affiliationsByStatus.APPROVED").value(3))
				.andExpect(jsonPath("$.affiliationsByStatus.REJECTED").value(1))
				.andExpect(jsonPath("$.affiliationsByStatus.REVOKED").value(1));
	}

	@Test
	void neverCountsAnotherUniversitysAffiliationsAndNeverExposesApplications() throws Exception {
		User otherAccount = createUser(UserRole.UNIVERSITY);
		UUID other = insertUniversity(otherAccount);
		affiliate(newStudent(), other, "APPROVED");
		affiliate(newStudent(), universityId, "PENDING");

		String mine = as(universityAccount, get(SUMMARY)).andExpect(jsonPath("$.totalAffiliations").value(1))
				.andExpect(jsonPath("$.affiliationsByStatus.APPROVED").value(0)).andReturn().getResponse().getContentAsString();
		as(otherAccount, get(SUMMARY)).andExpect(jsonPath("$.totalAffiliations").value(1))
				.andExpect(jsonPath("$.affiliationsByStatus.APPROVED").value(1));
		assertFalse(mine.toLowerCase().contains("application"));
	}

	@Test
	void onlyAnActiveUniversityCanRead() throws Exception {
		for (UserRole role : new UserRole[] { UserRole.STUDENT, UserRole.COMPANY, UserRole.ADMIN }) {
			as(createUser(role), get(SUMMARY)).andExpect(status().isForbidden());
		}
		mockMvc.perform(get(SUMMARY)).andExpect(status().isUnauthorized());

		entityManager.flush();
		jdbcTemplate.update("UPDATE users SET status = 'SUSPENDED' WHERE id = ?", universityAccount.getId());
		entityManager.clear();
		as(universityAccount, get(SUMMARY))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("ACCOUNT_SUSPENDED"));
	}

	@Test
	void summaryUsesAFixedNumberOfStatementsWhateverTheVolume() throws Exception {
		Statistics statistics = entityManager.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
		statistics.setStatisticsEnabled(true);
		affiliate(newStudent(), universityId, "PENDING");
		long few = statementsForSummary(statistics);

		for (int i = 0; i < 5; i++) {
			affiliate(newStudent(), universityId, "APPROVED");
		}
		long many = statementsForSummary(statistics);

		assertEquals(few, many);
		assertEquals(0, statistics.getEntityFetchCount());
	}

	private long statementsForSummary(Statistics statistics) throws Exception {
		entityManager.flush();
		entityManager.clear();
		statistics.clear();
		as(universityAccount, get(SUMMARY)).andExpect(status().isOk());
		return statistics.getPrepareStatementCount();
	}

	private UUID insertUniversity(User account) {
		return jdbcTemplate.queryForObject(
				"INSERT INTO universities (user_id, name, approval_status) VALUES (?, 'UFAPE', 'APPROVED') RETURNING id",
				UUID.class, account.getId());
	}

	/** Cada estudante tem no máximo um vínculo PENDING e um APPROVED: um estudante novo por linha evita conflito. */
	private UUID newStudent() throws Exception {
		User owner = createUser(UserRole.STUDENT);
		as(owner, put("/api/v1/students/me").contentType(MediaType.APPLICATION_JSON)
				.content("{\"fullName\": \"Estudante\"}")).andExpect(status().isOk());
		entityManager.flush();
		return jdbcTemplate.queryForObject("SELECT id FROM students WHERE user_id = ?", UUID.class, owner.getId());
	}

	private void affiliate(UUID studentId, UUID university, String status) {
		jdbcTemplate.update("""
				INSERT INTO university_affiliations (student_id, university_id, status, revoked_at, revocation_reason, revoked_by)
				VALUES (?, ?, ?, CASE WHEN ?::text = 'REVOKED' THEN now() END,
				        CASE WHEN ?::text = 'REVOKED' THEN 'motivo' END,
				        CASE WHEN ?::text = 'REVOKED' THEN ? END)
				""", studentId, university, status, status, status, status, universityAccount.getId());
	}

	private User createUser(UserRole role) {
		return userRepository.saveAndFlush(
				new User(UUID.randomUUID() + "@nexora.test", "hash", role, AccountStatus.ACTIVE));
	}

	private ResultActions as(User user, AbstractMockHttpServletRequestBuilder<?> request) throws Exception {
		return mockMvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenService.issue(user)));
	}
}
