package br.com.nexora.universities.service;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.nexora.universities.dto.UniversityAffiliationsSummaryResponse;
import br.com.nexora.universities.repository.UniversityAffiliationRepository;

@Service
public class UniversitySummaryService {

	private final UniversityAffiliationRepository affiliationRepository;

	public UniversitySummaryService(UniversityAffiliationRepository affiliationRepository) {
		this.affiliationRepository = affiliationRepository;
	}

	@Transactional(readOnly = true)
	public UniversityAffiliationsSummaryResponse summarize(UUID universityUserId) {
		return UniversityAffiliationsSummaryResponse.of(affiliationRepository.countByStatusForUniversityUser(universityUserId));
	}
}
