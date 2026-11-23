import type { JobLevel } from '@/features/jobs/types'
import type { AreaOption, ProfessionalArea, WorkModel } from '@/features/students/types'

/** GET /public/jobs: item da listagem pública. */
export interface PublicJobSummary {
  id: string
  title: string
  companyName: string
  excerpt: string
  area: ProfessionalArea
  location: string | null
  workModel: WorkModel
  level: JobLevel
  requiredSkills: string[]
  createdAt: string
}

export interface PublicCompany {
  name: string
  sector: string | null
  description: string | null
  location: string | null
}

/** GET /public/jobs/{id} */
export interface PublicJobDetail {
  id: string
  title: string
  description: string
  area: ProfessionalArea
  location: string | null
  workModel: WorkModel
  level: JobLevel
  requiredSkills: string[]
  desiredSkills: string[]
  createdAt: string
  company: PublicCompany
}

export interface PublicJobFilters {
  search: string
  area: string
  workModel: string
  level: string
  location: string
}

export type PublicAreaOption = AreaOption
