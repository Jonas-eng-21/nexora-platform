import axios from 'axios'
import { toApiError } from './apiError'
import { tokenStorage } from './tokenStorage'

type UnauthorizedHandler = () => void
let onUnauthorized: UnauthorizedHandler | null = null

/** Registrado no bootstrap para evitar dependência circular entre cliente HTTP e store. */
export function setUnauthorizedHandler(handler: UnauthorizedHandler | null): void {
  onUnauthorized = handler
}

/** Configuração comum aos clientes autenticado e público. */
export const apiClientConfig = {
  baseURL: '/api/v1',
  headers: { Accept: 'application/json' },
  timeout: 15_000,
} as const

export const http = axios.create(apiClientConfig)

http.interceptors.request.use((config) => {
  const token = tokenStorage.get()
  if (token) config.headers.set('Authorization', `Bearer ${token}`)
  return config
})

http.interceptors.response.use(
  (response) => response,
  async (error: unknown) => {
    // Downloads usam responseType "blob": o corpo do erro (problem+json) também chega como Blob.
    if (axios.isAxiosError(error) && error.response?.data instanceof Blob) {
      try {
        error.response.data = JSON.parse(await error.response.data.text())
      } catch {
        error.response.data = null
      }
    }
    const apiError = toApiError(error)
    // /auth/* devolve 401 para credencial inválida: isso é erro de formulário, não sessão expirada.
    const url = axios.isAxiosError(error) ? (error.config?.url ?? '') : ''
    if (apiError.status === 401 && !url.startsWith('/auth/')) onUnauthorized?.()
    return Promise.reject(apiError)
  },
)
