export interface CompanyProfile {
  id: string
  name: string
  sector: string | null
  description: string | null
  location: string | null
}
export interface CompanyProfileRequest {
  name: string
  sector?: string
  description?: string
  location?: string
}

/** GET /companies/me/summary */
export interface CompanySummary {
  openJobsCount: number
  totalApplications: number
  applicationsByStatus: Record<'SUBMITTED' | 'IN_REVIEW' | 'APPROVED' | 'REJECTED' | 'SUSPENDED', number>
  approvedCount: number
  decidedCount: number
  /** Aprovadas / decididas, em %; nulo quando nenhuma candidatura foi decidida. */
  approvalRatePercent: number | null
}
