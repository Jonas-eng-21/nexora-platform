<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { RouterLink, RouterView, useRoute } from 'vue-router'
import { ROLE_LABEL } from '@/features/authentication/roles'
import { useSessionStore } from '@/features/authentication/stores/session'
import BrandMark from '@/shared/ui/BrandMark.vue'
import ThemeToggle from '@/shared/ui/ThemeToggle.vue'

const session = useSessionStore()
const route = useRoute()
const menuOpen = ref(false)

// O menu fechado ao navegar evita que ele cubra a página nova (no mobile).
watch(() => route.fullPath, () => { menuOpen.value = false })

const links = [
  { label: 'Vagas', to: { name: 'public-jobs' } },
  { label: 'Como funciona', to: { name: 'landing', hash: '#como-funciona' } },
  { label: 'Matching', to: { name: 'landing', hash: '#matching' } },
]
const onJobs = computed(() => route.name === 'public-jobs' || route.name === 'public-job')
const panelLabel = computed(() => (session.role ? `Meu painel (${ROLE_LABEL[session.role]})` : 'Meu painel'))

const linkClass = 'inline-flex min-h-11 items-center rounded-control px-3 text-sm text-muted hover:text-fg'
const buttonClass = 'inline-flex whitespace-nowrap min-h-11 items-center justify-center rounded-control px-4 text-sm font-medium'
</script>

<template>
  <div class="flex min-h-dvh flex-col">
    <header class="border-b border-line bg-surface" @keydown.esc="menuOpen = false">
      <div class="mx-auto flex w-full max-w-6xl items-center gap-2 px-4 py-2.5 sm:gap-4">
        <RouterLink to="/" aria-label="Nexora, página inicial" class="rounded-control"><BrandMark /></RouterLink>

        <nav aria-label="Principal" class="mr-auto hidden items-center gap-1 md:flex">
          <RouterLink v-for="link in links" :key="link.label" :to="link.to" :class="[linkClass, link.label === 'Vagas' && onJobs ? '!text-fg font-semibold' : '']" :aria-current="link.label === 'Vagas' && onJobs ? 'page' : undefined">
            {{ link.label }}
          </RouterLink>
        </nav>
        <span class="mr-auto md:hidden"></span>

        <div class="hidden md:block"><ThemeToggle /></div>
        <template v-if="session.isAuthenticated">
          <RouterLink :to="session.homePath" :class="[buttonClass, 'border border-line-strong bg-surface hover:bg-primary-soft']"><span class="sm:hidden">Meu painel</span><span class="hidden sm:inline">{{ panelLabel }}</span></RouterLink>
        </template>
        <template v-else>
          <RouterLink :to="{ name: 'login' }" :class="[buttonClass, 'border border-line-strong bg-surface hover:bg-primary-soft']">Entrar</RouterLink>
          <RouterLink :to="{ name: 'register' }" :class="[buttonClass, 'hidden bg-primary font-semibold text-on-primary hover:bg-primary-hover md:inline-flex']">Criar conta</RouterLink>
        </template>

        <button
          type="button"
          class="inline-flex size-11 items-center justify-center rounded-control border border-line-strong bg-surface hover:bg-primary-soft md:hidden"
          :class="menuOpen ? 'bg-primary-soft' : ''"
          :aria-expanded="menuOpen"
          aria-controls="menu-publico"
          :aria-label="menuOpen ? 'Fechar menu' : 'Abrir menu'"
          @click="menuOpen = !menuOpen"
        >
          <svg v-if="!menuOpen" viewBox="0 0 20 20" class="size-5" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" aria-hidden="true"><path d="M3 6h14M3 10h14M3 14h14" /></svg>
          <svg v-else viewBox="0 0 20 20" class="size-5" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" aria-hidden="true"><path d="M5 5l10 10M15 5L5 15" /></svg>
        </button>
      </div>

      <nav v-show="menuOpen" id="menu-publico" aria-label="Menu" class="border-t border-line bg-surface px-4 py-2 md:hidden">
        <ul class="mx-auto max-w-6xl divide-y divide-line">
          <li v-for="link in links" :key="link.label"><RouterLink :to="link.to" class="flex min-h-11 items-center text-base">{{ link.label }}</RouterLink></li>
          <li v-if="!session.isAuthenticated"><RouterLink :to="{ name: 'register' }" class="flex min-h-11 items-center text-base font-semibold text-primary">Criar conta</RouterLink></li>
          <li class="flex min-h-11 items-center justify-between text-base"><span>Tema claro ou escuro</span><ThemeToggle /></li>
        </ul>
      </nav>
    </header>

    <main id="conteudo" class="mx-auto w-full max-w-6xl flex-1 px-4 py-8 sm:py-12">
      <RouterView />
    </main>

    <footer class="border-t border-line bg-surface">
      <div class="mx-auto flex w-full max-w-6xl flex-wrap justify-between gap-x-8 gap-y-4 px-4 py-6 text-sm text-muted">
        <p class="max-w-prose">O Nexora é um projeto acadêmico de conclusão de curso. As vagas e empresas exibidas são demonstrativas.</p>
        <nav aria-label="Rodapé" class="flex flex-wrap gap-x-4">
          <RouterLink :to="{ name: 'public-jobs' }" class="inline-flex min-h-11 items-center hover:text-fg">Vagas</RouterLink>
          <template v-if="!session.isAuthenticated">
            <RouterLink :to="{ name: 'login' }" class="inline-flex min-h-11 items-center hover:text-fg">Entrar</RouterLink>
            <RouterLink :to="{ name: 'register' }" class="inline-flex min-h-11 items-center hover:text-fg">Criar conta</RouterLink>
          </template>
        </nav>
      </div>
    </footer>
  </div>
</template>
