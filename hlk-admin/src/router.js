import { createRouter, createWebHistory } from 'vue-router'
import AdminLayout from '@/layouts/AdminLayout.vue'
import { hasRouteAccess } from '@/auth'

const routes = [
  {
    path: '/login',
    name: 'login',
    component: () => import('@/views/Login.vue'),
    meta: { title: '登录' }
  },
  {
    path: '/',
    component: AdminLayout,
    redirect: '/hlk/knowledge',
    children: [
      {
        path: 'hlk/knowledge',
        name: 'knowledge',
        component: () => import('@/views/KnowledgeList.vue'),
        meta: { title: '知识库管理', parent: '知识库模块' }
      },
      {
        path: 'hlk/graph',
        name: 'graph',
        component: () => import('@/views/GraphView.vue'),
        meta: { title: '知识图谱', parent: '知识库模块' }
      },
      {
        path: 'hlk/graph-screen',
        name: 'graphScreen',
        component: () => import('@/views/GraphScreen.vue'),
        meta: { title: '图谱大屏', parent: '知识库模块' }
      },
      {
        path: 'hlk/dashboard',
        name: 'dashboard',
        component: () => import('@/views/Dashboard.vue'),
        meta: { title: '分析页', parent: '知识库模块' }
      },
      {
        path: 'hlk/tag',
        name: 'tag',
        component: () => import('@/views/TagList.vue'),
        meta: { title: '知识标识管理', parent: '知识库模块' }
      },
      {
        path: 'hlk/device',
        name: 'device',
        component: () => import('@/views/DeviceList.vue'),
        meta: { title: '设备型号管理', parent: '知识库模块' }
      },
      {
        path: 'hlk/source',
        name: 'source',
        component: () => import('@/views/SourceList.vue'),
        meta: { title: '知识源管理', parent: '知识库模块' }
      },
      {
        path: 'hlk/system',
        name: 'system',
        component: () => import('@/views/System.vue'),
        meta: { title: '系统管理', parent: '系统管理', tip: '系统管理：用户 / 角色 / 参数配置', roles: ['超级管理员'] }
      },
      {
        path: 'hlk/infra',
        name: 'infra',
        component: () => import('@/views/Infra.vue'),
        meta: { title: '基础设施', parent: '基础设施', tip: '基础设施：向量库 / 模型服务状态' }
      },
      {
        path: 'hlk/report',
        name: 'report',
        component: () => import('@/views/Report.vue'),
        meta: { title: '报表管理', parent: '报表管理', tip: '报表管理：问答量 / 命中率统计' }
      },
      {
        path: 'hlk/feedback',
        name: 'feedback',
        component: () => import('@/views/FeedbackList.vue'),
        meta: { title: '反馈管理', parent: '反馈管理', tip: '反馈管理：未解决问题 / 知识库补充清单', roles: ['超级管理员', '知识库管理员'] }
      },
      {
        path: 'hlk/test',
        name: 'test',
        component: () => import('@/views/TestTools.vue'),
        meta: { title: '测试功能管理', parent: '测试功能管理', tip: '测试功能管理：检索效果测试' }
      }
    ]
  }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

// 登录守卫 + 路由角色守卫：没有令牌先到登录页；无权限页面回分析页。
router.beforeEach((to) => {
  const token = localStorage.getItem('qn_admin_token')
  if (to.path === '/login') {
    return token ? '/hlk/dashboard' : true
  }
  if (!token) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  if (!hasRouteAccess(to)) {
    return '/hlk/dashboard'
  }
  return true
})

router.afterEach((to) => {
  document.title = `${to.meta.title || ''} - 青囊智答`
})

export default router
