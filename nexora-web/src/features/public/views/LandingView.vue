<script setup lang="ts">
import { reactive } from 'vue'
import { RouterLink, useRouter } from 'vue-router'
import { useLoader } from '@/shared/composables/useLoader'
import BaseButton from '@/shared/ui/BaseButton.vue'
import EmptyState from '@/shared/ui/EmptyState.vue'
import LoadState from '@/shared/ui/LoadState.vue'
import ProgressBar from '@/shared/ui/ProgressBar.vue'
import TextField from '@/shared/ui/TextField.vue'
import { publicJobApi } from '../api/publicJobApi'
import PublicJobCard from '../components/PublicJobCard.vue'

const router = useRouter()
const draft = reactive({ search: '', location: '' })
const recent = useLoader(() => publicJobApi.search({}, 0, 4))

function search() {
  const query: Record<string, string> = {}
  if (draft.search.trim()) query.busca = draft.search.trim()
  if (draft.location.trim()) query.local = draft.location.trim()
  return router.push({ name: 'public-jobs', query })
}

const roles = [
  { title: 'Para estudantes', text: 'Monte um currículo estruturado, peça a validação do seu vínculo à universidade e candidate-se com o currículo da plataforma ou com um PDF.', cta: 'Criar conta de estudante', perfil: 'STUDENT' },
  { title: 'Para empresas', text: 'Publique vagas com requisitos obrigatórios e desejáveis e veja os candidatos ordenados por afinidade, com a justificativa.', cta: 'Criar conta de empresa', perfil: 'COMPANY' },
  { title: 'Para universidades', text: 'Receba solicitações de vínculo, aprove ou rejeite e acompanhe quem está apto a se candidatar.', cta: 'Cadastrar universidade', perfil: 'UNIVERSITY' },
]
</script>

<template>
  <div class="space-y-14 sm:space-y-16">
    <section aria-labelledby="hero" class="max-w-3xl space-y-5">
      <h1 id="hero" class="text-3xl font-bold leading-tight tracking-tight sm:text-5xl">Vagas de tecnologia em Garanhuns e região</h1>
      <p class="max-w-prose text-lg text-muted">
        Estudantes com vínculo acadêmico validado se candidatam a vagas de empresas locais. A nota de afinidade mostra os critérios que a compõem.
      </p>
      <form role="search" aria-label="Buscar vagas" class="grid gap-3 rounded-card border border-line-strong bg-surface p-3 md:grid-cols-[1fr_14rem_auto] md:items-end" @submit.prevent="search">
        <TextField v-model="draft.search" label="Cargo, empresa ou tecnologia" name="busca" autocomplete="off" :show-optional="false" />
        <TextField v-model="draft.location" label="Localização" name="local" autocomplete="off" :show-optional="false" />
        <BaseButton type="submit">Buscar vagas</BaseButton>
      </form>
      <p class="max-w-prose text-sm text-muted">
        O Nexora é um projeto acadêmico (TCC). As vagas e empresas exibidas são demonstrativas e não representam oportunidades reais de contratação.
      </p>
    </section>

    <section aria-labelledby="recentes" class="space-y-4">
      <div class="flex flex-wrap items-baseline justify-between gap-2">
        <h2 id="recentes" class="text-xl font-semibold tracking-tight sm:text-2xl">Vagas publicadas recentemente</h2>
        <RouterLink :to="{ name: 'public-jobs' }" class="inline-flex min-h-11 items-center text-sm font-medium text-primary underline underline-offset-4">Ver todas as vagas</RouterLink>
      </div>
      <LoadState :loading="recent.loading.value" :error="recent.error.value" label="Carregando vagas…" @retry="recent.load">
        <EmptyState v-if="!recent.data.value?.content.length" title="Ainda não há vagas abertas" description="Quando uma empresa publicar uma vaga, ela aparece aqui." />
        <ul v-else class="grid gap-3 sm:gap-4 md:grid-cols-2">
          <li v-for="job in recent.data.value.content" :key="job.id"><PublicJobCard :job="job" heading-tag="h3" /></li>
        </ul>
      </LoadState>
    </section>

    <section id="como-funciona" aria-labelledby="como" class="scroll-mt-4 space-y-4">
      <h2 id="como" class="text-xl font-semibold tracking-tight sm:text-2xl">Como o Nexora funciona</h2>
      <div class="grid gap-6 md:grid-cols-3">
        <article v-for="role in roles" :key="role.perfil" class="grid content-start gap-1.5 border-t border-line-strong pt-3.5">
          <h3 class="font-semibold">{{ role.title }}</h3>
          <p class="text-muted">{{ role.text }}</p>
          <RouterLink :to="{ name: 'register', query: { perfil: role.perfil } }" class="inline-flex min-h-11 items-center text-sm font-medium text-primary underline underline-offset-4">{{ role.cta }}</RouterLink>
        </article>
      </div>
    </section>

    <section id="matching" aria-labelledby="matching-titulo" class="grid scroll-mt-4 items-start gap-6 md:grid-cols-2 md:gap-8">
      <div class="max-w-prose space-y-2.5">
        <h2 id="matching-titulo" class="text-xl font-semibold tracking-tight sm:text-2xl">Matching que mostra o cálculo</h2>
        <p class="text-muted">
          A nota vai de 0 a 100 e é calculada sobre o currículo-base do estudante e os requisitos da vaga. Competências obrigatórias pesam mais que as desejáveis, e cada nota vem com as competências atendidas e as que faltam.
        </p>
        <p class="text-muted">A nota é um critério de ordenação. Ela não prevê contratação. O PDF anexado à candidatura nunca entra no cálculo.</p>
      </div>
      <article aria-labelledby="exemplo" class="grid gap-3 rounded-card border border-line bg-surface p-5">
        <h3 id="exemplo" class="text-sm font-semibold">Exemplo de nota para uma vaga</h3>
        <div class="grid gap-1.5">
          <p class="flex justify-between gap-2 text-sm"><span>Afinidade</span><strong>72 de 100</strong></p>
          <ProgressBar :value="72" label="Afinidade de exemplo: 72 de 100" />
          <p class="text-xs text-muted">Cálculo estruturado. Valores de exemplo.</p>
        </div>
        <div class="grid grid-cols-2 gap-3 text-sm">
          <div><h4 class="mb-1 text-sm font-semibold">Atendidas</h4><ul class="list-disc space-y-0.5 pl-4 text-muted"><li>Vue 3</li><li>TypeScript</li></ul></div>
          <div><h4 class="mb-1 text-sm font-semibold">Ausentes</h4><ul class="list-disc space-y-0.5 pl-4 text-muted"><li>Testes automatizados</li></ul></div>
        </div>
      </article>
    </section>

    <section aria-labelledby="cta" class="flex flex-wrap items-center justify-between gap-4 rounded-card border border-line bg-surface p-5 sm:p-7">
      <h2 id="cta" class="max-w-[34ch] text-xl font-semibold tracking-tight">Crie uma conta para se candidatar ou publicar vagas</h2>
      <div class="flex w-full flex-wrap gap-2 sm:w-auto">
        <RouterLink :to="{ name: 'register' }" class="inline-flex min-h-11 flex-1 items-center justify-center rounded-control bg-primary px-4 text-sm font-semibold text-on-primary hover:bg-primary-hover sm:flex-none">Criar conta</RouterLink>
        <RouterLink :to="{ name: 'login' }" class="inline-flex min-h-11 flex-1 items-center justify-center rounded-control border border-line-strong bg-surface px-4 text-sm font-medium hover:bg-primary-soft sm:flex-none">Entrar</RouterLink>
      </div>
    </section>
  </div>
</template>
