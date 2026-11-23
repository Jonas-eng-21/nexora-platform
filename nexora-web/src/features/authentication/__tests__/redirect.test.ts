import { describe, expect, it } from 'vitest'
import { jobRedirectQuery, resolvePostLogin } from '../redirect'

const ID = '3f2b8c1e-9a4d-4e6f-8b1a-2c3d4e5f6a7b'
const HOME = '/estudante'

describe('resolvePostLogin', () => {
  it('sends a student that came from a public job to that job inside the student area', () => {
    expect(resolvePostLogin(`/vagas/${ID}`, 'STUDENT', HOME)).toBe(`/estudante/vagas/${ID}`)
  })

  it('keeps the normal dashboard when there is no redirect', () => {
    expect(resolvePostLogin(undefined, 'STUDENT', HOME)).toBe(HOME)
    expect(resolvePostLogin('', 'STUDENT', HOME)).toBe(HOME)
  })

  it.each([
    ['COMPANY', '/empresa'],
    ['UNIVERSITY', '/universidade'],
    ['ADMIN', '/admin'],
  ] as const)('never sends %s to a student application context', (role, home) => {
    expect(resolvePostLogin(`/vagas/${ID}`, role, home)).toBe(home)
  })

  it.each([
    'https://evil.example/vagas/' + ID,
    '//evil.example/vagas/' + ID,
    '/\\evil.example',
    'javascript:alert(1)',
    `/vagas/${ID}/../../admin`,
    `/vagas/${ID}?x=1`,
    `/vagas/${ID}#h`,
    '/vagas/not-a-uuid',
    '/estudante/candidaturas',
    '/admin',
    '/vagas/' + ID + '%0d%0a',
    ' /vagas/' + ID,
    'x'.repeat(500),
  ])('discards the unsafe or unsupported destination %j', (raw) => {
    expect(resolvePostLogin(raw, 'STUDENT', HOME)).toBe(HOME)
  })

  it('ignores non-string values such as repeated query parameters', () => {
    expect(resolvePostLogin([`/vagas/${ID}`, '/x'], 'STUDENT', HOME)).toBe(HOME)
    expect(resolvePostLogin(null, 'STUDENT', HOME)).toBe(HOME)
  })
})

describe('jobRedirectQuery', () => {
  it('re-emits only a valid job redirect, for the login and register links', () => {
    expect(jobRedirectQuery(`/vagas/${ID}`)).toEqual({ redirect: `/vagas/${ID}` })
    expect(jobRedirectQuery('https://evil.example')).toBeUndefined()
    expect(jobRedirectQuery(undefined)).toBeUndefined()
  })
})
