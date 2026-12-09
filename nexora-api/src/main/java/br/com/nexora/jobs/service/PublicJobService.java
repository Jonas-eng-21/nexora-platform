package br.com.nexora.jobs.service;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.nexora.jobs.dto.PublicJobDetail;
import br.com.nexora.jobs.dto.PublicJobSummary;
import br.com.nexora.jobs.entity.JobLevel;
import br.com.nexora.jobs.entity.JobShift;
import br.com.nexora.jobs.repository.JobRepository;
import br.com.nexora.shared.domain.ProfessionalArea;
import br.com.nexora.shared.domain.WorkModel;
import br.com.nexora.shared.exception.ApiException;

/**
 * Consulta pública (visitante anônimo) de vagas. Reaproveita as mesmas consultas do catálogo autenticado, que já
 * limitam o resultado a vagas OPEN, não excluídas e de empresas ACTIVE, e converte para DTOs só com dados públicos.
 */
@Service
public class PublicJobService {

	private final JobRepository jobRepository;

	public PublicJobService(JobRepository jobRepository) {
		this.jobRepository = jobRepository;
	}

	@Transactional(readOnly = true)
	public Page<PublicJobSummary> search(String search, ProfessionalArea area, String location, WorkModel workModel,
			JobLevel level, JobShift shift, BigDecimal minSalary, Integer maxDuration, Pageable pageable) {
		return jobRepository
				.searchOpen(literal(search), area, literal(location), workModel, level, shift, minSalary, maxDuration, pageable)
				.map(PublicJobSummary::from);
	}

	@Transactional(readOnly = true)
	public PublicJobDetail getDetail(UUID jobId) {
		return jobRepository.findOpenFromActiveCompanyById(jobId)
				.map(PublicJobDetail::from)
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "JOB_NOT_FOUND", "Vaga não encontrada."));
	}

	/** Minúsculas e sem curingas: no LIKE do PostgreSQL a barra invertida é o escape padrão de %, _ e dela mesma. */
	private static String literal(String value) {
		if (value == null) {
			return "";
		}
		return value.strip().toLowerCase(Locale.ROOT)
				.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
	}
}
