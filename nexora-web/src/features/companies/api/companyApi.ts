import { http } from '@/shared/api/http'
import type { CompanyProfile, CompanyProfileRequest, CompanySummary } from '../types'

export const companyApi = {
  getProfile: () => http.get<CompanyProfile>('/companies/me').then((r) => r.data),
  getSummary: () => http.get<CompanySummary>('/companies/me/summary').then((r) => r.data),
  saveProfile: (payload: CompanyProfileRequest) => http.put<CompanyProfile>('/companies/me', payload).then((r) => r.data),
}
