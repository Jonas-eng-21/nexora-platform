import type { JobLevel, JobShift } from '@/features/jobs/types'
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
  shift: JobShift | null
  salaryMin: number | null
  salaryMax: number | null
  durationMonths: number | null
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
  shift: JobShift | null
  salaryMin: number | null
  salaryMax: number | null
  durationMonths: number | null
}

export interface PublicJobFilters {
  search: string
  area: string
  workModel: string
  level: string
  location: string
  shift: string
  /** Bolsa mínima em reais, como texto normalizado; vazio = sem filtro. */
  minSalary: string
  /** Duração máxima em meses, texto normalizado; vazio = sem filtro. */
  maxDuration: string
}

export type PublicAreaOption = AreaOption
