package br.com.nexora.jobs.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.nexora.companies.entity.Company;
import br.com.nexora.companies.service.CompanyProfileService;
import br.com.nexora.jobs.dto.CreateJobRequest;
import br.com.nexora.jobs.dto.JobResponse;
import br.com.nexora.jobs.entity.Job;
import br.com.nexora.jobs.entity.JobLevel;
import br.com.nexora.jobs.entity.JobShift;
import br.com.nexora.jobs.entity.JobSkill;
import br.com.nexora.jobs.entity.JobStatus;
import br.com.nexora.jobs.entity.SkillRequirement;
import br.com.nexora.shared.domain.ProfessionalArea;
import br.com.nexora.shared.domain.WorkModel;
import br.com.nexora.jobs.repository.JobRepository;
import br.com.nexora.shared.exception.ApiException;
import br.com.nexora.shared.security.AuthenticatedUser;
import br.com.nexora.skills.service.SkillService;
import br.com.nexora.users.entity.UserRole;

@Service
public class JobService {

	private final JobRepository jobRepository;
	private final CompanyProfileService companyProfileService;
	private final SkillService skillService;

	public JobService(JobRepository jobRepository, CompanyProfileService companyProfileService,
			SkillService skillService) {
		this.jobRepository = jobRepository;
		this.companyProfileService = companyProfileService;
		this.skillService = skillService;
	}

	/** A vaga pertence sempre à empresa da conta autenticada, que precisa ter perfil preenchido. */
	@Transactional
	public JobResponse create(UUID userId, CreateJobRequest request) {
		Company company = companyProfileService.getByUserId(userId);
		Job job = new Job(company, request.status() == null ? JobStatus.OPEN : request.status());
		apply(job, request);
		return JobResponse.from(jobRepository.save(job));
	}

	/** Lista apenas vagas OPEN, não excluídas e pertencentes a empresas com conta ACTIVE. */
	@Transactional(readOnly = true)
	public Page<JobResponse> searchOpen(String search, ProfessionalArea area, String location, WorkModel workModel,
			JobLevel level, JobShift shift, BigDecimal minSalary, Integer maxDuration, UUID skillId, Pageable pageable) {
		String normSearch = normalizeFilter(search);
		String normLocation = normalizeFilter(location);
		Page<Job> page = skillId == null
				? jobRepository.searchOpen(normSearch, area, normLocation, workModel, level, shift, minSalary, maxDuration, pageable)
				: jobRepository.searchOpenBySkill(normSearch, area, normLocation, workModel, level, shift, minSalary,
						maxDuration, skillId, pageable);
		return page.map(JobResponse::from);
	}

	/**
	 * Vagas excluídas logicamente nunca são retornadas. Vagas encerradas ou de empresa suspensa só são visíveis
	 * para a própria empresa dona e para o administrador.
	 */
	@Transactional(readOnly = true)
	public JobResponse getDetail(AuthenticatedUser principal, UUID jobId) {
		Job job = getActiveJobById(jobId);
		if (principal.role() == UserRole.ADMIN
				|| (principal.role() == UserRole.COMPANY && job.getCompany().getUserId().equals(principal.id()))) {
			return JobResponse.from(job);
		}
		return JobResponse.from(jobRepository.findOpenFromActiveCompanyById(jobId).orElseThrow(JobService::notFound));
	}

	@Transactional(readOnly = true)
	public Page<JobResponse> listOwn(UUID userId, JobStatus status, Pageable pageable) {
		Company company = companyProfileService.getByUserId(userId);
		return jobRepository.findActiveByCompanyId(company.getId(), status, pageable).map(JobResponse::from);
	}

	@Transactional
	public JobResponse updateAsCompany(UUID userId, UUID jobId, CreateJobRequest request) {
		Job job = getOwnedActiveJob(userId, jobId);
		apply(job, request);
		if (request.status() != null) {
			job.changeStatus(request.status());
		}
		return JobResponse.from(job);
	}

	@Transactional
	public JobResponse closeAsCompany(UUID userId, UUID jobId) {
		Job job = getOwnedActiveJob(userId, jobId);
		job.changeStatus(JobStatus.CLOSED);
		return JobResponse.from(job);
	}

	@Transactional
	public JobResponse reopenAsCompany(UUID userId, UUID jobId) {
		Job job = getOwnedActiveJob(userId, jobId);
		job.changeStatus(JobStatus.OPEN);
		return JobResponse.from(job);
	}

	@Transactional
	public void deleteAsCompany(UUID userId, UUID jobId) {
		getOwnedActiveJob(userId, jobId).markDeleted();
	}

	/** Uso exclusivo de intervenções administrativas, que registram auditoria. */
	@Transactional
	public JobResponse updateById(UUID jobId, CreateJobRequest request) {
		Job job = getActiveJobById(jobId);
		apply(job, request);
		if (request.status() != null) {
			job.changeStatus(request.status());
		}
		return JobResponse.from(job);
	}

	@Transactional
	public JobResponse closeById(UUID jobId) {
		Job job = getActiveJobById(jobId);
		job.changeStatus(JobStatus.CLOSED);
		return JobResponse.from(job);
	}

