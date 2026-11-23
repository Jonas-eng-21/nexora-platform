import { afterEach, describe, expect, it, vi } from 'vitest'
import type { InternalAxiosRequestConfig } from 'axios'
import { tokenStorage } from '../api/tokenStorage'
import { http, setUnauthorizedHandler } from '../api/http'
import { publicHttp } from '../api/publicHttp'

const failWith = (status: number, data: unknown) => (config: InternalAxiosRequestConfig) =>
  Promise.reject(Object.assign(new Error('x'), { isAxiosError: true, response: { status, data, headers: {}, statusText: '', config }, config }))

describe('public http client', () => {
  afterEach(() => {
    sessionStorage.clear()
    setUnauthorizedHandler(null)
    vi.restoreAllMocks()
  })

  it('shares the API base URL with the authenticated client', () => {
    expect(publicHttp.defaults.baseURL).toBe(http.defaults.baseURL)
  })

  it('never sends the JWT, even when a session token exists', async () => {
    tokenStorage.set('segredo-da-sessao')
    let sent: InternalAxiosRequestConfig | undefined
    publicHttp.defaults.adapter = (config) => {
      sent = config
      return Promise.resolve({ data: {}, status: 200, statusText: 'OK', headers: {}, config })
    }
    await publicHttp.get('/public/jobs')
    expect(sent?.headers.get('Authorization')).toBeFalsy()
  })

  it('does not end the session on a 401 from a public request', async () => {
    const onUnauthorized = vi.fn()
    setUnauthorizedHandler(onUnauthorized)
    publicHttp.defaults.adapter = (config) => failWith(401, { code: 'UNAUTHENTICATED', detail: 'x' })(config)
    await expect(publicHttp.get('/public/jobs')).rejects.toMatchObject({ status: 401, code: 'UNAUTHENTICATED' })
    expect(onUnauthorized).not.toHaveBeenCalled()
  })

  it('converts failures into the same ApiError as the authenticated client', async () => {
    publicHttp.defaults.adapter = (config) => failWith(404, { code: 'JOB_NOT_FOUND', detail: 'x' })(config)
    await expect(publicHttp.get('/public/jobs/1')).rejects.toMatchObject({ status: 404, code: 'JOB_NOT_FOUND' })
  })
})
