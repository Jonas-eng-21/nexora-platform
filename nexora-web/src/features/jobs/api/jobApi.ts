import { http } from '@/shared/api/http'
import type { Page } from '@/features/students/types'
import { parseMoney, parseMonths } from '../shiftStipend'
import type { JobMatch, Job, JobFilters, RecommendedJob } from '../types'

/** Texto da URL → número para a API; vazio ou inválido não filtra. */
const moneyParam = (text: string) => {
  const value = parseMoney(text)
  return value == null || Number.isNaN(value) ? undefined : value
}

const monthsParam = (text: string) => {
  const value = parseMonths(text)
  return value == null || Number.isNaN(value) ? undefined : value
}

export const jobApi = {
  search: (filters: JobFilters, page: number, size = 10) =>
    http
      .get<Page<Job>>('/jobs', {
        params: {
          search: filters.search || undefined,
          area: filters.area || undefined,
          workModel: filters.workModel || undefined,
          level: filters.level || undefined,
          location: filters.location || undefined,
          skillId: filters.skillId || undefined,
          shift: filters.shift || undefined,
          minSalary: moneyParam(filters.minSalary),
          maxDurationMonths: monthsParam(filters.maxDuration),
          page,
          size,
        },
      })
      .then((r) => r.data),
  get: (jobId: string) => http.get<Job>(`/jobs/${jobId}`).then((r) => r.data),
  recommended: (page: number, size = 10) =>
    http.get<Page<RecommendedJob>>('/matching/jobs', { params: { page, size } }).then((r) => r.data),
  match: (jobId: string) => http.get<JobMatch>(`/matching/jobs/${jobId}`).then((r) => r.data),
}
