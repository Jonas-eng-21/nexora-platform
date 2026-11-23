import { computed, ref } from 'vue'
import { publicJobApi } from '../api/publicJobApi'
import type { AreaOption } from '@/features/students/types'

// Catálogo fixo no backend: uma leitura por carga da página basta.
const areas = ref<AreaOption[]>([])
let pending: Promise<void> | null = null

export function resetPublicAreasCache() {
  areas.value = []
  pending = null
}

export function usePublicAreas() {
  if (!areas.value.length && !pending) {
    pending = publicJobApi
      .listAreas()
      .then((list) => { areas.value = list })
      .catch(() => { pending = null })
  }
  const options = computed(() => areas.value.map((a) => ({ value: a.code, label: a.label })))
  const label = (code: string) => areas.value.find((a) => a.code === code)?.label ?? code
  return { options, label }
}
