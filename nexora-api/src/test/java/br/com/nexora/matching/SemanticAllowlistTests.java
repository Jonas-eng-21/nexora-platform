package br.com.nexora.matching;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterEach;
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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.DefaultTransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.context.WebApplicationContext;

import com.jayway.jsonpath.JsonPath;

import br.com.nexora.matching.semantic.FakeEmbeddingProvider;
import br.com.nexora.matching.semantic.SemanticTestConfig;
import br.com.nexora.shared.security.TokenService;
import br.com.nexora.users.entity.AccountStatus;
import br.com.nexora.users.entity.User;
import br.com.nexora.users.entity.UserRole;
import br.com.nexora.users.repository.UserRepository;
import jakarta.persistence.EntityManager;

/**
 * Isolamento do matching semântico para a camada gratuita da Gemini API (que usa o conteúdo enviado para melhorar
 * produtos do Google): com a restrição ligada, SÓ contas explicitamente autorizadas (e-mails exatos, conferidos sem
 * diferenciar maiúsculas) têm texto enviado ao provedor. Estudante ou empresa fora da lista ficam no matching
 * estruturado e seu texto nunca chega ao provedor. Um par só vai ao provedor se o estudante E a empresa da vaga
 * estiverem autorizados.
 */
@SpringBootTest(properties = {
		"nexora.matching.semantic.enabled=true",
		"nexora.matching.semantic.model=" + SemanticTestConfig.MODEL,
		"nexora.matching.semantic.dimensions=" + SemanticTestConfig.DIMENSIONS,
		"nexora.matching.semantic.access.restrict-to-allowlist=true",
		// Autorização por ID imutável da conta (nunca por e-mail, que o titular pode trocar); espaços são ignorados.
		"nexora.matching.semantic.access.allowed-user-ids= 00000000-0000-4000-8000-0000000000a1 , 00000000-0000-4000-8000-0000000000a2",
		"GEMINI_API_KEY=test-key-not-real" })
@Import(SemanticTestConfig.class)
@Transactional
class SemanticAllowlistTests {

	private static final String MATCH = "/api/v1/matching/jobs/";
	private static final UUID ALLOWED_STUDENT_ID = UUID.fromString("00000000-0000-4000-8000-0000000000a1");
	private static final UUID ALLOWED_COMPANY_ID = UUID.fromString("00000000-0000-4000-8000-0000000000a2");
	private static final String PASSWORD = "Senha-Teste-12345";

	@Autowired private WebApplicationContext context;
	@Autowired private UserRepository userRepository;
	@Autowired private TokenService tokenService;
	@Autowired private JdbcTemplate jdbcTemplate;
	@Autowired private FakeEmbeddingProvider provider;
	@Autowired private EntityManager entityManager;
	@Autowired private PasswordEncoder passwordEncoder;
	@Autowired private br.com.nexora.matching.service.MatchingService matchingService;
	@Autowired private br.com.nexora.students.service.StudentProfileService studentProfileService;
	@Autowired private br.com.nexora.jobs.service.JobService jobService;
	@Autowired private PlatformTransactionManager transactionManager;

	private MockMvc mockMvc;
	private UUID java;
	private User allowedCompany;
	private String allowedJobId;

	@BeforeEach
	void setUp() throws Exception {
		clearEmbeddings();
		provider.reset();
		mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
		java = jdbcTemplate.queryForObject("SELECT id FROM skills WHERE normalized_name = ?", UUID.class, "java");
		allowedCompany = createUserWithId(ALLOWED_COMPANY_ID, "company@ficticio.invalid", UserRole.COMPANY);
		allowedJobId = createJob(allowedCompany, "Estagio Backend Java", "Desenvolver APIs REST com Java.");
	}

	@AfterEach
	void cleanUp() {
		clearEmbeddings();
		provider.reset();
	}

	@Test
	void allowlistedStudentWithAllowlistedCompanyGetsTheHybridScore() throws Exception {
		User student = createAllowedStudent("Backend com Java e APIs REST");

		as(student, get(MATCH + allowedJobId)).andExpect(status().isOk())
				.andExpect(jsonPath("$.match.scoreType").value("HYBRID"));
		assertThat(provider.totalTexts()).isEqualTo(2); // 1 estudante + 1 vaga
	}

	@Test
	void studentOutsideTheAllowlistStaysStructuredAndNothingReachesTheProvider() throws Exception {
		User student = createStudent(UUID.randomUUID() + "@real-student.test", "Texto privado de um estudante real");

		as(student, get(MATCH + allowedJobId)).andExpect(status().isOk())
				.andExpect(jsonPath("$.match.scoreType").value("STRUCTURED"))
				.andExpect(jsonPath("$.match.semanticScore").doesNotExist());
		assertThat(provider.calls()).isEmpty();
	}

