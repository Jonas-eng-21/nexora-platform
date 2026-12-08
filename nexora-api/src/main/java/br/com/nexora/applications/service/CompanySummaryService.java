package br.com.nexora.applications.service;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.nexora.applications.dto.CompanySummaryResponse;
import br.com.nexora.applications.repository.ApplicationRepository;
import br.com.nexora.jobs.repository.JobRepository;

/**
 * Indicadores da empresa. Fica em {@code applications} porque lê vagas e candidaturas, e esse módulo já depende de
 * {@code jobs}; em {@code companies} criaria ciclo, pois {@code jobs} depende de {@code companies}.
 */
@Service
public class CompanySummaryService {

	private final JobRepository jobRepository;
	private final ApplicationRepository applicationRepository;

	public CompanySummaryService(JobRepository jobRepository, ApplicationRepository applicationRepository) {
		this.jobRepository = jobRepository;
		this.applicationRepository = applicationRepository;
	}

	@Transactional(readOnly = true)
	public CompanySummaryResponse summarize(UUID companyUserId) {
		return CompanySummaryResponse.of(jobRepository.countOpenByCompanyUserId(companyUserId),
				applicationRepository.countByStatusForCompanyUser(companyUserId));
	}
}
