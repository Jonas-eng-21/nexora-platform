<script setup lang="ts">
import { computed } from 'vue'
import { RouterLink } from 'vue-router'
import { ApiError } from '@/shared/api/apiError'
import { useLoader } from '@/shared/composables/useLoader'
import AlertMessage from '@/shared/ui/AlertMessage.vue'
import EmptyState from '@/shared/ui/EmptyState.vue'
import LoadState from '@/shared/ui/LoadState.vue'
import ProgressBar from '@/shared/ui/ProgressBar.vue'
import SectionCard from '@/shared/ui/SectionCard.vue'
import { APPLICATION_STATUS_LABEL } from '@/features/applications/labels'
import { jobManagementApi } from '@/features/jobs/api/jobManagementApi'
import { companyApi } from '../api/companyApi'

const profile = useLoader(() =>
  companyApi.getProfile().catch((e) => {
    if (e instanceof ApiError && e.code === 'COMPANY_PROFILE_NOT_FOUND') return null
    throw e
  }),
)

const summary = useLoader(() => companyApi.getSummary())
// Só a lista (até 10 vagas abertas); os números vêm do resumo, uma chamada, sem consultar vaga por vaga.
const open = useLoader(() => jobManagementApi.listMine('OPEN', 0, 10))

const waiting = computed(() => summary.data.value?.applicationsByStatus.SUBMITTED ?? 0)
const STATUSES = ['SUBMITTED', 'IN_REVIEW', 'APPROVED', 'REJECTED', 'SUSPENDED'] as const
</script>

<template>
  <div class="space-y-6">
    <h1 class="text-2xl font-semibold">Início</h1>

    <LoadState :loading="profile.loading.value" :error="profile.error.value" label="Carregando perfil…" @retry="profile.load">
      <AlertMessage v-if="profile.data.value === null" tone="warning">
        <strong>Falta preencher o perfil da empresa.</strong> Sem ele não é possível publicar vagas.
        <RouterLink :to="{ name: 'company-profile' }" class="font-medium underline underline-offset-4">Preencher perfil</RouterLink>
      </AlertMessage>
    </LoadState>

    <SectionCard title="Vagas abertas e candidaturas aguardando análise">
      <LoadState :loading="summary.loading.value" :error="summary.error.value" label="Carregando indicadores…" @retry="summary.load">
        <p v-if="summary.data.value" class="mb-4 text-lg font-semibold" data-testid="waiting">
          <template v-if="waiting === 0">Nenhuma candidatura aguardando análise.</template>
          <template v-else>{{ waiting }} {{ waiting === 1 ? 'candidatura aguardando' : 'candidaturas aguardando' }} análise.</template>
        </p>
      </LoadState>
      <LoadState :loading="open.loading.value" :error="open.error.value" label="Carregando vagas…" @retry="open.load">
        <EmptyState v-if="!open.data.value?.content.length" title="Nenhuma vaga aberta" description="Publique uma vaga para receber candidaturas e ver estudantes recomendados.">
          <RouterLink :to="{ name: 'company-job-new' }" class="font-medium text-primary underline underline-offset-4">Publicar vaga</RouterLink>
        </EmptyState>
        <template v-else>
          <ul class="divide-y divide-line">
            <li v-for="job in open.data.value.content" :key="job.id" class="flex flex-wrap items-center justify-between gap-3 py-3 first:pt-0 last:pb-0">
              <p class="min-w-0 font-medium">{{ job.title }}</p>
              <div class="flex flex-wrap gap-x-4">
                <RouterLink :to="{ name: 'company-job-applications', params: { jobId: job.id }, query: { status: 'SUBMITTED' } }" class="inline-flex min-h-11 items-center text-sm font-medium text-primary underline underline-offset-4">Analisar candidaturas</RouterLink>
                <RouterLink :to="{ name: 'company-job-students', params: { jobId: job.id } }" class="inline-flex min-h-11 items-center text-sm font-medium text-primary underline underline-offset-4">Estudantes recomendados</RouterLink>
              </div>
            </li>
          </ul>
          <p v-if="open.data.value.totalElements > open.data.value.content.length" class="mt-3 text-sm text-muted">
            Mostrando {{ open.data.value.content.length }} de {{ open.data.value.totalElements }} vagas abertas.
            <RouterLink :to="{ name: 'company-jobs', query: { status: 'OPEN' } }" class="font-medium text-primary underline underline-offset-4">Ver todas</RouterLink>
          </p>
        </template>
      </LoadState>
    </SectionCard>

    <SectionCard v-if="summary.data.value" title="Indicadores" description="Considera as vagas não excluídas da sua empresa.">
      <div data-testid="indicators" class="space-y-5">
        <dl class="grid gap-x-6 gap-y-2 text-sm sm:grid-cols-2">
          <div><dt class="text-muted">Vagas abertas</dt><dd class="font-medium tabular-nums">{{ summary.data.value.openJobsCount }}</dd></div>
          <div><dt class="text-muted">Candidaturas recebidas</dt><dd class="font-medium tabular-nums">{{ summary.data.value.totalApplications }}</dd></div>
        </dl>
        <div>
          <h2 class="mb-2 text-base font-semibold">Candidaturas por situação</h2>
          <ul class="space-y-3">
            <li v-for="status in STATUSES" :key="status">
              <div class="flex items-baseline justify-between gap-3 text-sm">
                <span>{{ APPLICATION_STATUS_LABEL[status] }}</span>
                <span class="font-medium tabular-nums">{{ summary.data.value.applicationsByStatus[status] }}</span>
              </div>
              <ProgressBar v-if="summary.data.value.totalApplications > 0" class="mt-1" :value="summary.data.value.applicationsByStatus[status]" :max="summary.data.value.totalApplications" :label="`${APPLICATION_STATUS_LABEL[status]}: ${summary.data.value.applicationsByStatus[status]} de ${summary.data.value.totalApplications} candidaturas`" />
            </li>
          </ul>
        </div>
        <div>
          <p data-testid="approval-rate" class="text-sm">
            <span class="text-muted">Taxa de aprovação: </span>
            <span v-if="summary.data.value.approvalRatePercent === null" class="font-medium">Sem candidaturas decididas</span>
            <span v-else class="font-medium tabular-nums">{{ summary.data.value.approvalRatePercent }}% ({{ summary.data.value.approvedCount }} de {{ summary.data.value.decidedCount }} decididas)</span>
          </p>
          <p class="mt-1 text-sm text-muted">Só conta candidaturas aprovadas e rejeitadas; as demais ainda não foram decididas.</p>
        </div>
      </div>
    </SectionCard>
  </div>
</template>