	@Test
	void jobOfACompanyOutsideTheAllowlistIsNeverSentEvenForAnAllowlistedStudent() throws Exception {
		User realCompany = createUser(UUID.randomUUID() + "@real-company.test", UserRole.COMPANY);
		String realJob = createJob(realCompany, "Vaga real confidencial", "Descricao confidencial de uma empresa real.");
		User student = createAllowedStudent("Backend com Java");

		as(student, get(MATCH + realJob)).andExpect(status().isOk())
				.andExpect(jsonPath("$.match.scoreType").value("STRUCTURED"));
		assertThat(provider.calls()).isEmpty();
	}

	@Test
	void recommendationsMixAllowlistedAndOtherJobsAndOnlySendTheAllowlistedOnes() throws Exception {
		User realCompany = createUser(UUID.randomUUID() + "@real-company.test", UserRole.COMPANY);
		createJob(realCompany, "Vaga real confidencial", "Descricao confidencial de uma empresa real.");
		User student = createAllowedStudent("Backend com Java");

		as(student, get("/api/v1/matching/jobs")).andExpect(status().isOk());

		assertThat(provider.calls()).hasSize(1);
		assertThat(provider.calls().get(0)).noneMatch(text -> text.toLowerCase().contains("confidencial"));
		assertThat(provider.totalTexts()).isEqualTo(2); // estudante + vaga da empresa autorizada
	}

	@Test
	void companyRecommendationsOnlyEmbedAllowlistedStudents() throws Exception {
		makeEligible(createAllowedStudent("Backend com Java e Spring"));
		makeEligible(createStudent(UUID.randomUUID() + "@real-student.test", "Segredo pessoal exclusivo do estudante real"));

		String body = as(allowedCompany, get(MATCH + allowedJobId + "/students")).andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();

		assertThat((List<String>) JsonPath.read(body, "$.content[*].match.scoreType"))
				.containsExactlyInAnyOrder("HYBRID", "STRUCTURED");
		assertThat(provider.calls()).hasSize(1);
		assertThat(provider.calls().get(0)).noneMatch(text -> text.toLowerCase().contains("segredo pessoal"));
		assertThat(provider.totalTexts()).isEqualTo(2); // vaga + 1 estudante autorizado
	}

	@Test
	void allowlistedAccountChangingItsEmailKeepsAccessAndTheFreedEmailGainsNone() throws Exception {
		User allowed = createAllowedStudent("Backend com Java e APIs");
		mockMvc.perform(patch("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenService.issue(allowed))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"currentPassword\": \"%s\", \"email\": \"novo-endereco@ficticio.invalid\"}".formatted(PASSWORD)))
				.andExpect(status().isOk());
		entityManager.flush(); // confirma a troca de e-mail antes de alguém registrar o endereço liberado
		// Outra pessoa registra o endereço que ficou livre: não herda nada.
		User squatter = createStudent("student@ficticio.invalid", "Dados pessoais de quem pegou o e-mail livre");

		as(squatter, get(MATCH + allowedJobId)).andExpect(status().isOk())
				.andExpect(jsonPath("$.match.scoreType").value("STRUCTURED"));
		assertThat(provider.calls()).isEmpty();
		// A conta autorizada (mesmo ID) continua autorizada com o novo e-mail.
		as(allowed, get(MATCH + allowedJobId)).andExpect(status().isOk())
				.andExpect(jsonPath("$.match.scoreType").value("HYBRID"));
	}

	@Test
	void outsiderTakingAnAllowlistLookingEmailGetsNothing() throws Exception {
		// Mesmo um e-mail idêntico ao do fictício, sem ser a conta autorizada (outro ID), não tem acesso.
		User lookalike = createStudent("quase-igual@ficticio.invalid", "Texto privado");
		as(lookalike, get(MATCH + allowedJobId)).andExpect(status().isOk())
				.andExpect(jsonPath("$.match.scoreType").value("STRUCTURED"));
		assertThat(provider.calls()).isEmpty();
	}

	@Test
	void adminRouteOnlySendsAllowlistedStudentsForAnAllowlistedJob() throws Exception {
		makeEligible(createAllowedStudent("Backend com Java e Spring"));
		makeEligible(createStudent(UUID.randomUUID() + "@real-student.test", "Segredo pessoal do estudante real"));
		User admin = createUser(UUID.randomUUID() + "@admin.test", UserRole.ADMIN);

		String body = as(admin, get("/api/v1/admin/jobs/" + allowedJobId + "/matching/students")).andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();

		assertThat((List<String>) JsonPath.read(body, "$.content[*].match.scoreType"))
				.containsExactlyInAnyOrder("HYBRID", "STRUCTURED");
		assertThat(provider.calls().stream().flatMap(List::stream)).noneMatch(t -> t.toLowerCase().contains("segredo pessoal"));
	}