	@Transactional
	public JobResponse reopenById(UUID jobId) {
		Job job = getActiveJobById(jobId);
		job.changeStatus(JobStatus.OPEN);
		return JobResponse.from(job);
	}

	@Transactional
	public void deleteById(UUID jobId) {
		getActiveJobById(jobId).markDeleted();
	}

	/**
	 * Ponto único da regra "esta vaga aceita candidatura": existe, não foi excluída, está OPEN e pertence a uma
	 * empresa com conta ACTIVE. O módulo de candidaturas deve usar este método, nunca repetir a regra.
	 *
	 * @throws ApiException 404 JOB_NOT_FOUND se a vaga não existe ou foi excluída logicamente;
	 *                      409 JOB_NOT_ACCEPTING_APPLICATIONS se está encerrada ou a empresa não está ativa
	 */
	@Transactional(readOnly = true)
	public Job requireAcceptingApplications(UUID jobId) {
		getActiveJobById(jobId);
		return jobRepository.findOpenFromActiveCompanyById(jobId)
				.orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "JOB_NOT_ACCEPTING_APPLICATIONS",
						"Esta vaga não está recebendo candidaturas."));
	}

	/**
	 * Se a vaga ainda pode seguir recebendo e conduzindo candidaturas: existe, não foi excluída, está OPEN e a empresa
	 * está ativa (a mesma regra de {@link #requireAcceptingApplications}, para quem precisa de um sim ou não).
	 */
	@Transactional(readOnly = true)
	public boolean isAcceptingApplications(UUID jobId) {
		return jobRepository.findOpenFromActiveCompanyById(jobId).isPresent();
	}

	/**
	 * Vaga como o público a enxerga: aberta, não excluída e de empresa ativa; caso contrário, 404 JOB_NOT_FOUND.
	 * Para outros módulos que precisam da entidade (ex.: matching), dentro da transação de quem chama.
	 */
	@Transactional(readOnly = true)
	public Job getOpenJob(UUID jobId) {
		return jobRepository.findOpenFromActiveCompanyById(jobId).orElseThrow(JobService::notFound);
	}

	/**
	 * As vagas abertas de empresas ativas mais recentes, até o limite informado, como entidades.
	 * Para outros módulos (ex.: recomendações), dentro da transação de quem chama.
	 */
	@Transactional(readOnly = true)
	public List<Job> listOpenJobs(int limit) {
		return jobRepository.findOpenFromActiveCompanies(PageRequest.of(0, limit,
				Sort.by(Sort.Order.desc("createdAt"), Sort.Order.asc("id"))));
	}

	/**
	 * Vaga não excluída da empresa da conta informada, em qualquer status; de outra empresa responde 404
	 * JOB_NOT_FOUND. Para outros módulos (ex.: matching), dentro da transação de quem chama.
	 */
	public Job getOwnedActiveJob(UUID userId, UUID jobId) {
		Company company = companyProfileService.getByUserId(userId);
		return jobRepository.findByIdAndCompanyIdAndDeletedAtIsNull(jobId, company.getId())
				.orElseThrow(JobService::notFound);
	}

	/** Vaga não excluída, em qualquer status e de qualquer empresa: só para o administrador. */
	public Job getActiveJobById(UUID jobId) {
		return jobRepository.findByIdAndDeletedAtIsNull(jobId).orElseThrow(JobService::notFound);
	}

	private void apply(Job job, CreateJobRequest request) {
		if (request.salaryMin() != null && request.salaryMax() != null
				&& request.salaryMin().compareTo(request.salaryMax()) > 0) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_SALARY_RANGE",
					"A bolsa mínima não pode ser maior que a máxima.");
		}
		job.updateDetails(request.title(), request.description(), request.area(), request.location(),
				request.workModel(), request.level(), request.shift(), request.salaryMin(), request.salaryMax(),
				request.durationMonths() == null ? null : request.durationMonths().intValueExact());
		job.replaceSkills(resolveSkills(request.requiredSkillIds(), request.desiredSkillIds()));
	}

	private List<JobSkill> resolveSkills(Set<UUID> requiredIds, Set<UUID> desiredIds) {
		Set<UUID> desired = desiredIds == null ? Set.of() : desiredIds;
		if (!Collections.disjoint(requiredIds, desired)) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "JOB_SKILL_CONFLICT",
					"Uma competência não pode ser obrigatória e desejável ao mesmo tempo.");
		}
		List<JobSkill> skills = new ArrayList<>();
		skillService.getAllByIds(requiredIds).forEach(skill -> skills.add(new JobSkill(skill, SkillRequirement.REQUIRED)));
		if (!desired.isEmpty()) {
			skillService.getAllByIds(desired).forEach(skill -> skills.add(new JobSkill(skill, SkillRequirement.DESIRED)));
		}
		return skills;
	}

	private static String normalizeFilter(String value) {
		return value == null ? "" : value.strip().toLowerCase(Locale.ROOT);
	}

	private static ApiException notFound() {
		return new ApiException(HttpStatus.NOT_FOUND, "JOB_NOT_FOUND", "Vaga não encontrada.");
	}
}
