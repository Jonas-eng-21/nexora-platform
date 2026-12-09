<script setup lang="ts">
import { formatDuration, formatStipend, shiftLabel } from '../shiftStipend'
import type { JobShift } from '../types'

defineProps<{ shift?: JobShift | null; salaryMin?: number | null; salaryMax?: number | null; durationMonths?: number | null }>()
</script>

<template>
  <p class="text-sm text-muted">Turno: {{ shiftLabel(shift) }} · Bolsa: {{ formatStipend(salaryMin, salaryMax) }} · Duração: {{ formatDuration(durationMonths) }}</p>
</template>
