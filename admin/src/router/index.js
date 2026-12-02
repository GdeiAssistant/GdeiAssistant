import { createRouter, createWebHistory } from 'vue-router'
import { getAdminToken } from '../api/admin'
import LoginView from '../views/LoginView.vue'
import ConsoleView from '../views/ConsoleView.vue'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/login', name: 'Login', component: LoginView },
    { path: '/', name: 'Console', component: ConsoleView, meta: { requiresAuth: true } },
    { path: '/:pathMatch(.*)*', redirect: '/' }
  ]
})

router.beforeEach((to) => {
  if (to.meta.requiresAuth && !getAdminToken()) {
    return '/login'
  }
  return true
})

export default router
