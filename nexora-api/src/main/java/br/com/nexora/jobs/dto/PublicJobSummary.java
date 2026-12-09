package br.com.nexora.jobs.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import br.com.nexora.jobs.entity.Job;
import br.com.nexora.jobs.entity.JobLevel;
import br.com.nexora.jobs.entity.JobShift;
import br.com.nexora.jobs.entity.JobSkill;
import br.com.nexora.jobs.entity.SkillRequirement;
import br.com.nexora.shared.domain.ProfessionalArea;
import br.com.nexora.shared.domain.WorkModel;
import br.com.nexora.skills.entity.Skill;

/**
 * Vaga como o visitante a vê na listagem: sem identificador interno da empresa, sem status e sem a descrição
 * completa (apenas um trecho). Montado dentro da transação, pois empresa e competências são carregadas sob demanda.
 */
public record PublicJobSummary(UUID id, String title, String companyName, String excerpt, ProfessionalArea area,
		String location, WorkModel workModel, JobLevel level, List<String> requiredSkills, Instant createdAt,
		JobShift shift, BigDecimal salaryMin, BigDecimal salaryMax, Integer durationMonths) {

	private static final int EXCERPT_LENGTH = 200;

	public static PublicJobSummary from(Job job) {
		return new PublicJobSummary(job.getId(), job.getTitle(), job.getCompany().getName(),
				excerpt(job.getDescription()), job.getArea(), job.getLocation(), job.getWorkModel(), job.getLevel(),
				skillNames(job, SkillRequirement.REQUIRED), job.getCreatedAt(), job.getShift(), job.getSalaryMin(),
				job.getSalaryMax(), job.getDurationMonths());
	}

	static List<String> skillNames(Job job, SkillRequirement requirement) {
		return job.getSkills().stream()
				.filter(skill -> skill.getRequirement() == requirement)
				.map(JobSkill::getSkill)
				.sorted(Comparator.comparing(Skill::getNormalizedName))
				.map(Skill::getName)
				.toList();
	}

	private static String excerpt(String description) {
		String flat = description.strip().replaceAll("\\s+", " ");
		return flat.length() <= EXCERPT_LENGTH ? flat : flat.substring(0, EXCERPT_LENGTH).stripTrailing() + "…";
	}
}
