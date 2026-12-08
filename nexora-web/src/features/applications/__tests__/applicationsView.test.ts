import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises } from '@vue/test-utils'
import { ApiError } from '@/shared/api/apiError'
import { mountAt, resetDom, settle } from '@/test/mountApp'
import { jobApi } from '@/features/jobs/api/jobApi'
import { applicationApi } from '../api/applicationApi'

vi.mock('@/features/authentication/api/authApi', () => ({ authApi: { login: vi.fn(), register: vi.fn(), me: vi.fn() } }))
vi.mock('@/features/jobs/api/jobApi', () => ({ jobApi: { match: vi.fn() } }))
vi.mock('../api/applicationApi', () => ({ applicationApi: { listOwn: vi.fn(), readResume: vi.fn(), apply: vi.fn() } }))

const app = (id: string, status: string, resumeType = 'PLATFORM', title = `Vaga ${id}`, suspensionReason: string | null = null, suspendedAt: string | null = null, statusReason: string | null = null, matchScoreAtApplication: number | null = null) => ({
  id, jobId: `j${id}`, jobTitle: title, companyName: 'ACME Tech', status, resumeType, appliedAt: '2026-11-12T10:00:00Z', updatedAt: '2026-11-12T10:00:00Z',
  suspensionReason, suspendedAt, statusReason, matchScoreAtApplication,
})
const page = (content: unknown[], totalPages = 1) => ({ content, page: 0, size: 10, totalElements: content.length, totalPages })

