import { publicHttp } from '@/shared/api/publicHttp'
import type { AreaOption, Page } from '@/features/students/types'
import { parseMoney, parseMonths } from '@/features/jobs/shiftStipend'
import type { PublicJobDetail, PublicJobFilters, PublicJobSummary } from '../types'

/** Texto da URL → número para a API; vazio ou inválido não filtra. */
const moneyParam = (text: string | undefined) => {
  const value = parseMoney(text ?? '')
  return value == null || Number.isNaN(value) ? undefined : value
}

const monthsParam = (text: string | undefined) => {
  const value = parseMonths(text ?? '')
  return value == null || Number.isNaN(value) ? undefined : value
}

export const publicJobApi = {
  search: (filters: Partial<PublicJobFilters>, page: number, size = 10) =>
    publicHttp
      .get<Page<PublicJobSummary>>('/public/jobs', {
        params: {
          search: filters.search || undefined,
          area: filters.area || undefined,
          workModel: filters.workModel || undefined,
          level: filters.level || undefined,
          location: filters.location || undefined,
          shift: filters.shift || undefined,
          minSalary: moneyParam(filters.minSalary),
          maxDurationMonths: monthsParam(filters.maxDuration),
          page,
          size,
        },
      })
      .then((r) => r.data),
  get: (jobId: string) => publicHttp.get<PublicJobDetail>(`/public/jobs/${encodeURIComponent(jobId)}`).then((r) => r.data),
  listAreas: () => publicHttp.get<AreaOption[]>('/public/areas').then((r) => r.data),
}
