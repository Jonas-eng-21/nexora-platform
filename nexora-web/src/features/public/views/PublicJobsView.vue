<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useLoader } from '@/shared/composables/useLoader'
import BaseButton from '@/shared/ui/BaseButton.vue'
import EmptyState from '@/shared/ui/EmptyState.vue'
import LoadState from '@/shared/ui/LoadState.vue'
import Pagination from '@/shared/ui/Pagination.vue'
import SelectField from '@/shared/ui/SelectField.vue'
import TextField from '@/shared/ui/TextField.vue'
import { DURATION_ERROR, JOB_SHIFT_OPTIONS, parseMoney, parseMonths } from '@/features/jobs/shiftStipend'
import { JOB_LEVEL_OPTIONS, WORK_MODEL_OPTIONS } from '@/features/students/labels'
import type { Page } from '@/features/students/types'
import { publicJobApi } from '../api/publicJobApi'
import PublicJobCard from '../components/PublicJobCard.vue'
import { usePublicAreas } from '../composables/usePublicAreas'
import type { PublicJobFilters, PublicJobSummary } from '../types'

const route = useRoute()
const router = useRouter()
const { options: areaOptions } = usePublicAreas()

// Filtros e página ficam na URL: o link é compartilhável e o botão voltar funciona.
const q = (key: string) => (typeof route.query[key] === 'string' ? (route.query[key] as string) : '')
const page = computed(() => Math.max(0, Number.parseInt(q('pagina'), 10) || 0))
const filters = computed<PublicJobFilters>(() => ({ search: q('busca'), area: q('area'), workModel: q('modelo'), level: q('nivel'), location: q('local'), shift: q('turno'), minSalary: q('bolsaMin'), maxDuration: q('duracaoMax') }))
const draft = reactive<PublicJobFilters>({ search: '', area: '', workModel: '', level: '', location: '', shift: '', minSalary: '', maxDuration: '' })
const minSalaryError = ref('')
const durationError = ref('')
const hasFilters = computed(() => Object.values(filters.value).some(Boolean))
// O termo tem campo próprio; "filtros aplicados" conta só os do painel.
const panelCount = computed(() => [filters.value.area, filters.value.workModel, filters.value.level, filters.value.location, filters.value.shift, filters.value.minSalary, filters.value.maxDuration].filter(Boolean).length)
const panelOpen = ref(false)

const list = useLoader<Page<PublicJobSummary>>(() => publicJobApi.search(filters.value, page.value), { immediate: false })
watch(
  () => (route.name === 'public-jobs' ? route.fullPath : null),
  (path) => {
    if (path === null) return
    Object.assign(draft, filters.value)
    minSalaryError.value = ''
    durationError.value = ''
    void list.load()
  },
  { immediate: true },
)

const items = computed(() => list.data.value?.content ?? [])
const total = computed(() => list.data.value?.totalElements ?? 0)

function toQuery(next: PublicJobFilters): Record<string, string> {
  const query: Record<string, string> = {}
  if (next.search.trim()) query.busca = next.search.trim()
  if (next.area) query.area = next.area
  if (next.workModel) query.modelo = next.workModel
  if (next.level) query.nivel = next.level
  if (next.location.trim()) query.local = next.location.trim()
  if (next.shift) query.turno = next.shift
  const minSalary = parseMoney(next.minSalary)
  if (minSalary != null && !Number.isNaN(minSalary)) query.bolsaMin = String(minSalary)
  const maxDuration = parseMonths(next.maxDuration)
  if (maxDuration != null && !Number.isNaN(maxDuration)) query.duracaoMax = String(maxDuration)
  return query
}
const go = (query: Record<string, string>) => router.push({ name: 'public-jobs', query })
// Cada formulário muda só o seu grupo e preserva o outro, lido da URL (o que está aplicado de fato).
const applySearch = () => go(toQuery({ ...filters.value, search: draft.search }))
const applyPanel = () => {
  minSalaryError.value = Number.isNaN(parseMoney(draft.minSalary)) ? 'Informe um valor válido, como 1500 ou 1500,50.' : ''
  durationError.value = Number.isNaN(parseMonths(draft.maxDuration)) ? DURATION_ERROR : ''
  if (minSalaryError.value || durationError.value) return
  return go(toQuery({ ...filters.value, area: draft.area, workModel: draft.workModel, level: draft.level, location: draft.location, shift: draft.shift, minSalary: draft.minSalary, maxDuration: draft.maxDuration }))
}
const clearFilters = () => go({})
const setPage = (p: number) => router.push({ name: 'public-jobs', query: { ...route.query, pagina: String(p) } })
</script>

