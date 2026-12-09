import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import App from '@/app/App.vue'
import { createAppRouter } from '@/app/router'
import { ApiError } from '@/shared/api/apiError'
import { tokenStorage } from '@/shared/api/tokenStorage'
import { authApi } from '@/features/authentication/api/authApi'
import { mountAt, resetDom, settle } from '@/test/mountApp'
import { publicJobApi } from '../api/publicJobApi'
import { resetPublicAreasCache } from '../composables/usePublicAreas'

vi.mock('@/features/authentication/api/authApi', () => ({ authApi: { login: vi.fn(), register: vi.fn(), me: vi.fn() } }))
vi.mock('../api/publicJobApi', () => ({ publicJobApi: { search: vi.fn(), get: vi.fn(), listAreas: vi.fn() } }))
vi.mock('@/features/students/api/studentApi', () => ({ studentApi: { listAreas: vi.fn().mockResolvedValue([]), getSkills: vi.fn().mockResolvedValue([]), getResume: vi.fn().mockResolvedValue({}) } }))
vi.mock('@/features/jobs/api/jobApi', () => ({ jobApi: { search: vi.fn(), get: vi.fn(), recommended: vi.fn(), match: vi.fn() } }))

const ID = '3f2b8c1e-9a4d-4e6f-8b1a-2c3d4e5f6a7b'
const job = (id: string, title: string, extra = {}) => ({
  id, title, companyName: 'Agrotec Garanhuns', excerpt: 'Evolução de painéis web em Vue 3.', area: 'FRONTEND', location: 'Garanhuns, PE',
  workModel: 'HYBRID', level: 'JUNIOR', requiredSkills: ['Vue 3', 'TypeScript'], createdAt: '2026-11-21T10:00:00Z', ...extra,
})
const detail = (extra = {}) => ({
  id: ID, title: 'Desenvolvedor front-end júnior', description: 'Evolução de painéis web.\nSegunda linha.', area: 'FRONTEND', location: 'Garanhuns, PE',
  workModel: 'HYBRID', level: 'JUNIOR', requiredSkills: ['Vue 3', 'Git'], desiredSkills: ['Tailwind CSS'], createdAt: '2026-11-21T10:00:00Z',
  company: { name: 'Agrotec Garanhuns', sector: 'Tecnologia para o agronegócio', description: 'Sistemas para cooperativas.', location: 'Garanhuns, PE' }, ...extra,
})
const page = <T>(content: T[], extra = {}) => ({ content, page: 0, size: 10, totalElements: content.length, totalPages: 1, ...extra })

async function mountVisitor(path: string) {
  const pinia = createPinia()
  setActivePinia(pinia)
  const router = createAppRouter()
  await router.push(path)
  await router.isReady()
  const wrapper = mount(App, { global: { plugins: [pinia, router] }, attachTo: document.body })
  await settle()
  return { wrapper, router }
}

beforeEach(() => {
  resetDom()
  resetPublicAreasCache()
  vi.mocked(publicJobApi.listAreas).mockResolvedValue([{ code: 'FRONTEND', label: 'Front-end' }, { code: 'BACKEND', label: 'Back-end' }])
  vi.mocked(publicJobApi.search).mockResolvedValue(page([job('j1', 'Desenvolvedor front-end júnior'), job('j2', 'Estágio back-end', { area: 'BACKEND' })]) as never)
})