	@Test
	void applicationScoresOnlySendAllowlistedStudents() throws Exception {
		User allowed = createAllowedStudent("Backend com Java e Spring");
		User outsider = createStudent(UUID.randomUUID() + "@real-student.test", "Segredo pessoal do estudante real");
		br.com.nexora.students.entity.Student a = studentProfileService.getByUserId(allowed.getId());
		br.com.nexora.students.entity.Student b = studentProfileService.getByUserId(outsider.getId());
		br.com.nexora.jobs.entity.Job job = jobService.getOpenJob(UUID.fromString(allowedJobId));

		matchingService.currentScores(job, List.of(a, b));

		assertThat(provider.calls()).hasSize(1);
		assertThat(provider.calls().get(0)).noneMatch(t -> t.toLowerCase().contains("segredo pessoal"));
		assertThat(provider.totalTexts()).isEqualTo(2); // vaga + estudante autorizado
	}

	@Test
	void cachedVectorsOfAllowlistedTextsAreNeverTheReasonAnOutsiderIsServedSemantically() throws Exception {
		// Mesmo texto do estudante autorizado, já em cache: um estranho com texto idêntico continua estruturado.
		User allowed = createAllowedStudent("Backend com Java e APIs REST");
		as(allowed, get(MATCH + allowedJobId)).andExpect(status().isOk()).andExpect(jsonPath("$.match.scoreType").value("HYBRID"));
		provider.reset();
		User outsider = createStudent(UUID.randomUUID() + "@real-student.test", "Backend com Java e APIs REST");

		as(outsider, get(MATCH + allowedJobId)).andExpect(status().isOk())
				.andExpect(jsonPath("$.match.scoreType").value("STRUCTURED"));
		assertThat(provider.calls()).isEmpty();
	}

	// ---- apoio ----

	private void clearEmbeddings() {
		new TransactionTemplate(transactionManager, new DefaultTransactionDefinition(
				TransactionDefinition.PROPAGATION_REQUIRES_NEW)).executeWithoutResult(
						s -> jdbcTemplate.update("delete from text_embeddings where model = ?", SemanticTestConfig.MODEL));
	}

	private User createUser(String email, UserRole role) {
		return userRepository.saveAndFlush(new User(email, passwordEncoder.encode(PASSWORD), role, AccountStatus.ACTIVE));
	}

	/** Insere a conta com um ID conhecido (o da allowlist), como se fosse a conta fictícia criada antes. */
	private User createUserWithId(UUID id, String email, UserRole role) {
		jdbcTemplate.update("INSERT INTO users (id, email, password_hash, role, status) VALUES (?, ?, ?, ?, 'ACTIVE')",
				id, email, passwordEncoder.encode(PASSWORD), role.name());
		entityManager.flush();
		return userRepository.findById(id).orElseThrow();
	}

	private User createAllowedStudent(String summary) throws Exception {
		User existing = userRepository.findById(ALLOWED_STUDENT_ID).orElse(null);
		return fillStudent(existing != null ? existing : createUserWithId(ALLOWED_STUDENT_ID, "student@ficticio.invalid", UserRole.STUDENT), summary);
	}

	private String createJob(User company, String title, String description) throws Exception {
		as(company, put("/api/v1/companies/me").contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\": \"Empresa\"}")).andExpect(status().isOk());
		return JsonPath.read(as(company, post("/api/v1/jobs").contentType(MediaType.APPLICATION_JSON).content("""
				{"title": "%s", "description": "%s", "area": "BACKEND", "location": "Recife - PE",
				 "workModel": "HYBRID", "level": "INTERNSHIP", "requiredSkillIds": ["%s"]}
				""".formatted(title, description, java))).andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString(), "$.id");
	}

	private User createStudent(String email, String summary) throws Exception {
		return fillStudent(createUser(email, UserRole.STUDENT), summary);
	}

	private User fillStudent(User student, String summary) throws Exception {
		as(student, put("/api/v1/students/me").contentType(MediaType.APPLICATION_JSON)
				.content("{\"fullName\": \"Ana Souza\", \"location\": \"Recife, PE\", \"summary\": \"%s\"}".formatted(summary)))
				.andExpect(status().isOk());
		as(student, put("/api/v1/students/me/resume").contentType(MediaType.APPLICATION_JSON)
				.content("{\"interestAreas\": [\"BACKEND\"]}")).andExpect(status().isOk());
		as(student, put("/api/v1/students/me/skills").contentType(MediaType.APPLICATION_JSON)
				.content("{\"skillIds\": [\"" + java + "\"]}")).andExpect(status().isOk());
		return student;
	}

	private void makeEligible(User student) {
		User universityUser = createUser(UUID.randomUUID() + "@uni.test", UserRole.UNIVERSITY);
		UUID universityId = jdbcTemplate.queryForObject(
				"INSERT INTO universities (user_id, name, approval_status) VALUES (?, 'UFAPE', 'APPROVED') RETURNING id",
				UUID.class, universityUser.getId());
		entityManager.flush();
		UUID studentId = jdbcTemplate.queryForObject("SELECT id FROM students WHERE user_id = ?", UUID.class, student.getId());
		jdbcTemplate.update("INSERT INTO university_affiliations (student_id, university_id, status) VALUES (?, ?, ?)",
				studentId, universityId, "APPROVED");
	}

	private ResultActions as(User user, MockHttpServletRequestBuilder request) throws Exception {
		return mockMvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenService.issue(user)));
	}
}