<template>
  <div class="space-y-6">
    <header class="max-w-3xl space-y-1.5">
      <h1 class="text-2xl font-bold tracking-tight sm:text-3xl">Vagas abertas</h1>
      <p class="text-muted">
        O Nexora é um projeto acadêmico: as vagas e empresas exibidas são demonstrativas. Para se candidatar é preciso entrar com uma conta de estudante.
      </p>
    </header>

    <form role="search" aria-label="Buscar vagas" class="grid gap-3 rounded-card border border-line-strong bg-surface p-3 sm:grid-cols-[1fr_auto] sm:items-end" @submit.prevent="applySearch">
      <TextField v-model="draft.search" label="Cargo, empresa ou tecnologia" name="busca" autocomplete="off" :show-optional="false" />
      <BaseButton type="submit">Buscar</BaseButton>
    </form>

    <div class="grid items-start gap-6 lg:grid-cols-[16rem_1fr] lg:gap-8">
      <div>
        <button
          type="button"
          class="flex min-h-11 w-full items-center justify-between rounded-card border border-line bg-surface px-4 text-sm font-medium lg:hidden"
          :aria-expanded="panelOpen"
          aria-controls="filtros-vagas"
          @click="panelOpen = !panelOpen"
        >
          <span>Filtros{{ panelCount ? ` (${panelCount} ${panelCount === 1 ? 'aplicado' : 'aplicados'})` : '' }}</span>
          <span class="text-primary">{{ panelOpen ? 'Recolher' : 'Abrir' }}</span>
        </button>

        <form id="filtros-vagas" aria-label="Filtros de vagas" class="mt-3 space-y-4 rounded-card border border-line bg-surface p-4 lg:mt-0 lg:block" :class="panelOpen ? 'block' : 'hidden lg:block'" @submit.prevent="applyPanel">
          <h2 class="hidden text-base font-semibold lg:block">Filtros</h2>
          <SelectField v-model="draft.area" label="Área" name="area" :show-optional="false" placeholder="Todas" :options="areaOptions" />
          <SelectField v-model="draft.workModel" label="Modalidade" name="modelo" :show-optional="false" placeholder="Todas" :options="WORK_MODEL_OPTIONS" />
          <SelectField v-model="draft.level" label="Nível" name="nivel" :show-optional="false" placeholder="Todos" :options="JOB_LEVEL_OPTIONS" />
          <TextField v-model="draft.location" label="Localização" name="local" autocomplete="off" :show-optional="false" />
          <SelectField v-model="draft.shift" label="Turno" name="turno" :show-optional="false" placeholder="Todos" :options="JOB_SHIFT_OPTIONS" />
          <TextField v-model="draft.minSalary" label="Bolsa a partir de (R$)" name="bolsaMin" inputmode="decimal" autocomplete="off" :show-optional="false" :error="minSalaryError" />
          <TextField v-model="draft.maxDuration" label="Duração máxima (meses)" name="duracaoMax" inputmode="numeric" autocomplete="off" :show-optional="false" :error="durationError" />
          <p class="text-sm text-muted">Vagas sem esse dado não aparecem quando o filtro está ativo.</p>
          <div class="grid gap-2">
            <BaseButton type="submit" block>Aplicar filtros</BaseButton>
            <BaseButton variant="secondary" block :disabled="!hasFilters" @click="clearFilters">Limpar filtros</BaseButton>
          </div>
        </form>
      </div>

      <section aria-label="Resultados" class="min-w-0 space-y-4">
        <p v-if="list.data.value && !list.loading.value" class="flex flex-wrap justify-between gap-2 text-sm text-muted" role="status">
          <span>{{ total === 1 ? '1 vaga encontrada' : `${total} vagas encontradas` }}</span>
          <span>Mais recentes primeiro</span>
        </p>
        <LoadState :loading="list.loading.value" :error="list.error.value" label="Carregando vagas…" @retry="list.load">
          <EmptyState v-if="!items.length" title="Nenhuma vaga encontrada" :description="hasFilters ? 'Nenhuma vaga aberta corresponde a esta busca e a estes filtros.' : 'Não há vagas abertas no momento.'">
            <BaseButton v-if="hasFilters" variant="secondary" @click="clearFilters">Limpar busca e filtros</BaseButton>
          </EmptyState>
          <ul v-else class="space-y-3">
            <li v-for="job in items" :key="job.id"><PublicJobCard :job="job" /></li>
          </ul>
          <Pagination v-if="list.data.value && list.data.value.totalPages > 1" class="mt-6" :page="list.data.value.page" :total-pages="list.data.value.totalPages" @update:page="setPage" />
        </LoadState>
      </section>
    </div>
  </div>
</template>