describe('public catalog (/vagas)', () => {
  it('lists the jobs for a visitor, with company, details and a link to each public page', async () => {
    const { wrapper } = await mountVisitor('/vagas')
    const cards = wrapper.findAll('article')
    expect(cards).toHaveLength(2)
    expect(cards[0]!.text()).toContain('Desenvolvedor front-end júnior')
    expect(cards[0]!.text()).toContain('Agrotec Garanhuns')
    expect(cards[0]!.text()).toContain('Híbrido')
    expect(cards[0]!.text()).toContain('Front-end')
    expect(cards[0]!.get('a').attributes('href')).toBe('/vagas/j1')
    expect(wrapper.text()).toContain('2 vagas encontradas')
    expect(wrapper.text()).toContain('projeto acadêmico')
  })

  it('reads filters and page from the URL and sends them to the public API', async () => {
    await mountVisitor('/vagas?busca=vue&area=FRONTEND&modelo=REMOTE&nivel=JUNIOR&local=Garanhuns&pagina=1')
    expect(publicJobApi.search).toHaveBeenLastCalledWith({ search: 'vue', area: 'FRONTEND', workModel: 'REMOTE', level: 'JUNIOR', location: 'Garanhuns', shift: '', minSalary: '', maxDuration: '' }, 1)
  })

  it('applies the search term to the URL and reloads, keeping the other filters', async () => {
    const { wrapper, router } = await mountVisitor('/vagas?area=BACKEND')
    await wrapper.get('input[name="busca"]').setValue('java')
    await wrapper.get('form[aria-label="Buscar vagas"]').trigger('submit')
    await settle()
    expect(router.currentRoute.value.query).toEqual({ busca: 'java', area: 'BACKEND' })
    expect(publicJobApi.search).toHaveBeenLastCalledWith(expect.objectContaining({ search: 'java', area: 'BACKEND' }), 0)
  })

  it('applies shift and minimum stipend from the panel, keeps them in the URL and warns about jobs without the data', async () => {
    const { wrapper, router } = await mountVisitor('/vagas?busca=java')
    expect(wrapper.get('form[aria-label="Filtros de vagas"]').text()).toContain('Vagas sem esse dado não aparecem quando o filtro está ativo.')
    await wrapper.get('select[name="turno"]').setValue('MORNING')
    await wrapper.get('input[name="bolsaMin"]').setValue('1200')
    await wrapper.get('form[aria-label="Filtros de vagas"]').trigger('submit')
    await settle()
    expect(router.currentRoute.value.query).toEqual({ busca: 'java', turno: 'MORNING', bolsaMin: '1200' })
    expect(publicJobApi.search).toHaveBeenLastCalledWith(expect.objectContaining({ shift: 'MORNING', minSalary: '1200' }), 0)
  })

  it('refuses an invalid minimum stipend in the public panel', async () => {
    const { wrapper, router } = await mountVisitor('/vagas')
    await wrapper.get('input[name="bolsaMin"]').setValue('x1')
    await wrapper.get('form[aria-label="Filtros de vagas"]').trigger('submit')
    await settle()
    expect(wrapper.text()).toContain('Informe um valor válido, como 1500 ou 1500,50.')
    expect(router.currentRoute.value.query).toEqual({})
  })

  it('shows shift and stipend on the public cards, with "Não informado" and "A combinar" when absent', async () => {
    vi.mocked(publicJobApi.search).mockResolvedValue(page([job('j1', 'Com dados', { shift: 'EVENING', salaryMin: 1000, salaryMax: 2000 }), job('j2', 'Sem dados')]) as never)
    const { wrapper } = await mountVisitor('/vagas')
    const cards = wrapper.findAll('article')
    expect(cards[0]!.text()).toContain('Turno: Noite')
    expect(cards[0]!.text()).toContain('R$ 1.000,00 a R$ 2.000,00')
    expect(cards[1]!.text()).toContain('Turno: Não informado')
    expect(cards[1]!.text()).toContain('Bolsa: A combinar')
  })

  it('applies the maximum duration from the panel and refuses an invalid value', async () => {
    const { wrapper, router } = await mountVisitor('/vagas')
    await wrapper.get('input[name="duracaoMax"]').setValue('abc')
    await wrapper.get('form[aria-label="Filtros de vagas"]').trigger('submit')
    await settle()
    expect(wrapper.text()).toContain('Informe a duração em meses, de 1 a 60.')
    expect(router.currentRoute.value.query).toEqual({})
    await wrapper.get('input[name="duracaoMax"]').setValue('6')
    await wrapper.get('form[aria-label="Filtros de vagas"]').trigger('submit')
    await settle()
    expect(router.currentRoute.value.query).toEqual({ duracaoMax: '6' })
    expect(publicJobApi.search).toHaveBeenLastCalledWith(expect.objectContaining({ maxDuration: '6' }), 0)
  })

  it('shows the duration on the public cards, or "Não informada"', async () => {
    vi.mocked(publicJobApi.search).mockResolvedValue(page([job('j1', 'Com duração', { durationMonths: 3 }), job('j2', 'Sem duração')]) as never)
    const { wrapper } = await mountVisitor('/vagas')
    const cards = wrapper.findAll('article')
    expect(cards[0]!.text()).toContain('Duração: 3 meses')
    expect(cards[1]!.text()).toContain('Duração: Não informada')
  })

  it('applies the panel filters and keeps the search term', async () => {
    const { wrapper, router } = await mountVisitor('/vagas?busca=java')
    await wrapper.get('select[name="area"]').setValue('BACKEND')
    await wrapper.get('select[name="modelo"]').setValue('REMOTE')
    await wrapper.get('select[name="nivel"]').setValue('INTERNSHIP')
    await wrapper.get('input[name="local"]').setValue('Recife')
    await wrapper.get('form[aria-label="Filtros de vagas"]').trigger('submit')
    await settle()
    expect(router.currentRoute.value.query).toEqual({ busca: 'java', area: 'BACKEND', modelo: 'REMOTE', nivel: 'INTERNSHIP', local: 'Recife' })
    expect(publicJobApi.search).toHaveBeenLastCalledWith({ search: 'java', area: 'BACKEND', workModel: 'REMOTE', level: 'INTERNSHIP', location: 'Recife', shift: '', minSalary: '', maxDuration: '' }, 0)
  })

  it('clears search and filters', async () => {
    const { wrapper, router } = await mountVisitor('/vagas?busca=java&area=BACKEND')
    const clear = wrapper.findAll('button').find((b) => b.text() === 'Limpar filtros')!
    await clear.trigger('click')
    await settle()
    expect(router.currentRoute.value.query).toEqual({})
  })

  it('shows an empty state with a way out when nothing matches', async () => {
    vi.mocked(publicJobApi.search).mockResolvedValue(page([], { totalElements: 0, totalPages: 0 }) as never)
    const { wrapper } = await mountVisitor('/vagas?busca=zzz')
    expect(wrapper.text()).toContain('Nenhuma vaga encontrada')
    expect(wrapper.text()).toContain('Limpar busca e filtros')
  })

  it('shows the API error message and retries on demand', async () => {
    vi.mocked(publicJobApi.search).mockRejectedValueOnce(new ApiError(0, 'NETWORK_ERROR', 'Não foi possível falar com o servidor.'))
    const { wrapper } = await mountVisitor('/vagas')
    expect(wrapper.text()).toContain('Não foi possível falar com o servidor.')
    await wrapper.findAll('button').find((b) => b.text() === 'Tentar novamente')!.trigger('click')
    await settle()
    expect(wrapper.findAll('article')).toHaveLength(2)
  })

  it('paginates through the URL', async () => {
    vi.mocked(publicJobApi.search).mockResolvedValue(page([job('j1', 'Vaga 1')], { totalElements: 12, totalPages: 2 }) as never)
    const { wrapper, router } = await mountVisitor('/vagas')
    await wrapper.findAll('button').find((b) => b.text() === 'Próxima')!.trigger('click')
    await settle()
    expect(router.currentRoute.value.query.pagina).toBe('1')
    expect(publicJobApi.search).toHaveBeenLastCalledWith(expect.anything(), 1)
  })

  it('toggles the filter panel with the correct aria state (mobile)', async () => {
    const { wrapper } = await mountVisitor('/vagas')
    const toggle = wrapper.get('button[aria-controls="filtros-vagas"]')
    expect(toggle.attributes('aria-expanded')).toBe('false')
    await toggle.trigger('click')
    expect(toggle.attributes('aria-expanded')).toBe('true')
    expect(wrapper.get('#filtros-vagas').classes()).not.toContain('hidden')
  })

  it('works for an authenticated student without turning the page into the private catalog', async () => {
    const { wrapper } = await mountAt('/vagas', 'STUDENT')
    expect(wrapper.findAll('article')).toHaveLength(2)
    expect(wrapper.text()).toContain('Meu painel')
  })
})

