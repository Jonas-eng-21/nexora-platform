import type { UserRole } from './types'

// O único contexto aceito é a vaga pública (/vagas/:id). Qualquer outra coisa, inclusive URL externa, é descartada.
const PUBLIC_JOB_PATH = /^\/vagas\/([0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})$/i

function jobIdFrom(raw: unknown): string | null {
  if (typeof raw !== 'string') return null
  return PUBLIC_JOB_PATH.exec(raw)?.[1] ?? null
}

/** Query `redirect` para os links de login e cadastro, só se o valor for uma vaga pública válida. */
export function jobRedirectQuery(raw: unknown): { redirect: string } | undefined {
  return jobIdFrom(raw) ? { redirect: raw as string } : undefined
}

/**
 * Destino após o login. Só o estudante é levado ao contexto da vaga (a rota existente do painel dele, onde a
 * candidatura e a elegibilidade continuam valendo); os demais perfis, e qualquer valor inválido, vão ao painel.
 */
export function resolvePostLogin(raw: unknown, role: UserRole | null, home: string): string {
  const jobId = jobIdFrom(raw)
  return jobId && role === 'STUDENT' ? `/estudante/vagas/${jobId}` : home
}
