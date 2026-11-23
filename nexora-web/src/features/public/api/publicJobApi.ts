import { publicHttp } from '@/shared/api/publicHttp'
import type { AreaOption, Page } from '@/features/students/types'
import type { PublicJobDetail, PublicJobFilters, PublicJobSummary } from '../types'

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
          page,
          size,
        },
      })
      .then((r) => r.data),
  get: (jobId: string) => publicHttp.get<PublicJobDetail>(`/public/jobs/${encodeURIComponent(jobId)}`).then((r) => r.data),
  listAreas: () => publicHttp.get<AreaOption[]>('/public/areas').then((r) => r.data),
}