describe('public job detail (/vagas/:id)', () => {
  beforeEach(() => vi.mocked(publicJobApi.get).mockResolvedValue(detail() as never))

  it('shows description, split requirements and the company', async () => {
    const { wrapper } = await mountVisitor(`/vagas/${ID}`)
    expect(wrapper.get('h1').text()).toBe('Desenvolvedor front-end júnior')
    expect(wrapper.text()).toContain('Evolução de painéis web.')
    expect(wrapper.text()).toContain('Vue 3')
    expect(wrapper.text()).toContain('Tailwind CSS')
    expect(wrapper.text()).toContain('Tecnologia para o agronegócio')
    expect(wrapper.text()).toContain('esta vaga é demonstrativa')
    expect(publicJobApi.get).toHaveBeenCalledTimes(1)
    expect(publicJobApi.get).toHaveBeenCalledWith(ID)
    expect(document.title).toContain('Desenvolvedor front-end júnior')
  })

  it('shows the shift and the stipend of the job, or says they are not informed', async () => {
    vi.mocked(publicJobApi.get).mockResolvedValue(detail({ shift: 'FULL_TIME', salaryMin: 1500, salaryMax: null, durationMonths: 12 }) as never)
    const { wrapper } = await mountVisitor(`/vagas/${ID}`)
    expect(wrapper.text()).toContain('Duração: 12 meses')
    expect(wrapper.text()).toContain('Turno: Integral')
    expect(wrapper.text()).toContain('a partir de R$ 1.500,00')
    vi.mocked(publicJobApi.get).mockResolvedValue(detail() as never)
    const other = await mountVisitor(`/vagas/${ID}`)
    expect(other.wrapper.text()).toContain('Turno: Não informado')
    expect(other.wrapper.text()).toContain('Bolsa: A combinar')
    expect(other.wrapper.text()).toContain('Duração: Não informada')
  })

  it('sends a visitor who wants to apply to login, keeping the job', async () => {
    const { wrapper } = await mountVisitor(`/vagas/${ID}`)
    const links = wrapper.findAll('a').filter((a) => a.text() === 'Entrar para se candidatar')
    expect(links.length).toBeGreaterThan(0)
    for (const link of links) expect(link.attributes('href')).toBe(`/login?redirect=/vagas/${ID}`)
    expect(wrapper.findAll('a').some((a) => a.attributes('href') === `/cadastro?redirect=/vagas/${ID}`)).toBe(true)
  })

  it('sends a student to the existing job page in the student area (no duplicated apply flow)', async () => {
    const { wrapper } = await mountAt(`/vagas/${ID}`, 'STUDENT')
    const link = wrapper.findAll('a').find((a) => a.text() === 'Abrir no painel para se candidatar')!
    expect(link.attributes('href')).toBe(`/estudante/vagas/${ID}`)
    expect(wrapper.text()).not.toContain('Entrar para se candidatar')
  })

  it.each(['COMPANY', 'UNIVERSITY', 'ADMIN'] as const)('offers %s no application action', async (role) => {
    const { wrapper } = await mountAt(`/vagas/${ID}`, role)
    expect(wrapper.text()).not.toContain('para se candidatar')
    expect(wrapper.text()).toContain('Candidaturas são feitas por contas de estudante')
  })

  it('explains when the job is no longer available', async () => {
    vi.mocked(publicJobApi.get).mockRejectedValueOnce(new ApiError(404, 'JOB_NOT_FOUND', 'x'))
    const { wrapper } = await mountVisitor(`/vagas/${ID}`)
    expect(wrapper.text()).toContain('Esta vaga não está mais disponível')
    expect(wrapper.findAll('a').some((a) => a.attributes('href') === '/vagas')).toBe(true)
  })

  it('reloads when navigating to another job with the same component', async () => {
    const { router } = await mountVisitor(`/vagas/${ID}`)
    await router.push('/vagas/aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa')
    await settle()
    expect(publicJobApi.get).toHaveBeenLastCalledWith('aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa')
  })
})

