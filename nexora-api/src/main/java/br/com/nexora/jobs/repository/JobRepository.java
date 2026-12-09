package br.com.nexora.jobs.repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import br.com.nexora.jobs.entity.Job;
import br.com.nexora.jobs.entity.JobLevel;
import br.com.nexora.jobs.entity.JobShift;
import br.com.nexora.jobs.entity.JobStatus;
import br.com.nexora.shared.domain.ProfessionalArea;
import br.com.nexora.shared.domain.WorkModel;

public interface JobRepository extends JpaRepository<Job, UUID> {

	Optional<Job> findByIdAndDeletedAtIsNull(UUID id);

	/** Vagas abertas e não excluídas da empresa dona da conta (uma consulta, sem carregar entidades). */
	@Query("""
			SELECT count(j) FROM Job j
			WHERE j.company.userId = :userId
			  AND j.deletedAt IS NULL
			  AND j.status = br.com.nexora.jobs.entity.JobStatus.OPEN
			""")
	long countOpenByCompanyUserId(@Param("userId") UUID userId);

	Optional<Job> findByIdAndCompanyIdAndDeletedAtIsNull(UUID id, UUID companyId);

	@Query("""
			SELECT j FROM Job j
			WHERE j.id = :id
			  AND j.deletedAt IS NULL
			  AND j.status = br.com.nexora.jobs.entity.JobStatus.OPEN
			  AND EXISTS (
			      SELECT 1 FROM User u
			      WHERE u.id = j.company.userId
			        AND u.status = br.com.nexora.users.entity.AccountStatus.ACTIVE
			  )
			""")
	Optional<Job> findOpenFromActiveCompanyById(@Param("id") UUID id);

	/** Vagas abertas de empresas ativas, sem filtros, já com a empresa carregada. Usada pelas recomendações. */
	@EntityGraph(attributePaths = "company")
	@Query("""
			SELECT j FROM Job j
			WHERE j.deletedAt IS NULL
			  AND j.status = br.com.nexora.jobs.entity.JobStatus.OPEN
			  AND EXISTS (
			      SELECT 1 FROM User u
			      WHERE u.id = j.company.userId
			        AND u.status = br.com.nexora.users.entity.AccountStatus.ACTIVE
			  )
			""")
	List<Job> findOpenFromActiveCompanies(Pageable pageable);

	@Query("""
			SELECT j FROM Job j
			WHERE j.company.id = :companyId
			  AND j.deletedAt IS NULL
			  AND (:status IS NULL OR j.status = :status)
			""")
	Page<Job> findActiveByCompanyId(@Param("companyId") UUID companyId, @Param("status") JobStatus status,
			Pageable pageable);

	@Query("""
			SELECT j FROM Job j
			WHERE j.deletedAt IS NULL
			  AND j.status = br.com.nexora.jobs.entity.JobStatus.OPEN
			  AND EXISTS (
			      SELECT 1 FROM User u
			      WHERE u.id = j.company.userId
			        AND u.status = br.com.nexora.users.entity.AccountStatus.ACTIVE
			  )
			  AND (:search = '' OR LOWER(j.title) LIKE CONCAT('%', :search, '%')
			       OR LOWER(j.description) LIKE CONCAT('%', :search, '%')
			       OR LOWER(j.company.name) LIKE CONCAT('%', :search, '%'))
			  AND (:area IS NULL OR j.area = :area)
			  AND (:location = '' OR LOWER(COALESCE(j.location, '')) LIKE CONCAT('%', :location, '%'))
			  AND (:workModel IS NULL OR j.workModel = :workModel)
			  AND (:level IS NULL OR j.level = :level)
			  AND (:shift IS NULL OR j.shift = :shift)
			  AND (:minSalary IS NULL OR COALESCE(j.salaryMax, j.salaryMin) >= :minSalary)
			  AND (:maxDuration IS NULL OR j.durationMonths <= :maxDuration)
			""")
	Page<Job> searchOpen(@Param("search") String search, @Param("area") ProfessionalArea area,
			@Param("location") String location, @Param("workModel") WorkModel workModel,
			@Param("level") JobLevel level, @Param("shift") JobShift shift, @Param("minSalary") BigDecimal minSalary, @Param("maxDuration") Integer maxDuration,
			Pageable pageable);

	@Query("""
			SELECT j FROM Job j
			WHERE j.deletedAt IS NULL
			  AND j.status = br.com.nexora.jobs.entity.JobStatus.OPEN
			  AND EXISTS (
			      SELECT 1 FROM User u
			      WHERE u.id = j.company.userId
			        AND u.status = br.com.nexora.users.entity.AccountStatus.ACTIVE
			  )
			  AND (:search = '' OR LOWER(j.title) LIKE CONCAT('%', :search, '%')
			       OR LOWER(j.description) LIKE CONCAT('%', :search, '%')
			       OR LOWER(j.company.name) LIKE CONCAT('%', :search, '%'))
			  AND (:area IS NULL OR j.area = :area)
			  AND (:location = '' OR LOWER(COALESCE(j.location, '')) LIKE CONCAT('%', :location, '%'))
			  AND (:workModel IS NULL OR j.workModel = :workModel)
			  AND (:level IS NULL OR j.level = :level)
			  AND (:shift IS NULL OR j.shift = :shift)
			  AND (:minSalary IS NULL OR COALESCE(j.salaryMax, j.salaryMin) >= :minSalary)
			  AND (:maxDuration IS NULL OR j.durationMonths <= :maxDuration)
			  AND EXISTS (SELECT 1 FROM j.skills js WHERE js.skill.id = :skillId)
			""")
	Page<Job> searchOpenBySkill(@Param("search") String search, @Param("area") ProfessionalArea area,
			@Param("location") String location, @Param("workModel") WorkModel workModel,
			@Param("level") JobLevel level, @Param("shift") JobShift shift, @Param("minSalary") BigDecimal minSalary, @Param("maxDuration") Integer maxDuration,
			@Param("skillId") UUID skillId, Pageable pageable);
}
