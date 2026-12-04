import { createRouter, createWebHashHistory } from 'vue-router'
import { useAuthStore } from '../stores/auth'

const router = createRouter({
  history: createWebHashHistory(),
  routes: [
    { path: '/', redirect: '/board' },
    { path: '/login', name: 'login', component: () => import('../views/LoginView.vue'), meta: { public: true } },
    { path: '/register', name: 'register', component: () => import('../views/RegisterView.vue'), meta: { public: true } },
    { path: '/pending', name: 'pending', component: () => import('../views/PendingView.vue') },
    { path: '/board', name: 'board', component: () => import('../views/BoardView.vue') },
    { path: '/profile', name: 'profile', component: () => import('../views/ProfileView.vue') },
    {
      path: '/admin',
      component: () => import('../views/admin/AdminLayout.vue'),
      meta: { admin: true },
      children: [
        { path: '', redirect: '/admin/overview' },
        { path: 'overview', name: 'admin-overview', component: () => import('../views/admin/DashboardView.vue') },
        { path: 'approvals', name: 'admin-approvals', component: () => import('../views/admin/ApprovalsView.vue') },
        { path: 'users', name: 'admin-users', component: () => import('../views/admin/UsersView.vue') },
        { path: 'tasks', name: 'admin-tasks', component: () => import('../views/admin/TasksView.vue') },
        { path: 'audit', name: 'admin-audit', component: () => import('../views/admin/AuditView.vue') },
        { path: 'settings', name: 'admin-settings', component: () => import('../views/admin/SettingsView.vue') }
      ]
    },
    { path: '/:pathMatch(.*)*', redirect: '/board' }
  ]
})

router.beforeEach((to) => {
  const auth = useAuthStore()
  const isPublic = Boolean(to.meta.public)
  if (!auth.isAuthenticated) {
    return isPublic ? true : { name: 'login', query: { redirect: to.fullPath } }
  }
  if (auth.user?.status === 'PENDING' && to.name !== 'pending') {
    return { name: 'pending' }
  }
  if (to.name === 'pending' && auth.user?.status !== 'PENDING') {
    return { name: 'board' }
  }
  if (isPublic) {
    return auth.isAdmin ? { name: 'admin-overview' } : { name: 'board' }
  }
  if (to.meta.admin && !auth.isAdmin) {
    return { name: 'board' }
  }
  return true
})

export default router