import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { createAppRouter } from '@/app/router'
import App from '@/app/App.vue'
import { authApi } from '../api/authApi'

vi.mock('../api/authApi', () => ({ authApi: { login: vi.fn(), register: vi.fn(), me: vi.fn() } }))
vi.mock('@/features/public/api/publicJobApi', () => ({ publicJobApi: { search: vi.fn().mockResolvedValue({ content: [], page: 0, size: 10, totalElements: 0, totalPages: 0 }), get: vi.fn(), listAreas: vi.fn().mockResolvedValue([]) } }))
vi.mock('@/features/jobs/api/jobApi', () => ({ jobApi: { get: vi.fn().mockReturnValue(new Promise(() => {})), match: vi.fn().mockReturnValue(new Promise(() => {})), search: vi.fn(), recommended: vi.fn() } }))
vi.mock('@/features/students/api/studentApi', () => ({ studentApi: { listAreas: vi.fn().mockResolvedValue([]), getSkills: vi.fn().mockResolvedValue([]), getResume: vi.fn().mockResolvedValue({}), getProfile: vi.fn().mockReturnValue(new Promise(() => {})) } }))

const ID = '3f2b8c1e-9a4d-4e6f-8b1a-2c3d4e5f6a7b'
const account = (role: string) => ({ id: '1', email: 'a@b.com', role, status: 'ACTIVE', createdAt: '2026-11-17T10:00:00Z' })

async function loginAs(role: string, redirect?: string) {
  vi.mocked(authApi.login).mockResolvedValue({ accessToken: 'tok', role } as never)
  vi.mocked(authApi.me).mockResolvedValue(account(role) as never)
  const pinia = createPinia()
  setActivePinia(pinia)
  const router = createAppRouter()
  await router.push(redirect === undefined ? '/login' : { path: '/login', query: { redirect } })
  await router.isReady()
  const wrapper = mount(App, { global: { plugins: [pinia, router] }, attachTo: document.body })
  await flushPromises()
  await wrapper.get('input[type="email"]').setValue('a@b.com')
  await wrapper.get('input[autocomplete="current-password"]').setValue('senha-valida-1')
  await wrapper.get('form').trigger('submit')
  await flushPromises()
  // A navegação para o painel termina de forma assíncrona (rotas carregadas sob demanda).
  await vi.waitFor(() => expect(router.currentRoute.value.name).not.toBe('login'))
  return { wrapper, router }
}

describe('post-login redirect', () => {
  beforeEach(() => {
    sessionStorage.clear()
    document.body.innerHTML = ''
  })

  it('returns a student that came from a job to that job in the student area', async () => {
    const { router } = await loginAs('STUDENT', `/vagas/${ID}`)
    expect(router.currentRoute.value.path).toBe(`/estudante/vagas/${ID}`)
    expect(router.currentRoute.value.name).toBe('student-job')
  })

  it('keeps the student dashboard when there is no job context', async () => {
    const { router } = await loginAs('STUDENT')
    expect(router.currentRoute.value.path).toBe('/estudante')
  })

  it.each([['COMPANY', '/empresa'], ['UNIVERSITY', '/universidade'], ['ADMIN', '/admin']])('sends %s to its own dashboard even with a job redirect', async (role, path) => {
    const { router } = await loginAs(role, `/vagas/${ID}`)
    expect(router.currentRoute.value.path).toBe(path)
  })

  it.each(['https://evil.example/', '//evil.example', '/admin', '/estudante/candidaturas', 'javascript:alert(1)', '/vagas/nao-e-uuid'])(
    'discards the unsafe redirect %s and uses the dashboard', async (redirect) => {
      const { router } = await loginAs('STUDENT', redirect)
      expect(router.currentRoute.value.path).toBe('/estudante')
    })

  it('carries a valid job redirect to the register page and drops an invalid one', async () => {
    const pinia = createPinia()
    setActivePinia(pinia)
    const router = createAppRouter()
    await router.push({ path: '/login', query: { redirect: `/vagas/${ID}` } })
    const wrapper = mount(App, { global: { plugins: [pinia, router] }, attachTo: document.body })
    await flushPromises()
    expect(wrapper.findAll('a').some((a) => a.attributes('href') === `/cadastro?redirect=/vagas/${ID}`)).toBe(true)
    await router.push({ path: '/login', query: { redirect: 'https://evil.example' } })
    await flushPromises()
    expect(wrapper.findAll('a').some((a) => (a.attributes('href') ?? '').includes('evil'))).toBe(false)
  })

  it('preselects the account type from ?perfil on the register page', async () => {
    const pinia = createPinia()
    setActivePinia(pinia)
    const router = createAppRouter()
    await router.push({ path: '/cadastro', query: { perfil: 'COMPANY' } })
    const wrapper = mount(App, { global: { plugins: [pinia, router] }, attachTo: document.body })
    await flushPromises()
    expect((wrapper.get('input[type="radio"][value="COMPANY"]').element as HTMLInputElement).checked).toBe(true)
  })
})
