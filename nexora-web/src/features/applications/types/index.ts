import type { Resume } from '@/features/students/types'

export type ResumeType = 'PLATFORM' | 'PDF'
export type ApplicationStatus = 'SUBMITTED' | 'IN_REVIEW' | 'APPROVED' | 'REJECTED' | 'SUSPENDED'

/** POST /jobs/{id}/applications */
export interface ApplicationCreated {
  id: string
  jobId: string
  jobTitle: string
  companyName: string
  resumeType: ResumeType
  resumeFileName: string | null
  resumeFileSize: number | null
  status: ApplicationStatus
  createdAt: string
}

/** GET /applications/me */
export type SuspensionReason = 'ACADEMIC_AFFILIATION_REVOKED' | 'UNIVERSITY_SUSPENDED'

export interface ApplicationSummary {
  id: string
  jobId: string
  jobTitle: string
  companyName: string
  status: ApplicationStatus
  resumeType: ResumeType
  appliedAt: string
  updatedAt: string
  /** Só em candidatura suspensa; nulo nas demais. */
  suspensionReason: SuspensionReason | null
  suspendedAt: string | null
  /** Motivo da empresa; só vem preenchido em candidatura rejeitada com motivo. */
  statusReason: string | null
  /** Nota estruturada (0 a 100) no momento do envio; nula se não registrada. Não é a nota atual. */
  matchScoreAtApplication: number | null
}

/** GET /applications/{id}/resume quando PLATFORM. */
export interface ResumeSnapshot {
  profile: {
    fullName: string
    course: string | null
    institution: string | null
    location: string | null
    summary: string | null
  }
  resume: Resume
  skills: { id: string; name: string }[]
}

/** GET /students/me/summary */
export interface StudentApplicationsSummary {
  totalApplications: number
  inProgressCount: number
  applicationsByStatus: Record<ApplicationStatus, number>
}
