import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '@/shared/api/apiError'
import { mountAt, resetDom } from '@/test/mountApp'
import { resetAreasCache } from '../composables/useAreas'
import { applicationApi } from '@/features/applications/api/applicationApi'
import { jobApi } from '@/features/jobs/api/jobApi'
import { affiliationApi } from '@/features/universities/api/affiliationApi'
import { studentApi } from '../api/studentApi'

vi.mock('@/features/authentication/api/authApi', () => ({ authApi: { login: vi.fn(), register: vi.fn(), me: vi.fn() } }))
vi.mock('../api/studentApi', () => ({ studentApi: { getProfile: vi.fn(), getSkills: vi.fn(), getResume: vi.fn(), listAreas: vi.fn() } }))
vi.mock('@/features/universities/api/affiliationApi', () => ({ affiliationApi: { eligibility: vi.fn() } }))
vi.mock('@/features/applications/api/applicationApi', () => ({ applicationApi: { listOwn: vi.fn(), summary: vi.fn() } }))
vi.mock('@/features/jobs/api/jobApi', () => ({ jobApi: { recommended: vi.fn() } }))

const summaryOf = (over: Record<string, number> = {}) => {
  const byStatus = { SUBMITTED: 0, IN_REVIEW: 0, APPROVED: 0, REJECTED: 0, SUSPENDED: 0, ...over }
  const total = Object.values(byStatus).reduce((a, b) => a + b, 0)
  return { totalApplications: total, inProgressCount: byStatus.SUBMITTED + byStatus.IN_REVIEW, applicationsByStatus: byStatus }
}
const page = (content: unknown[]) => ({ content, page: 0, size: 3, totalElements: content.length, totalPages: 1 })

