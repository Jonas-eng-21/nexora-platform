import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router'
import { setMetaDescription } from '@/shared/seo'
import { useSessionStore } from '@/features/authentication/stores/session'
import type { UserRole } from '@/features/authentication/types'

declare module 'vue-router' {
  interface RouteMeta {
    guestOnly?: boolean
    requiresAuth?: boolean
    role?: UserRole
    title?: string
    description?: string
    public?: boolean
  }
}


const routes: RouteRecordRaw[] = [
  {
    // Experiência pública (visitantes). Usuários autenticados em "/" seguem para o painel do papel (ver guard).
    path: '/',
    component: () => import('@/app/layouts/PublicLayout.vue'),
    meta: { public: true },
    children: [
      { path: '', name: 'landing', component: () => import('@/features/public/views/LandingView.vue'), meta: { public: true, title: 'Vagas de tecnologia em Garanhuns e região', description: 'Projeto acadêmico que conecta estudantes de tecnologia a vagas de empresas de Garanhuns e região, com matching explicável.' } },
      { path: 'vagas', name: 'public-jobs', component: () => import('@/features/public/views/PublicJobsView.vue'), meta: { public: true, title: 'Vagas abertas', description: 'Pesquise vagas de tecnologia por termo, área, modalidade, nível e localização.' } },
      { path: 'vagas/:jobId', name: 'public-job', component: () => import('@/features/public/views/PublicJobDetailView.vue'), meta: { public: true, title: 'Detalhe da vaga' } },
    ],
  },
  {
    path: '/',
    component: () => import('@/app/layouts/AuthLayout.vue'),
    children: [
      { path: 'login', name: 'login', component: () => import('@/features/authentication/views/LoginView.vue'), meta: { guestOnly: true, title: 'Entrar' } },
      { path: 'cadastro', name: 'register', component: () => import('@/features/authentication/views/RegisterView.vue'), meta: { guestOnly: true, title: 'Criar conta' } },
    ],
  },
  {
    path: '/',
    component: () => import('@/app/layouts/AppShell.vue'),
    meta: { requiresAuth: true },
    children: [
      {
        path: 'estudante',
        component: () => import('@/app/layouts/StudentLayout.vue'),
        meta: { requiresAuth: true, role: 'STUDENT' },
        children: [
          { path: '', name: 'student-home', component: () => import('@/features/students/views/StudentHomeView.vue'), meta: { title: 'Início' } },
          { path: 'perfil', name: 'student-profile', component: () => import('@/features/students/views/ProfileView.vue'), meta: { title: 'Perfil' } },
          { path: 'curriculo', name: 'student-resume', component: () => import('@/features/students/views/ResumeView.vue'), meta: { title: 'Currículo' } },
          { path: 'vinculo', name: 'student-affiliation', component: () => import('@/features/universities/views/AffiliationView.vue'), meta: { title: 'Vínculo acadêmico' } },
          { path: 'vagas', name: 'student-jobs', component: () => import('@/features/jobs/views/JobsView.vue'), meta: { title: 'Vagas' } },
          { path: 'vagas/:jobId', name: 'student-job', component: () => import('@/features/jobs/views/JobDetailView.vue'), meta: { title: 'Detalhe da vaga' } },
          { path: 'candidaturas', name: 'student-applications', component: () => import('@/features/applications/views/ApplicationsView.vue'), meta: { title: 'Candidaturas' } },
        ],
      },
      {
        path: 'empresa',
        component: () => import('@/app/layouts/CompanyLayout.vue'),
        meta: { requiresAuth: true, role: 'COMPANY' },
        children: [
          { path: '', name: 'company-home', component: () => import('@/features/companies/views/CompanyHomeView.vue'), meta: { title: 'Início' } },
          { path: 'perfil', name: 'company-profile', component: () => import('@/features/companies/views/CompanyProfileView.vue'), meta: { title: 'Perfil da empresa' } },
          { path: 'vagas', name: 'company-jobs', component: () => import('@/features/jobs/views/CompanyJobsView.vue'), meta: { title: 'Vagas' } },
          { path: 'vagas/nova', name: 'company-job-new', component: () => import('@/features/jobs/views/JobFormView.vue'), meta: { title: 'Nova vaga' } },
          { path: 'vagas/:jobId/editar', name: 'company-job-edit', component: () => import('@/features/jobs/views/JobFormView.vue'), meta: { title: 'Editar vaga' } },
          { path: 'vagas/:jobId/candidaturas', name: 'company-job-applications', component: () => import('@/features/applications/views/CompanyApplicationsView.vue'), meta: { title: 'Candidaturas recebidas' } },
          { path: 'vagas/:jobId/recomendados', name: 'company-job-students', component: () => import('@/features/matching/views/RecommendedStudentsView.vue'), meta: { title: 'Estudantes recomendados' } },
        ],
      },
      {
        path: 'universidade',
        component: () => import('@/app/layouts/UniversityLayout.vue'),
        meta: { requiresAuth: true, role: 'UNIVERSITY' },
        children: [
          { path: '', name: 'university-home', component: () => import('@/features/universities/views/UniversityHomeView.vue'), meta: { title: 'Início' } },
          { path: 'vinculos', name: 'university-affiliations', component: () => import('@/features/universities/views/UniversityAffiliationsView.vue'), meta: { title: 'Solicitações de vínculo' } },
          { path: 'perfil', name: 'university-profile', component: () => import('@/features/universities/views/UniversityProfileView.vue'), meta: { title: 'Perfil institucional' } },
        ],
      },
      {
        path: 'admin',
        component: () => import('@/app/layouts/AdminLayout.vue'),
        meta: { requiresAuth: true, role: 'ADMIN' },
        children: [
          { path: '', name: 'admin-home', component: () => import('@/features/administration/views/AdminHomeView.vue'), meta: { title: 'Início' } },
          { path: 'universidades', name: 'admin-universities', component: () => import('@/features/administration/views/AdminUniversitiesView.vue'), meta: { title: 'Universidades' } },
          { path: 'usuarios', name: 'admin-users', component: () => import('@/features/administration/views/AdminUsersView.vue'), meta: { title: 'Contas' } },
          { path: 'usuarios/:userId', name: 'admin-user', component: () => import('@/features/administration/views/AdminUserDetailView.vue'), meta: { title: 'Conta' } },
          { path: 'vinculos', name: 'admin-affiliations', component: () => import('@/features/administration/views/AdminAffiliationsView.vue'), meta: { title: 'Vínculos acadêmicos' } },
          { path: 'vagas', name: 'admin-jobs', component: () => import('@/features/administration/views/AdminJobsView.vue'), meta: { title: 'Vagas' } },
          { path: 'vagas/:jobId', name: 'admin-job', component: () => import('@/features/administration/views/AdminJobDetailView.vue'), meta: { title: 'Vaga' } },
          { path: 'vagas/:jobId/candidaturas', name: 'admin-job-applications', component: () => import('@/features/administration/views/AdminJobApplicationsView.vue'), meta: { title: 'Candidaturas da vaga' } },
          { path: 'empresas/:companyId', name: 'admin-company', component: () => import('@/features/administration/views/AdminCompanyView.vue'), meta: { title: 'Perfil da empresa' } },
          { path: 'auditoria', name: 'admin-audit', component: () => import('@/features/administration/views/AdminAuditView.vue'), meta: { title: 'Auditoria' } },
        ],
      },
      { path: 'acesso-negado', name: 'forbidden', component: () => import('@/app/views/ForbiddenView.vue'), meta: { requiresAuth: true, title: 'Acesso negado' } },
    ],
  },
  { path: '/:pathMatch(.*)*', name: 'not-found', component: () => import('@/app/views/NotFoundView.vue'), meta: { title: 'Página não encontrada' } },
]

