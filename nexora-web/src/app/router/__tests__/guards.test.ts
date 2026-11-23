import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { tokenStorage } from '@/shared/api/tokenStorage'
import { authApi } from '@/features/authentication/api/authApi'
import { createAppRouter } from '..'

vi.mock('@/features/authentication/api/authApi', () => ({ authApi: { login: vi.fn(), register: vi.fn(), me: vi.fn() } }))

const me = (role: string) => ({ id: '1', email: 'a@b.com', role, status: 'ACTIVE', createdAt: '2026-11-17T10:00:00Z' })

async function navigate(path: string) {
  const router = createAppRouter()
  await router.push(path)
  await router.isReady()
  return router.currentRoute.value
}

describe('route guards', () => {
  beforeEach(() => {
    sessionStorage.clear()
    setActivePinia(createPinia())
  })

  it('sends visitors on protected routes to login', async () => {
    expect((await navigate('/estudante')).name).toBe('login')
  })

  it('shows the public landing page at the root to visitors', async () => {
    expect((await navigate('/')).name).toBe('landing')
  })

  it.each([['/vagas', 'public-jobs'], ['/vagas/3f2b8c1e-9a4d-4e6f-8b1a-2c3d4e5f6a7b', 'public-job']])(
    'lets visitors open the public route %s', async (path, name) => {
      expect((await navigate(path)).name).toBe(name)
    })

  it.each(['STUDENT', 'COMPANY', 'UNIVERSITY', 'ADMIN'])('lets %s keep browsing the public catalog', async (role) => {
    tokenStorage.set('tok')
    vi.mocked(authApi.me).mockResolvedValue(me(role) as never)
    expect((await navigate('/vagas')).name).toBe('public-jobs')
  })

  it.each([
    ['STUDENT', '/estudante'],
    ['COMPANY', '/empresa'],
    ['UNIVERSITY', '/universidade'],
    ['ADMIN', '/admin'],
  ])('redirects %s from the root to its own area', async (role, path) => {
    tokenStorage.set('tok')
    vi.mocked(authApi.me).mockResolvedValue(me(role) as never)
    expect((await navigate('/')).path).toBe(path)
  })

  it('keeps a student out of the company area (forbidden page)', async () => {
    tokenStorage.set('tok')
    vi.mocked(authApi.me).mockResolvedValue(me('STUDENT') as never)
    expect((await navigate('/empresa')).name).toBe('forbidden')
  })

  it('bounces authenticated users away from login and register', async () => {
    tokenStorage.set('tok')
    vi.mocked(authApi.me).mockResolvedValue(me('ADMIN') as never)
    expect((await navigate('/login')).path).toBe('/admin')
    expect((await navigate('/cadastro')).path).toBe('/admin')
  })

  it.each(['/estudante', '/estudante/perfil', '/estudante/curriculo', '/estudante/vinculo', '/estudante/vagas', '/estudante/vagas/abc', '/estudante/candidaturas'])(
    'isolates %s: only students get in', async (path) => {
      tokenStorage.set('tok')
      vi.mocked(authApi.me).mockResolvedValue(me('COMPANY') as never)
      expect((await navigate(path)).name).toBe('forbidden')
    })

  it.each(['/estudante/perfil', '/estudante/vagas/abc', '/estudante/candidaturas'])('sends a visitor from %s to login', async (path) => {
    expect((await navigate(path)).name).toBe('login')
  })

  it.each(['/empresa', '/empresa/perfil', '/empresa/vagas', '/empresa/vagas/nova', '/empresa/vagas/abc/editar', '/empresa/vagas/abc/candidaturas', '/empresa/vagas/abc/recomendados'])(
    'isolates %s: students are kept out', async (path) => {
      tokenStorage.set('tok')
      vi.mocked(authApi.me).mockResolvedValue(me('STUDENT') as never)
      expect((await navigate(path)).name).toBe('forbidden')
    })

  it.each(['/empresa/vagas', '/empresa/vagas/abc/candidaturas', '/empresa/vagas/abc/recomendados'])('sends a visitor from %s to login', async (path) => {
    expect((await navigate(path)).name).toBe('login')
  })

  it('keeps a company out of the student area and lets it open its own', async () => {
    tokenStorage.set('tok')
    vi.mocked(authApi.me).mockResolvedValue(me('COMPANY') as never)
    expect((await navigate('/empresa/vagas/abc/candidaturas')).name).toBe('company-job-applications')
    expect((await navigate('/empresa/vagas/nova')).name).toBe('company-job-new')
    expect((await navigate('/estudante/vagas')).name).toBe('forbidden')
  })

  it.each(['/universidade', '/universidade/vinculos', '/universidade/perfil'])('isolates %s: students and companies are kept out', async (path) => {
    for (const role of ['STUDENT', 'COMPANY']) {
      tokenStorage.set('tok')
      vi.mocked(authApi.me).mockResolvedValue(me(role) as never)
      expect((await navigate(path)).name).toBe('forbidden')
    }
  })

  it.each(['/universidade', '/universidade/vinculos', '/universidade/perfil'])('sends a visitor from %s to login', async (path) => {
    expect((await navigate(path)).name).toBe('login')
  })

  it('lets a university open its own area but not the student or company ones', async () => {
    tokenStorage.set('tok')
    vi.mocked(authApi.me).mockResolvedValue(me('UNIVERSITY') as never)
    expect((await navigate('/universidade/vinculos')).name).toBe('university-affiliations')
    expect((await navigate('/universidade/perfil')).name).toBe('university-profile')
    expect((await navigate('/estudante/vagas')).name).toBe('forbidden')
    expect((await navigate('/empresa/vagas')).name).toBe('forbidden')
  })

  const ADMIN_PATHS = ['/admin', '/admin/universidades', '/admin/usuarios', '/admin/usuarios/abc', '/admin/vinculos', '/admin/vagas', '/admin/vagas/abc', '/admin/vagas/abc/candidaturas', '/admin/empresas/abc', '/admin/auditoria']
  it.each(ADMIN_PATHS)('isolates %s: students, companies and universities are kept out', async (path) => {
    for (const role of ['STUDENT', 'COMPANY', 'UNIVERSITY']) {
      tokenStorage.set('tok')
      vi.mocked(authApi.me).mockResolvedValue(me(role) as never)
      expect((await navigate(path)).name).toBe('forbidden')
    }
  })

  it.each(ADMIN_PATHS)('sends a visitor from %s to login', async (path) => {
    expect((await navigate(path)).name).toBe('login')
  })

  it('lets an admin open the admin area but not the other roles\' areas', async () => {
    tokenStorage.set('tok')
    vi.mocked(authApi.me).mockResolvedValue(me('ADMIN') as never)
    expect((await navigate('/admin/auditoria')).name).toBe('admin-audit')
    expect((await navigate('/admin/vagas/abc/candidaturas')).name).toBe('admin-job-applications')
    for (const path of ['/estudante', '/empresa', '/universidade']) expect((await navigate(path)).name).toBe('forbidden')
  })

  it('lets a student open the whole student area', async () => {
    tokenStorage.set('tok')
    vi.mocked(authApi.me).mockResolvedValue(me('STUDENT') as never)
    expect((await navigate('/estudante/vagas/abc')).name).toBe('student-job')
    expect((await navigate('/estudante/candidaturas')).name).toBe('student-applications')
  })

  it('shows a not-found page for unknown routes', async () => {
    expect((await navigate('/nao-existe')).name).toBe('not-found')
  })
})
