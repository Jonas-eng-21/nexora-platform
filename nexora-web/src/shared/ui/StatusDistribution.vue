<script setup lang="ts">
import ProgressBar from './ProgressBar.vue'

// Distribuição simples por situação: rótulo, número e uma barra proporcional ao total (sem gráficos decorativos).
defineProps<{ items: { key: string; label: string; value: number }[]; total: number }>()
</script>

<template>
  <ul class="space-y-3">
    <li v-for="item in items" :key="item.key">
      <div class="flex items-baseline justify-between gap-3 text-sm">
        <span>{{ item.label }}</span>
        <span class="font-medium tabular-nums">{{ item.value }}</span>
      </div>
      <ProgressBar v-if="total > 0" class="mt-1" :value="item.value" :max="total" :label="`${item.label}: ${item.value} de ${total}`" />
    </li>
  </ul>
</template>