export function createAppRouter() {
  const router = createRouter({
    history: createWebHistory(),
    routes,
    // Só a experiência pública rola para o topo ou para a âncora; as áreas autenticadas mantêm o comportamento atual.
    scrollBehavior: (to, _from, saved) => saved ?? (to.hash ? { el: to.hash } : to.meta.public ? { top: 0 } : undefined),
  })

  router.beforeEach(async (to) => {
    const session = useSessionStore()
    if (!session.initialized) await session.restore()

    // Visitante vê a página inicial; quem já tem sessão segue direto para o painel do seu papel.
    if (to.name === 'landing' && session.isAuthenticated) return session.homePath
    if (to.meta.guestOnly && session.isAuthenticated) return session.homePath
    if (to.meta.requiresAuth && !session.isAuthenticated) {
      const reason = session.restoreError ? 'unavailable' : undefined
      return { name: 'login', query: reason ? { reason } : undefined }
    }
    // A autorização real é do backend; aqui só evitamos expor telas de outro papel.
    if (to.meta.role && to.meta.role !== session.role) return { name: 'forbidden' }
    return true
  })

  router.afterEach((to) => {
    document.title = to.meta.title ? `${to.meta.title} · Nexora` : 'Nexora'
    setMetaDescription(to.meta.description)
  })

  return router
}