describe('landing page (/)', () => {
  it('presents the platform, the academic notice, recent jobs and the role links', async () => {
    const { wrapper } = await mountVisitor('/')
    expect(wrapper.get('h1').text()).toContain('Vagas de tecnologia em Garanhuns e região')
    expect(wrapper.text()).toContain('projeto acadêmico (TCC)')
    expect(publicJobApi.search).toHaveBeenCalledWith({}, 0, 4)
    expect(wrapper.findAll('article').some((a) => a.text().includes('Desenvolvedor front-end júnior'))).toBe(true)
    expect(wrapper.find('[role="progressbar"]').attributes('aria-valuenow')).toBe('72')
    expect(wrapper.findAll('a').some((a) => a.attributes('href') === '/cadastro?perfil=COMPANY')).toBe(true)
  })

  it('searches from the hero into the catalog with the typed term and location', async () => {
    const { wrapper, router } = await mountVisitor('/')
    await wrapper.get('input[name="busca"]').setValue('java')
    await wrapper.get('input[name="local"]').setValue('Garanhuns')
    await wrapper.get('form[role="search"]').trigger('submit')
    await settle()
    expect(router.currentRoute.value.name).toBe('public-jobs')
    expect(router.currentRoute.value.query).toEqual({ busca: 'java', local: 'Garanhuns' })
  })

  it('shows an empty state when there are no open jobs', async () => {
    vi.mocked(publicJobApi.search).mockResolvedValue(page([], { totalElements: 0, totalPages: 0 }) as never)
    const { wrapper } = await mountVisitor('/')
    expect(wrapper.text()).toContain('Ainda não há vagas abertas')
  })

  it('never calls the authenticated job endpoints and never sends the token', async () => {
    tokenStorage.clear()
    await mountVisitor('/')
    expect(vi.mocked(authApi.me)).not.toHaveBeenCalled()
  })

  it.each([['STUDENT', '/estudante'], ['COMPANY', '/empresa'], ['UNIVERSITY', '/universidade'], ['ADMIN', '/admin']] as const)(
    'sends an authenticated %s straight to the own dashboard', async (role, path) => {
      const { router } = await mountAt('/', role)
      await flushPromises()
      expect(router.currentRoute.value.path).toBe(path)
    })
})
