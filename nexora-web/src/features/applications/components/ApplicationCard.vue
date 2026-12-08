<script setup lang="ts">
import { ref } from 'vue'
import { RouterLink } from 'vue-router'
import { formatDate } from '@/shared/format'
import StatusBadge from '@/shared/ui/StatusBadge.vue'
import { jobApi } from '@/features/jobs/api/jobApi'
import { APPLICATION_STATUS_LABEL, APPLICATION_STATUS_TONE, RESUME_TYPE_LABEL } from '../labels'
import type { ApplicationSummary } from '../types'
import ResumeViewer from './ResumeViewer.vue'

const props = defineProps<{ application: ApplicationSummary }>()

// A nota atual só é calculada quando a pessoa pede: uma chamada por clique, nunca uma por cartão ao abrir a lista.
// Compara a nota estruturada com a estruturada do envio (o semântico, quando ligado, não entra na comparação).
const current = ref<number | null>(null)
const comparing = ref(false)
const compareError = ref(false)
async function compare() {
  comparing.value = true
  compareError.value = false
  try {
    current.value = (await jobApi.match(props.application.jobId)).match.structuredScore
  } catch {
    compareError.value = true
  } finally {
    comparing.value = false
  }
}
function change(now: number, then: number) {
  const diff = now - then
  return diff === 0 ? 'igual à do envio' : `${diff > 0 ? '+' : '−'}${Math.abs(diff)} desde o envio`
}

const CAUSE: Record<string, string> = {
  ACADEMIC_AFFILIATION_REVOKED: 'seu vínculo acadêmico foi revogado. Para voltar a se candidatar, solicite um novo vínculo.',
  UNIVERSITY_SUSPENDED: 'a conta da sua universidade foi suspensa. Seu vínculo só volta a valer quando a universidade for reativada.',
}
const NEXT_STEP: Record<string, string> = {
  ACADEMIC_AFFILIATION_REVOKED: 'O histórico e o documento foram mantidos. Depois de regularizar o vínculo, a reativação é uma ação da empresa responsável ou do administrador.',
  UNIVERSITY_SUSPENDED: 'O histórico e o documento foram mantidos. Quando a administração reativar a universidade, a empresa responsável ou o administrador poderá reativar a candidatura.',
}
const GENERIC_NEXT_STEP = 'O histórico e o documento foram mantidos. Depois de regularizar o vínculo, a reativação é uma ação da empresa responsável ou do administrador.'
</script>

<template>
  <article class="rounded-card border border-line bg-surface p-5 shadow-card">
    <div class="flex flex-wrap items-start justify-between gap-2">
      <div class="min-w-0">
        <h2 class="text-lg font-semibold">
          <RouterLink :to="{ name: 'student-job', params: { jobId: application.jobId } }" class="inline-block py-1 hover:underline">{{ application.jobTitle }}</RouterLink>
        </h2>
        <p class="text-muted">{{ application.companyName }}</p>
      </div>
      <StatusBadge :tone="APPLICATION_STATUS_TONE[application.status]">{{ APPLICATION_STATUS_LABEL[application.status] }}</StatusBadge>
    </div>
    <p class="mt-2 text-sm text-muted">Enviada em {{ formatDate(application.appliedAt) }} · {{ RESUME_TYPE_LABEL[application.resumeType] }}</p>
    <div class="mt-2 space-y-1 text-sm" data-testid="score-at-application">
      <template v-if="application.matchScoreAtApplication !== null">
        <p>Nota no envio: <span class="font-medium tabular-nums">{{ application.matchScoreAtApplication }}/100</span> <span class="text-muted">(estruturada, calculada no momento do envio)</span></p>
        <p v-if="current !== null">Nota estruturada atual: <span class="font-medium tabular-nums">{{ current }}/100</span> <span class="text-muted">({{ change(current, application.matchScoreAtApplication) }})</span></p>
        <p v-else-if="compareError" class="text-muted">Não foi possível calcular a nota atual (a vaga pode não estar mais aberta).</p>
        <button v-if="current === null" type="button" data-testid="compare-score" :disabled="comparing" class="inline-flex min-h-11 items-center font-medium text-primary underline underline-offset-4 disabled:opacity-60" @click="compare">{{ comparing ? 'Calculando…' : 'Comparar com a nota atual' }}</button>
      </template>
      <p v-else class="text-muted">Nota no envio: não registrada (candidatura anterior ao registro ou currículo-base sem dados para comparar).</p>
    </div>
    <p v-if="application.status === 'REJECTED' && application.statusReason" class="mt-2 text-sm" data-testid="rejection-reason">
      <span class="font-medium">Motivo da rejeição:</span> {{ application.statusReason }}
    </p>
    <div v-if="application.status === 'SUSPENDED'" class="mt-2 space-y-1 text-sm">
      <p v-if="application.suspensionReason">
        <span v-if="application.suspendedAt">Suspensa em {{ formatDate(application.suspendedAt) }}, porque </span><span v-else>Suspensa porque </span>{{ CAUSE[application.suspensionReason] }}
      </p>
      <p v-else>Candidatura suspensa porque seu vínculo acadêmico deixou de valer.</p>
      <p>{{ (application.suspensionReason && NEXT_STEP[application.suspensionReason]) || GENERIC_NEXT_STEP }}</p>
      <RouterLink to="/estudante/vinculo" class="inline-flex min-h-11 items-center font-medium text-primary underline underline-offset-4">Ver meu vínculo acadêmico</RouterLink>
    </div>

    <div class="mt-4"><ResumeViewer :application-id="application.id" :resume-type="application.resumeType" /></div>
  </article>
</template>
