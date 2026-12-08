package br.com.nexora.applications.service;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.nexora.applications.dto.StudentApplicationsSummaryResponse;
import br.com.nexora.applications.repository.ApplicationRepository;

/** Indicadores do estudante. Fica em {@code applications}: lê candidaturas, e {@code students} não depende deste módulo. */
@Service
public class StudentSummaryService {

	private final ApplicationRepository applicationRepository;

	public StudentSummaryService(ApplicationRepository applicationRepository) {
		this.applicationRepository = applicationRepository;
	}

	@Transactional(readOnly = true)
	public StudentApplicationsSummaryResponse summarize(UUID studentUserId) {
		return StudentApplicationsSummaryResponse.of(applicationRepository.countByStatusForStudentUser(studentUserId));
	}
}
