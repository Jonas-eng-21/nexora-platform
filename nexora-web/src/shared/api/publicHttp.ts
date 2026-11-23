import axios from 'axios'
import { toApiError } from './apiError'
import { apiClientConfig } from './http'

/**
 * Cliente das rotas públicas (/public/**): isolado do autenticado. Não anexa o JWT, não aciona o logout em 401 e
 * entrega os mesmos ApiError, então uma falha pública nunca mexe na sessão.
 */
export const publicHttp = axios.create(apiClientConfig)

publicHttp.interceptors.response.use(
  (response) => response,
  (error: unknown) => Promise.reject(toApiError(error)),
)
