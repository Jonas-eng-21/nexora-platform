package br.com.nexora.jobs.controller;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import java.math.BigDecimal;

import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.com.nexora.jobs.dto.PublicJobDetail;
import br.com.nexora.jobs.dto.PublicJobSummary;
import br.com.nexora.jobs.entity.JobLevel;
import br.com.nexora.jobs.entity.JobShift;
import br.com.nexora.jobs.service.PublicJobService;
import br.com.nexora.shared.domain.AreaCatalogController.AreaResponse;
import br.com.nexora.shared.domain.ProfessionalArea;
import br.com.nexora.shared.domain.WorkModel;
import br.com.nexora.shared.dto.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/** Leitura pública (sem autenticação) para a página inicial e o catálogo de vagas. Somente GET. */
@RestController
@RequestMapping("/api/v1/public")
@Tag(name = "Público")
public class PublicJobController {

	private static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.asc("id"));
	private static final int MAX_PAGE_SIZE = 50;

	private final PublicJobService publicJobService;

	public PublicJobController(PublicJobService publicJobService) {
		this.publicJobService = publicJobService;
	}

	@GetMapping("/jobs")
	@Operation(summary = "Pesquisar vagas abertas sem autenticação",
			description = "Somente vagas abertas, não excluídas e de empresas ativas. Filtros: termo livre (search), "
					+ "área, localização, modelo de trabalho e nível. Tamanho de página máximo: 50.")
	public PageResponse<PublicJobSummary> search(
			@RequestParam(required = false) String search,
			@RequestParam(required = false) ProfessionalArea area,
			@RequestParam(required = false) String location,
			@RequestParam(required = false) WorkModel workModel,
			@RequestParam(required = false) JobLevel level,
			@RequestParam(required = false) JobShift shift,
			@RequestParam(required = false) BigDecimal minSalary,
			@RequestParam(required = false) Integer maxDurationMonths,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "10") int size) {
		return PageResponse.from(
				publicJobService.search(search, area, location, workModel, level, shift, minSalary, maxDurationMonths,
						PageResponse.pageable(page, size, MAX_PAGE_SIZE, NEWEST_FIRST)),
				summary -> summary);
	}

	@GetMapping("/jobs/{jobId}")
	@Operation(summary = "Consultar o detalhe público de uma vaga aberta",
			description = "404 JOB_NOT_FOUND para vaga inexistente, excluída, encerrada ou de empresa suspensa.")
	public PublicJobDetail getDetail(@PathVariable UUID jobId) {
		return publicJobService.getDetail(jobId);
	}

	@GetMapping("/areas")
	@Operation(summary = "Listar o catálogo fixo de áreas de atuação, para o filtro da página pública")
	public List<AreaResponse> areas() {
		return Arrays.stream(ProfessionalArea.values())
				.map(area -> new AreaResponse(area, area.getLabel()))
				.toList();
	}
}