describe('StudentHomeView', () => {
  beforeEach(() => {
    resetDom()
    resetAreasCache()
    vi.mocked(studentApi.getResume).mockResolvedValue({ interestAreas: ['BACKEND'] } as never)
    vi.mocked(studentApi.listAreas).mockResolvedValue([])
    vi.mocked(applicationApi.summary).mockResolvedValue(summaryOf() as never)
  })

  it('opens on the real pending tasks for a brand-new student, each with a working link', async () => {
    vi.mocked(studentApi.getProfile).mockRejectedValue(new ApiError(404, 'STUDENT_PROFILE_NOT_FOUND', 'x'))
    vi.mocked(studentApi.getSkills).mockRejectedValue(new ApiError(404, 'STUDENT_PROFILE_NOT_FOUND', 'x'))
    vi.mocked(studentApi.getResume).mockRejectedValue(new ApiError(404, 'STUDENT_PROFILE_NOT_FOUND', 'x'))
    vi.mocked(affiliationApi.eligibility).mockResolvedValue({ eligible: false })
    vi.mocked(applicationApi.listOwn).mockResolvedValue(page([]) as never)
    vi.mocked(jobApi.recommended).mockRejectedValue(new ApiError(404, 'STUDENT_PROFILE_NOT_FOUND', 'x'))
    const { wrapper } = await mountAt('/estudante')
    expect(wrapper.text()).toContain('5 de 5 passos pendentes')
    expect(wrapper.text()).toContain('Preencha seu perfil para ver recomendações')
    const hrefs = wrapper.findAll('ol a').map((a) => a.attributes('href'))
    expect(hrefs).toEqual(['/estudante/perfil', '/estudante/perfil', '/estudante/curriculo', '/estudante/vinculo', '/estudante/vagas'])
    expect(wrapper.text()).not.toMatch(/bem-vind/i)
  })

  it('marks completed steps and lists recommendations and recent applications', async () => {
    vi.mocked(studentApi.getProfile).mockResolvedValue({ id: 'p', fullName: 'Ana', course: null, institution: null, location: null, summary: null })
    vi.mocked(studentApi.getSkills).mockResolvedValue([{ id: 's1', name: 'Java' }])
    vi.mocked(affiliationApi.eligibility).mockResolvedValue({ eligible: true })
    vi.mocked(applicationApi.listOwn).mockResolvedValue(page([{ id: 'a1', jobId: 'j1', jobTitle: 'Estágio Backend', companyName: 'ACME', status: 'IN_REVIEW', resumeType: 'PDF', appliedAt: '2026-11-12T10:00:00Z', updatedAt: '2026-11-12T10:00:00Z' }]) as never)
    vi.mocked(jobApi.recommended).mockResolvedValue(page([]) as never)
    const { wrapper } = await mountAt('/estudante')
    expect(wrapper.text()).toContain('Tudo pronto')
    expect(wrapper.text()).toContain('Estágio Backend')
    expect(wrapper.text()).toContain('Em análise')
    expect(wrapper.text()).toContain('Nenhuma vaga recomendada no momento')
  })

  it('keeps the interest-areas step pending while the resume has no areas and marks it done once it has', async () => {
    vi.mocked(studentApi.getProfile).mockResolvedValue({ id: 'p', fullName: 'Ana', course: null, institution: null, location: null, summary: null })
    vi.mocked(studentApi.getSkills).mockResolvedValue([{ id: 's1', name: 'Java' }])
    vi.mocked(affiliationApi.eligibility).mockResolvedValue({ eligible: true })
    vi.mocked(applicationApi.listOwn).mockResolvedValue(page([]) as never)
    vi.mocked(jobApi.recommended).mockResolvedValue(page([]) as never)
    vi.mocked(studentApi.getResume).mockResolvedValue({ interestAreas: [] } as never)
    const pendingView = await mountAt('/estudante')
    expect(pendingView.wrapper.text()).toContain('Escolher áreas de interesse')
    expect(pendingView.wrapper.findAll('ol a').map((a) => a.attributes('href'))).toContain('/estudante/curriculo')
    resetDom()
    vi.mocked(studentApi.getResume).mockResolvedValue({ interestAreas: ['BACKEND'] } as never)
    const doneView = await mountAt('/estudante')
    expect(doneView.wrapper.text()).toContain('Escolher áreas de interesse')
    expect(doneView.wrapper.findAll('ol a').map((a) => a.attributes('href'))).not.toContain('/estudante/curriculo')
  })

  it('warns about suspended applications from the summary, with a link to them, and stays quiet when there are none', async () => {
    vi.mocked(studentApi.getProfile).mockResolvedValue({ id: 'p', fullName: 'Ana', course: null, institution: null, location: null, summary: null })
    vi.mocked(studentApi.getSkills).mockResolvedValue([{ id: 's1', name: 'Java' }])
    vi.mocked(affiliationApi.eligibility).mockResolvedValue({ eligible: false })
    vi.mocked(jobApi.recommended).mockResolvedValue(page([]) as never)
    vi.mocked(applicationApi.listOwn).mockResolvedValue(page([]) as never)
    vi.mocked(applicationApi.summary).mockResolvedValue(summaryOf({ SUSPENDED: 2 }) as never)
    const warned = await mountAt('/estudante')
    const alert = warned.wrapper.get('[data-testid="suspended-notice"]')
    expect(alert.text()).toContain('2 candidaturas suspensas')
    expect(alert.get('a').attributes('href')).toBe('/estudante/candidaturas?status=SUSPENDED')
    expect(applicationApi.listOwn).not.toHaveBeenCalledWith('SUSPENDED', 0, 1) // sem a chamada extra de antes
    resetDom()
    vi.mocked(applicationApi.summary).mockResolvedValue(summaryOf() as never)
    const quiet = await mountAt('/estudante')
    expect(quiet.wrapper.find('[data-testid="suspended-notice"]').exists()).toBe(false)
  })

  describe('indicators', () => {
    beforeEach(() => {
      vi.mocked(studentApi.getProfile).mockResolvedValue({ id: 'p', fullName: 'Ana', course: null, institution: null, location: null, summary: null })
      vi.mocked(studentApi.getSkills).mockResolvedValue([{ id: 's1', name: 'Java' }])
      vi.mocked(affiliationApi.eligibility).mockResolvedValue({ eligible: true })
      vi.mocked(jobApi.recommended).mockResolvedValue(page([]) as never)
      vi.mocked(applicationApi.listOwn).mockResolvedValue(page([]) as never)
    })

    it('shows total, in progress and the distribution by status, after the tasks', async () => {
      vi.mocked(applicationApi.summary).mockResolvedValue(summaryOf({ SUBMITTED: 2, IN_REVIEW: 1, APPROVED: 1, REJECTED: 2 }) as never)
      const { wrapper } = await mountAt('/estudante')
      const block = wrapper.get('[data-testid="indicators"]')
      expect(applicationApi.summary).toHaveBeenCalledTimes(1)
      expect(block.text()).toContain('Candidaturas enviadas')
      expect(block.text()).toContain('Em andamento')
      for (const label of ['Enviada', 'Em análise', 'Aprovada', 'Rejeitada', 'Suspensa']) expect(block.text()).toContain(label)
      expect(block.findAll('[role="progressbar"]')).toHaveLength(5)
      expect(wrapper.text().indexOf('Para se candidatar')).toBeLessThan(wrapper.text().indexOf('Indicadores'))
      expect(wrapper.text()).not.toMatch(/bem-vind/i)
    })

    it('shows zeros without bars when there are no applications', async () => {
      const { wrapper } = await mountAt('/estudante')
      const block = wrapper.get('[data-testid="indicators"]')
      expect(block.text()).toContain('Você ainda não enviou candidaturas')
      expect(block.findAll('[role="progressbar"]')).toHaveLength(0)
    })

    it('reports a summary failure inside the block and keeps the rest of the page', async () => {
      vi.mocked(applicationApi.summary).mockRejectedValue(new ApiError(500, 'INTERNAL_ERROR', 'x'))
      const { wrapper } = await mountAt('/estudante')
      expect(wrapper.find('[data-testid="indicators"] [role="alert"]').exists()).toBe(true)
      expect(wrapper.text()).toContain('Para se candidatar')
      expect(wrapper.find('[data-testid="suspended-notice"]').exists()).toBe(false)
    })
  })
})
