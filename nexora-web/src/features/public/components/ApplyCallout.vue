<script setup lang="ts">
import { computed } from 'vue'
import { RouterLink } from 'vue-router'
import { ROLE_LABEL } from '@/features/authentication/roles'
import { useSessionStore } from '@/features/authentication/stores/session'

const props = withDefaults(defineProps<{ jobId: string; variant?: 'card' | 'bar' }>(), { variant: 'card' })
const session = useSessionStore()

// A candidatura em si continua no painel do estudante (ApplyPanel), onde a elegibilidade é verificada.
const redirect = computed(() => ({ redirect: `/vagas/${props.jobId}` }))
const isStudent = computed(() => session.isAuthenticated && session.role === 'STUDENT')
const isOtherRole = computed(() => session.isAuthenticated && session.role !== 'STUDENT')
const bar = computed(() => props.variant === 'bar')
const primary = 'inline-flex min-h-11 w-full items-center justify-center rounded-control bg-primary px-4 text-sm font-semibold text-on-primary hover:bg-primary-hover'
</script>

<template>
  <section
    :aria-labelledby="bar ? undefined : 'candidatar-titulo'"
    :aria-label="bar ? 'Candidatura' : undefined"
    :class="bar ? 'grid gap-1.5' : 'grid gap-3 rounded-card border border-line bg-surface p-5 shadow-card'"
  >
    <h2 v-if="!bar" id="candidatar-titulo" class="text-base font-semibold">Candidatar-se</h2>

    <template v-if="isStudent">
      <RouterLink :to="{ name: 'student-job', params: { jobId } }" :class="primary">Abrir no painel para se candidatar</RouterLink>
      <p class="text-center text-xs text-muted" :class="bar ? '' : 'sm:text-left'">A candidatura é feita no painel do estudante e exige vínculo acadêmico aprovado.</p>
    </template>

    <template v-else-if="isOtherRole">
      <p class="text-sm text-muted">Você está conectado como {{ ROLE_LABEL[session.role!] }}. Candidaturas são feitas por contas de estudante.</p>
      <RouterLink :to="session.homePath" class="inline-flex min-h-11 w-full items-center justify-center rounded-control border border-line-strong bg-surface px-4 text-sm font-medium hover:bg-primary-soft">Ir para o meu painel</RouterLink>
    </template>

    <template v-else>
      <RouterLink :to="{ name: 'login', query: redirect }" :class="primary">Entrar para se candidatar</RouterLink>
      <p class="text-center text-xs text-muted" :class="bar ? '' : 'sm:text-left'">
        Só estudantes com vínculo acadêmico aprovado podem se candidatar.
        <RouterLink :to="{ name: 'register', query: redirect }" class="text-primary underline underline-offset-4">Criar conta</RouterLink>
      </p>
    </template>
  </section>
</template>
