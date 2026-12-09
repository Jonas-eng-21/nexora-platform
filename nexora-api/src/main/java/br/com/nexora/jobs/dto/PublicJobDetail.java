package br.com.nexora.jobs.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import br.com.nexora.companies.entity.Company;
import br.com.nexora.jobs.entity.Job;
import br.com.nexora.jobs.entity.JobLevel;
import br.com.nexora.jobs.entity.JobShift;
import br.com.nexora.jobs.entity.SkillRequirement;
import br.com.nexora.shared.domain.ProfessionalArea;
import br.com.nexora.shared.domain.WorkModel;

/** Detalhe público de uma vaga aberta, com os dados públicos da empresa e sem nenhum identificador interno dela. */
public record PublicJobDetail(UUID id, String title, String description, ProfessionalArea area, String location,
		WorkModel workModel, JobLevel level, List<String> requiredSkills, List<String> desiredSkills,
		Instant createdAt, PublicCompany company, JobShift shift, BigDecimal salaryMin, BigDecimal salaryMax,
		Integer durationMonths) {

	public record PublicCompany(String name, String sector, String description, String location) {

		static PublicCompany from(Company company) {
			return new PublicCompany(company.getName(), company.getSector(), company.getDescription(),
					company.getLocation());
		}
	}

	public static PublicJobDetail from(Job job) {
		return new PublicJobDetail(job.getId(), job.getTitle(), job.getDescription(), job.getArea(),
				job.getLocation(), job.getWorkModel(), job.getLevel(),
				PublicJobSummary.skillNames(job, SkillRequirement.REQUIRED),
				PublicJobSummary.skillNames(job, SkillRequirement.DESIRED), job.getCreatedAt(),
				PublicCompany.from(job.getCompany()), job.getShift(), job.getSalaryMin(), job.getSalaryMax(),
				job.getDurationMonths());
	}
}