describe('ApplicationsView', () => {
  beforeEach(() => resetDom())

  it('lists the history with a text status for each application', async () => {
    vi.mocked(applicationApi.listOwn).mockResolvedValue(page([app('1', 'SUBMITTED'), app('2', 'REJECTED'), app('3', 'APPROVED')]) as never)
    const { wrapper } = await mountAt('/estudante/candidaturas')
    const text = wrapper.text()
    expect(wrapper.findAll('article')).toHaveLength(3)
    expect(text).toContain('Enviada')
    expect(text).toContain('Rejeitada')
    expect(text).toContain('Aprovada')
    expect(text).toContain('Currículo do Nexora')
  })

  it('explains a suspension caused by a revoked affiliation, with the next step and the link to the affiliation page', async () => {
    vi.mocked(applicationApi.listOwn).mockResolvedValue(page([app('1', 'SUSPENDED', 'PLATFORM', 'Vaga 1', 'ACADEMIC_AFFILIATION_REVOKED', '2026-11-14T09:00:00Z')]) as never)
    const { wrapper } = await mountAt('/estudante/candidaturas')
    const text = wrapper.get('article').text()
    expect(text).toContain('Suspensa em')
    expect(text).toContain('seu vínculo acadêmico foi revogado')
    expect(text).toContain('novo vínculo')
    expect(text).toContain('Depois de regularizar o vínculo')
    expect(text).toContain('empresa responsável ou do administrador')
    expect(text).toContain('histórico')
    expect(wrapper.get('article a[href="/estudante/vinculo"]').text()).toContain('vínculo')
  })

  it('explains a suspension caused by a suspended university without saying the affiliation was revoked', async () => {
    vi.mocked(applicationApi.listOwn).mockResolvedValue(page([app('1', 'SUSPENDED', 'PDF', 'Vaga 1', 'UNIVERSITY_SUSPENDED', '2026-11-14T09:00:00Z')]) as never)
    const { wrapper } = await mountAt('/estudante/candidaturas')
    const text = wrapper.get('article').text()
    expect(text).toContain('conta da sua universidade foi suspensa')
    expect(text).not.toContain('foi revogado')
    expect(text).not.toContain('regularizar o vínculo')
    expect(text).toContain('Quando a administração reativar a universidade')
    expect(text).toContain('empresa responsável ou o administrador poderá reativar a candidatura')
    expect(wrapper.get('article a[href="/estudante/vinculo"]').text()).toContain('vínculo')
  })

  it('keeps a generic explanation when a suspended application has no recorded reason', async () => {
    vi.mocked(applicationApi.listOwn).mockResolvedValue(page([app('1', 'SUSPENDED')]) as never)
    const { wrapper } = await mountAt('/estudante/candidaturas')
    expect(wrapper.get('article').text()).toContain('vínculo acadêmico deixou de valer')
    expect(wrapper.get('article').text()).not.toContain('Suspensa em')
  })

  it('shows no suspension message for applications that are not suspended', async () => {
    vi.mocked(applicationApi.listOwn).mockResolvedValue(page([app('1', 'IN_REVIEW'), app('2', 'APPROVED')]) as never)
    const { wrapper } = await mountAt('/estudante/candidaturas')
    const text = wrapper.text()
    expect(text).not.toContain('Suspensa em')
    expect(text).not.toContain('suspensa porque')
    expect(wrapper.find('article a[href="/estudante/vinculo"]').exists()).toBe(false)
  })

  it('shows the company reason on a rejected application', async () => {
    vi.mocked(applicationApi.listOwn).mockResolvedValue(page([app('1', 'REJECTED', 'PLATFORM', 'Vaga 1', null, null, 'Perfil abaixo do esperado')]) as never)
    const { wrapper } = await mountAt('/estudante/candidaturas')
    const reason = wrapper.get('[data-testid="rejection-reason"]')
    expect(reason.text()).toContain('Motivo da rejeição')
    expect(reason.text()).toContain('Perfil abaixo do esperado')
  })

  it('shows no reason block for a rejection without reason or for other statuses', async () => {
    vi.mocked(applicationApi.listOwn).mockResolvedValue(page([app('1', 'REJECTED'), app('2', 'APPROVED', 'PLATFORM', 'Vaga 2', null, null, 'Nota interna')]) as never)
    const { wrapper } = await mountAt('/estudante/candidaturas')
    expect(wrapper.find('[data-testid="rejection-reason"]').exists()).toBe(false)
    expect(wrapper.text()).not.toContain('Motivo da rejeição')
  })

  describe('score at application', () => {
    const withScore = (score: number | null) => page([app('1', 'SUBMITTED', 'PLATFORM', 'Vaga 1', null, null, null, score)]) as never
    const current = (structured: number, hybrid = structured) => ({ jobId: 'j1', jobTitle: 'Vaga 1', match: { score: hybrid, structuredScore: structured, scoreType: hybrid === structured ? 'STRUCTURED' : 'HYBRID' } }) as never

    it('shows the score recorded at the moment of the application, without fetching anything', async () => {
      vi.mocked(applicationApi.listOwn).mockResolvedValue(withScore(72))
      const { wrapper } = await mountAt('/estudante/candidaturas')
      const block = wrapper.get('[data-testid="score-at-application"]')
      expect(block.text()).toContain('Nota no envio: 72/100')
      expect(block.text()).toContain('estruturada')
      expect(jobApi.match).not.toHaveBeenCalled()
    })

    it('compares with the current structured score only on request, saying how much it changed', async () => {
      vi.mocked(applicationApi.listOwn).mockResolvedValue(withScore(72))
      vi.mocked(jobApi.match).mockResolvedValue(current(80, 91))
      const { wrapper } = await mountAt('/estudante/candidaturas')
      await wrapper.get('[data-testid="compare-score"]').trigger('click')
      await flushPromises()
      expect(jobApi.match).toHaveBeenCalledWith('j1')
      const text = wrapper.get('[data-testid="score-at-application"]').text()
      expect(text).toContain('Nota estruturada atual: 80/100')
      expect(text).toContain('+8 desde o envio')
      expect(text).not.toContain('91')
    })

    it.each([[60, '−12 desde o envio'], [72, 'igual à do envio']])('describes a current score of %s as "%s"', async (now, phrase) => {
      vi.mocked(applicationApi.listOwn).mockResolvedValue(withScore(72))
      vi.mocked(jobApi.match).mockResolvedValue(current(now))
      const { wrapper } = await mountAt('/estudante/candidaturas')
      await wrapper.get('[data-testid="compare-score"]').trigger('click')
      await flushPromises()
      expect(wrapper.get('[data-testid="score-at-application"]').text()).toContain(phrase)
    })

    it('says so when there is no recorded score and offers no comparison', async () => {
      vi.mocked(applicationApi.listOwn).mockResolvedValue(withScore(null))
      const { wrapper } = await mountAt('/estudante/candidaturas')
      expect(wrapper.get('[data-testid="score-at-application"]').text()).toContain('Nota no envio: não registrada')
      expect(wrapper.find('[data-testid="compare-score"]').exists()).toBe(false)
    })

    it('explains when the current score cannot be calculated, for example a closed job', async () => {
      vi.mocked(applicationApi.listOwn).mockResolvedValue(withScore(72))
      vi.mocked(jobApi.match).mockRejectedValue(new ApiError(404, 'JOB_NOT_FOUND', 'Vaga não encontrada.'))
      const { wrapper } = await mountAt('/estudante/candidaturas')
      await wrapper.get('[data-testid="compare-score"]').trigger('click')
      await flushPromises()
      const text = wrapper.get('[data-testid="score-at-application"]').text()
      expect(text).toContain('Não foi possível calcular a nota atual')
      expect(text).toContain('Nota no envio: 72/100')
    })
  })

  it('the status filter really filters through the API and the URL', async () => {
    vi.mocked(applicationApi.listOwn).mockResolvedValue(page([app('1', 'SUBMITTED')]) as never)
    const { wrapper, router } = await mountAt('/estudante/candidaturas')
    expect(applicationApi.listOwn).toHaveBeenLastCalledWith('', 0)
    await wrapper.get('select[name="status"]').setValue('SUSPENDED')
    await settle()
    expect(router.currentRoute.value.query).toEqual({ status: 'SUSPENDED' })
    expect(applicationApi.listOwn).toHaveBeenLastCalledWith('SUSPENDED', 0)
  })

  it('has an empty state for no applications and another when the filter matches none', async () => {
    vi.mocked(applicationApi.listOwn).mockResolvedValue(page([]) as never)
    const { wrapper } = await mountAt('/estudante/candidaturas')
    expect(wrapper.text()).toContain('Você ainda não se candidatou a nenhuma vaga')
    const filtered = await mountAt('/estudante/candidaturas?status=REJECTED')
    expect(filtered.wrapper.text()).toContain('Nenhuma candidatura com esta situação')
  })

  it('shows the snapshot actually sent, read-only, and lets the student hide it', async () => {
    vi.mocked(applicationApi.listOwn).mockResolvedValue(page([app('1', 'SUBMITTED')]) as never)
    vi.mocked(applicationApi.readResume).mockResolvedValue({
      kind: 'snapshot',
      snapshot: {
        profile: { fullName: 'Ana Souza', course: 'Sistemas', institution: 'UFAPE', location: 'Garanhuns - PE', summary: 'Quero backend.' },
        resume: { education: [], experiences: [], projects: [{ name: 'Nexora', description: 'TCC', url: 'https://github.com/x/nexora' }], courses: [], softSkills: [], interests: [], links: {}, interestAreas: [], preferredWorkModels: [] },
        skills: [{ id: 's1', name: 'Java' }],
      },
    })
    const { wrapper } = await mountAt('/estudante/candidaturas')
    const button = () => wrapper.findAll('button').find((b) => b.text().includes('currículo enviado'))!
    await button().trigger('click')
    await settle()
    expect(applicationApi.readResume).toHaveBeenCalledWith('1')
    expect(wrapper.text()).toContain('Ana Souza')
    expect(wrapper.text()).toContain('Nexora')
    expect(wrapper.text()).toContain('Java')
    expect(wrapper.text()).toContain('não muda quando você edita')
    await button().trigger('click')
    expect(wrapper.text()).not.toContain('Ana Souza')
  })

  it('downloads the private PDF through an object URL, without a public link', async () => {
    vi.mocked(applicationApi.listOwn).mockResolvedValue(page([app('1', 'IN_REVIEW', 'PDF')]) as never)
    vi.mocked(applicationApi.readResume).mockResolvedValue({ kind: 'pdf', blob: new Blob(['%PDF-']), filename: 'cv-ana.pdf' })
    const create = vi.fn(() => 'blob:fake')
    const revoke = vi.fn()
    Object.assign(URL, { createObjectURL: create, revokeObjectURL: revoke })
    const click = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => {})
    const { wrapper } = await mountAt('/estudante/candidaturas')
    await wrapper.findAll('button').find((b) => b.text() === 'Baixar PDF enviado')!.trigger('click')
    await settle()
    expect(create).toHaveBeenCalled()
    expect(click).toHaveBeenCalled()
    expect(revoke).toHaveBeenCalledWith('blob:fake')
    expect(wrapper.text()).toContain('cv-ana.pdf baixado')
  })

  it('shows the API error when the resume cannot be read', async () => {
    vi.mocked(applicationApi.listOwn).mockResolvedValue(page([app('1', 'SUBMITTED')]) as never)
    vi.mocked(applicationApi.readResume).mockRejectedValue(new ApiError(404, 'APPLICATION_NOT_FOUND', 'Candidatura não encontrada.'))
    const { wrapper } = await mountAt('/estudante/candidaturas')
    await wrapper.findAll('button').find((b) => b.text().includes('currículo enviado'))!.trigger('click')
    await flushPromises()
    expect(wrapper.get('[role="alert"]').text()).toContain('não encontrada')
  })

  it('paginates with the API page number', async () => {
    vi.mocked(applicationApi.listOwn).mockResolvedValue({ ...page([app('1', 'SUBMITTED')], 3) } as never)
    const { wrapper } = await mountAt('/estudante/candidaturas')
    await wrapper.findAll('button').find((b) => b.text() === 'Próxima')!.trigger('click')
    await settle()
    expect(applicationApi.listOwn).toHaveBeenLastCalledWith('', 1)
  })
})
