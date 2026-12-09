<script setup lang="ts">
import { RouterLink } from 'vue-router'
import { formatDate } from '@/shared/format'
import { JOB_LEVEL_LABEL, WORK_MODEL_LABEL } from '@/features/students/labels'
import JobShiftStipend from '@/features/jobs/components/JobShiftStipend.vue'
import { usePublicAreas } from '../composables/usePublicAreas'
import type { PublicJobSummary } from '../types'

withDefaults(defineProps<{ job: PublicJobSummary; headingTag?: 'h2' | 'h3' }>(), { headingTag: 'h2' })
const { label: areaLabel } = usePublicAreas()
</script>

<template>
  <article class="grid content-start gap-2 break-words rounded-card border border-line bg-surface p-4 shadow-card sm:p-5">
    <component :is="headingTag" class="text-lg font-semibold leading-snug">
      <RouterLink :to="{ name: 'public-job', params: { jobId: job.id } }" class="inline-block py-0.5 hover:underline">{{ job.title }}</RouterLink>
    </component>
    <p class="text-muted">{{ job.companyName }}</p>
    <p class="text-sm text-muted">
      <span v-if="job.location">{{ job.location }} · </span>{{ WORK_MODEL_LABEL[job.workModel] }} · {{ JOB_LEVEL_LABEL[job.level] }} · {{ areaLabel(job.area) }}
    </p>
    <JobShiftStipend :shift="job.shift" :salary-min="job.salaryMin" :salary-max="job.salaryMax" :duration-months="job.durationMonths" />
    <p class="line-clamp-2 text-sm">{{ job.excerpt }}</p>
    <ul v-if="job.requiredSkills.length" class="flex flex-wrap gap-1.5" aria-label="Competências obrigatórias">
      <li v-for="skill in job.requiredSkills.slice(0, 4)" :key="skill" class="rounded-md border border-line px-2 py-0.5 text-xs text-muted">{{ skill }}</li>
    </ul>
    <p class="text-xs text-muted">Publicada em {{ formatDate(job.createdAt) }}</p>
  </article>
</template>
