package br.com.nexora.matching.semantic;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.stereotype.Component;

import br.com.nexora.jobs.entity.Job;
import br.com.nexora.students.entity.Student;
import br.com.nexora.users.entity.User;
import br.com.nexora.users.repository.UserRepository;

/**
 * Decide quem pode ter texto enviado ao provedor semântico. Um par estudante–vaga só vai ao provedor se o estudante E a
 * empresa dona da vaga estiverem autorizados (o texto de cada um é dado do respectivo titular). Sem restrição, todos podem.
 * Nunca registra e-mails; só a quantidade de contas autorizadas.
 */
@Component
public class SemanticAccessPolicy {

	private static final Logger log = LoggerFactory.getLogger(SemanticAccessPolicy.class);

	private final SemanticAccessProperties properties;
	private final UserRepository userRepository;

	public SemanticAccessPolicy(SemanticAccessProperties properties, UserRepository userRepository) {
		this.properties = properties;
		this.userRepository = userRepository;
	}

	@EventListener(ApplicationReadyEvent.class)
	void announce() {
		if (properties.restrictToAllowlist()) {
			log.info("Semantic matching restricted to the allowlist ({} configured account(s)); all other accounts use the structured score",
					properties.allowedEmails().size());
		}
	}

	public boolean isRestricted() {
		return properties.restrictToAllowlist();
	}

	public boolean allows(Student student) {
		return !isRestricted() || allowedUserIds().contains(student.getUserId());
	}

	public boolean allows(Job job) {
		return !isRestricted() || allowedUserIds().contains(job.getCompany().getUserId());
	}

	/** Resolve os e-mails autorizados (poucos) para ids de usuário; e-mail sem conta simplesmente não conta. */
	private Set<UUID> allowedUserIds() {
		Set<UUID> ids = new HashSet<>();
		for (String email : properties.allowedEmails()) {
			userRepository.findByEmail(User.normalizeEmail(email)).map(User::getId).ifPresent(ids::add);
		}
		return ids;
	}
}
