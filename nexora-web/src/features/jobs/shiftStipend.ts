import type { JobShift } from './types'

export const JOB_SHIFT_LABEL: Record<JobShift, string> = {
  MORNING: 'Manhã', AFTERNOON: 'Tarde', EVENING: 'Noite', FULL_TIME: 'Integral', FLEXIBLE: 'Flexível',
}
export const JOB_SHIFT_OPTIONS = (Object.keys(JOB_SHIFT_LABEL) as JobShift[]).map((value) => ({ value, label: JOB_SHIFT_LABEL[value] }))

export const shiftLabel = (shift: JobShift | null | undefined) => (shift ? JOB_SHIFT_LABEL[shift] : 'Não informado')

const money = (value: number) => value.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' }).replace(/\s/g, ' ')

/** Bolsa/salário como texto: faixa, piso, teto ou "A combinar" quando a vaga não informa nada. */
export function formatStipend(min: number | null | undefined, max: number | null | undefined): string {
  if (min == null && max == null) return 'A combinar'
  if (min != null && max != null) return min === max ? money(min) : `${money(min)} a ${money(max)}`
  return min != null ? `a partir de ${money(min)}` : `até ${money(max as number)}`
}

/** Valor em reais digitado: vírgula ou ponto, até 2 casas e 8 dígitos inteiros (como o backend). Vazio → null; inválido → NaN. */
export function parseMoney(text: string): number | null {
  const value = text.trim()
  if (!value) return null
  if (!/^\d{1,8}([.,]\d{1,2})?$/.test(value)) return Number.NaN
  return Number(value.replace(',', '.'))
}

export const MAX_DURATION_MONTHS = 60
export const DURATION_ERROR = `Informe a duração em meses, de 1 a ${MAX_DURATION_MONTHS}.`

export const formatDuration = (months: number | null | undefined) =>
  months == null ? 'Não informada' : months === 1 ? '1 mês' : `${months} meses`

/** Meses inteiros digitados, de 1 a 60 (como o backend). Vazio → null; inválido → NaN. */
export function parseMonths(text: string): number | null {
  const value = text.trim()
  if (!value) return null
  if (!/^\d{1,2}$/.test(value)) return Number.NaN
  const months = Number(value)
  return months >= 1 && months <= MAX_DURATION_MONTHS ? months : Number.NaN
}
