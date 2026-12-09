import type { ProfessionalArea, Skill, WorkModel } from '@/features/students/types'
import type { MatchResult } from '@/features/matching/types'

export type JobLevel = 'INTERNSHIP' | 'TRAINEE' | 'JUNIOR' | 'MID' | 'SENIOR'
export type JobShift = 'MORNING' | 'AFTERNOON' | 'EVENING' | 'FULL_TIME' | 'FLEXIBLE'

export interface Job {
  id: string
  companyId: string
  companyName: string
  title: string
  description: string
  area: ProfessionalArea
  location: string
  workModel: WorkModel
  level: JobLevel
  status: 'OPEN' | 'CLOSED'
  requiredSkills: Skill[]
  desiredSkills: Skill[]
  createdAt: string
  updatedAt: string
  /** Informativos (V22); nulos = não informado / a combinar. Não entram no matching. */
  shift: JobShift | null
  salaryMin: number | null
  salaryMax: number | null
  durationMonths: number | null
}

export interface RecommendedJob {
  job: Job
  match: MatchResult
}

export interface JobMatch {
  jobId: string
  jobTitle: string
  match: MatchResult
}

export interface JobFilters {
  search: string
  area: string
  workModel: string
  level: string
  location: string
  /** Id de uma competência do catálogo; vazio = sem filtro. */
  skillId: string
  shift: string
  /** Bolsa mínima em reais, como texto normalizado (ex.: "1500.5"); vazio = sem filtro. */
  minSalary: string
  /** Duração máxima em meses, texto normalizado (ex.: "6"); vazio = sem filtro. */
  maxDuration: string
}
