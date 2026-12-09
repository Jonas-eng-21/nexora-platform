<script setup lang="ts">
import { computed, watch } from 'vue'
import { RouterLink, useRoute } from 'vue-router'
import { formatDate } from '@/shared/format'
import { setMetaDescription } from '@/shared/seo'
import { useLoader } from '@/shared/composables/useLoader'
import EmptyState from '@/shared/ui/EmptyState.vue'
import LoadState from '@/shared/ui/LoadState.vue'
import JobShiftStipend from '@/features/jobs/components/JobShiftStipend.vue'
import { JOB_LEVEL_LABEL, WORK_MODEL_LABEL } from '@/features/students/labels'
import { publicJobApi } from '../api/publicJobApi'
import ApplyCallout from '../components/ApplyCallout.vue'
import { usePublicAreas } from '../composables/usePublicAreas'

const route = useRoute()
const jobId = computed(() => String(route.params.jobId))
const { label: areaLabel } = usePublicAreas()

const job = useLoader(() => publicJobApi.get(jobId.value), { immediate: false })
// A mesma instância do componente é reaproveitada entre vagas: recarrega quando o id muda.
watch(
  () => (route.name === 'public-job' ? jobId.value : null),
  (id) => { if (id !== null) void job.load() },
  { immediate: true },
)
const notFound = computed(() => job.error.value?.code === 'JOB_NOT_FOUND')

// Título e descrição da aba acompanham a vaga carregada (SEO básico de uma SPA).
watch(
  () => job.data.value,
  (data) => {
    if (!data) return
    document.title = `${data.title} · ${data.company.name} · Nexora`
    setMetaDescription(`${data.title} em ${data.company.name}. ${data.description}`.replace(/\s+/g, ' ').slice(0, 155))
  },
)
</script>

<template>
  <div class="pb-32 lg:pb-0">
    <RouterLink :to="{ name: 'public-jobs' }" class="inline-flex min-h-11 items-center text-sm font-medium text-primary underline underline-offset-4">Voltar às vagas</RouterLink>

    <EmptyState v-if="notFound" title="Esta vaga não está mais disponível" description="Ela pode ter sido encerrada ou removida pela empresa.">
      <RouterLink :to="{ name: 'public-jobs' }" class="font-medium text-primary underline underline-offset-4">Ver outras vagas</RouterLink>
    </EmptyState>
    <LoadState v-else :loading="job.loading.value" :error="job.error.value" label="Carregando vaga…" @retry="job.load">
      <div v-if="job.data.value" class="mt-2 grid items-start gap-6 lg:grid-cols-[1fr_20rem] lg:gap-8">
        <div class="min-w-0 space-y-5 break-words">
          <header class="space-y-1.5">
            <h1 class="text-2xl font-bold tracking-tight sm:text-3xl">{{ job.data.value.title }}</h1>
            <p class="text-lg text-muted">{{ job.data.value.company.name }}</p>
            <p class="text-sm text-muted">
              <span v-if="job.data.value.location">{{ job.data.value.location }} · </span>{{ WORK_MODEL_LABEL[job.data.value.workModel] }} · {{ JOB_LEVEL_LABEL[job.data.value.level] }} ·
              {{ areaLabel(job.data.value.area) }} · publicada em {{ formatDate(job.data.value.createdAt) }}
            </p>
            <JobShiftStipend :shift="job.data.value.shift" :salary-min="job.data.value.salaryMin" :salary-max="job.data.value.salaryMax" :duration-months="job.data.value.durationMonths" />
            <p class="text-sm text-muted">Projeto acadêmico: esta vaga é demonstrativa e não representa uma oportunidade real de contratação.</p>
          </header>

          <section aria-labelledby="sobre-vaga" class="space-y-2 rounded-card border border-line bg-surface p-5 shadow-card">
            <h2 id="sobre-vaga" class="text-lg font-semibold">Sobre a vaga</h2>
            <p class="whitespace-pre-line">{{ job.data.value.description }}</p>
          </section>

          <section aria-labelledby="requisitos" class="space-y-3 rounded-card border border-line bg-surface p-5 shadow-card">
            <h2 id="requisitos" class="text-lg font-semibold">Requisitos</h2>
            <div class="grid gap-5 sm:grid-cols-2">
              <div>
                <h3 class="mb-1.5 text-sm font-semibold">Obrigatórios</h3>
                <ul v-if="job.data.value.requiredSkills.length" class="list-disc space-y-0.5 pl-5">
                  <li v-for="skill in job.data.value.requiredSkills" :key="skill">{{ skill }}</li>
                </ul>
                <p v-else class="text-sm text-muted">Nenhuma competência obrigatória informada.</p>
              </div>
              <div>
                <h3 class="mb-1.5 text-sm font-semibold">Desejáveis</h3>
                <ul v-if="job.data.value.desiredSkills.length" class="list-disc space-y-0.5 pl-5">
                  <li v-for="skill in job.data.value.desiredSkills" :key="skill">{{ skill }}</li>
                </ul>
                <p v-else class="text-sm text-muted">Nenhuma competência desejável informada.</p>
              </div>
            </div>
          </section>

          <section aria-labelledby="empresa" class="space-y-3 rounded-card border border-line bg-surface p-5 shadow-card lg:hidden">
            <h2 id="empresa" class="text-lg font-semibold">Sobre a empresa</h2>
            <dl class="grid gap-2 text-sm">
              <div><dt class="text-xs text-muted">Nome</dt><dd>{{ job.data.value.company.name }}</dd></div>
              <div v-if="job.data.value.company.sector"><dt class="text-xs text-muted">Setor</dt><dd>{{ job.data.value.company.sector }}</dd></div>
              <div v-if="job.data.value.company.location"><dt class="text-xs text-muted">Localização</dt><dd>{{ job.data.value.company.location }}</dd></div>
              <div v-if="job.data.value.company.description"><dt class="text-xs text-muted">Descrição</dt><dd>{{ job.data.value.company.description }}</dd></div>
            </dl>
          </section>
        </div>

        <aside aria-label="Candidatura e empresa" class="hidden gap-4 lg:sticky lg:top-4 lg:grid">
          <ApplyCallout :job-id="job.data.value.id" />
          <section aria-labelledby="empresa-lateral" class="grid gap-3 rounded-card border border-line bg-surface p-5 shadow-card">
            <h2 id="empresa-lateral" class="text-base font-semibold">Sobre a empresa</h2>
            <dl class="grid gap-2 text-sm">
              <div><dt class="text-xs text-muted">Nome</dt><dd>{{ job.data.value.company.name }}</dd></div>
              <div v-if="job.data.value.company.sector"><dt class="text-xs text-muted">Setor</dt><dd>{{ job.data.value.company.sector }}</dd></div>
              <div v-if="job.data.value.company.location"><dt class="text-xs text-muted">Localização</dt><dd>{{ job.data.value.company.location }}</dd></div>
              <div v-if="job.data.value.company.description"><dt class="text-xs text-muted">Descrição</dt><dd>{{ job.data.value.company.description }}</dd></div>
            </dl>
          </section>
        </aside>
      </div>

      <div v-if="job.data.value" class="fixed inset-x-0 bottom-0 z-10 border-t border-line bg-surface px-4 pt-3 pb-[max(0.75rem,env(safe-area-inset-bottom))] lg:hidden">
        <ApplyCallout :job-id="job.data.value.id" variant="bar" />
      </div>
    </LoadState>
  </div>
</template>
