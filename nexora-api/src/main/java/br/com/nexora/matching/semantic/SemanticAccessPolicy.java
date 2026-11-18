package br.com.nexora.matching.semantic;

import java.util.Set;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import br.com.nexora.jobs.entity.Job;
import br.com.nexora.students.entity.Student;

/**
 * Decide quem pode ter texto enviado ao provedor semântico. Um par estudante–vaga só vai ao provedor se o estudante E a
 * empresa dona da vaga estiverem autorizados (o texto de cada um é dado do respectivo titular). A autorização é por ID
 * imutável da conta. Sem restrição, todos podem. Nunca registra IDs; só a quantidade de contas autorizadas.
 */
@Component
public class SemanticAccessPolicy {

	private static final Logger log = LoggerFactory.getLogger(SemanticAccessPolicy.class);

	private final boolean restricted;
	private final Set<UUID> allowedUserIds;

	public SemanticAccessPolicy(SemanticAccessProperties properties) {
		this.restricted = properties.restrictToAllowlist();
		this.allowedUserIds = properties.userIds();
	}

	@EventListener(ApplicationReadyEvent.class)
	void announce() {
		if (restricted) {
			log.info("Semantic matching restricted to the allowlist ({} configured account(s)); all other accounts use the structured score",
					allowedUserIds.size());
		}
	}

	public boolean isRestricted() {
		return restricted;
	}

	public boolean allows(Student student) {
		return !restricted || allowedUserIds.contains(student.getUserId());
	}

	public boolean allows(Job job) {
		return !restricted || allowedUserIds.contains(job.getCompany().getUserId());
	}
}
