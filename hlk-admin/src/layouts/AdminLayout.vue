<template>
  <div class="admin-shell">
    <!-- ============ 顶栏 ============ -->
    <header class="topbar">
      <div class="brand">
        <div class="brand-logo">青</div>
        <span class="brand-name">青囊智答</span>
      </div>

      <div class="topbar-tools">
        <button
          type="button"
          class="tool-btn"
          :title="sidebarCollapsed ? '展开侧边栏' : '收起侧边栏'"
          @click="toggleSidebar"
        >
          <el-icon><Expand v-if="sidebarCollapsed" /><Fold v-else /></el-icon>
        </button>
        <button
          type="button"
          class="tool-btn"
          :class="{ spinning: refreshing }"
          title="刷新当前页面"
          @click="refreshPage"
        >
          <el-icon><Refresh /></el-icon>
        </button>
        <el-breadcrumb separator="/" class="crumb">
          <el-breadcrumb-item v-if="parentTitle !== currentTitle">
            <span class="crumb-text">{{ parentTitle }}</span>
          </el-breadcrumb-item>
          <el-breadcrumb-item>
            <span class="crumb-text crumb-current">{{ currentTitle }}</span>
          </el-breadcrumb-item>
        </el-breadcrumb>
      </div>

      <div class="topbar-right">
        <button class="qa-btn" @click="openChat">
          <el-icon><Monitor /></el-icon>
          <span>知识库问答</span>
        </button>

        <div class="top-search-wrap">
          <div class="top-search" :class="{ focused: searchOpen }">
            <button type="button" class="search-btn" title="搜索功能或页面" @click="focusSearch">
              <el-icon class="search-ico"><Search /></el-icon>
            </button>
            <input
              ref="searchInput"
              v-model="searchKey"
              placeholder="搜索功能 / 页面"
              @focus="onSearchFocus"
              @input="onSearchFocus"
              @keydown.enter.prevent="onSearchEnter"
              @keydown.esc="closeSearch"
            />
            <span class="kbd">Ctrl K</span>
          </div>
          <div v-if="searchOpen && searchKey.trim()" class="search-panel">
            <button
              v-for="item in searchResults"
              :key="item.path"
              type="button"
              class="search-item"
              @mousedown.prevent="goSearch(item)"
            >
              <el-icon class="search-item-ico"><component :is="item.icon" /></el-icon>
              <span class="search-item-main">
                <span class="search-item-title">{{ item.title }}</span>
                <span v-if="item.parent" class="search-item-parent">{{ item.parent }}</span>
              </span>
              <el-icon class="search-item-arrow"><ArrowRight /></el-icon>
            </button>
            <div v-if="searchResults.length === 0" class="search-empty">
              没有匹配的功能，试试“知识库”“反馈”“报表”
            </div>
          </div>
        </div>

        <button type="button" class="tool-btn" title="系统设置" @click="openSystemSettings">
          <el-icon><Setting /></el-icon>
        </button>
        <button
          type="button"
          class="tool-btn"
          :class="{ active: darkMode }"
          :title="darkMode ? '切换为浅色模式' : '切换为深色模式'"
          @click="toggleTheme"
        >
          <el-icon><Sunny v-if="darkMode" /><Moon v-else /></el-icon>
        </button>
        <button
          type="button"
          class="tool-btn"
          :class="{ active: isFullscreen }"
          :title="isFullscreen ? '退出全屏' : '全屏显示'"
          @click="toggleFullscreen"
        >
          <el-icon><FullScreen /></el-icon>
        </button>
        <el-popover
          v-model:visible="noticeVisible"
          placement="bottom-end"
          :width="292"
          trigger="click"
          popper-class="qn-notice-popper"
          @show="loadFeedbackBadge"
        >
          <template #reference>
            <button type="button" class="tool-btn notice-btn" title="待处理反馈" @click="loadFeedbackBadge">
              <el-icon><Bell /></el-icon>
              <span v-if="feedbackPending > 0" class="notice-count">
                {{ feedbackPending > 99 ? '99+' : feedbackPending }}
              </span>
            </button>
          </template>
          <div class="notice-panel">
            <div class="notice-head">
              <span class="notice-title">待处理反馈</span>
              <span class="notice-num">{{ feedbackPending }} 条</span>
            </div>
            <div class="notice-body">
              <template v-if="role === '只读用户'">
                当前账号为只读用户，没有反馈处理权限。
              </template>
              <template v-else-if="feedbackPending > 0">
                有 {{ feedbackPending }} 条用户反馈还没有处理，建议尽快查看并标记处理结果。
              </template>
              <template v-else>
                <span class="notice-ok">✓</span> 当前没有待处理反馈，问答反馈闭环运行正常。
              </template>
            </div>
            <button
              v-if="role !== '只读用户'"
              type="button"
              class="notice-link"
              @click="openFeedback"
            >
              打开反馈管理 →
            </button>
          </div>
        </el-popover>
        <el-dropdown trigger="click" class="user-menu" @command="onUserCommand">
          <span class="user-chip">
            <div class="top-avatar">{{ avatarText }}</div>
            <span class="user-name">{{ currentUser.realName || currentUser.username || '未登录' }}</span>
            <el-icon class="user-caret"><ArrowDown /></el-icon>
          </span>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item disabled>{{ currentUser.role || '只读用户' }}</el-dropdown-item>
              <el-dropdown-item command="password" divided>修改密码</el-dropdown-item>
              <el-dropdown-item command="logout">退出登录</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </div>
    </header>

    <!-- ============ 主体 ============ -->
    <div class="shell-body">
      <!-- 侧边栏 -->
      <aside class="sidebar" :class="{ collapsed: sidebarCollapsed }">
        <nav class="menu">
          <div
            v-for="group in menus"
            :key="group.key"
          >
            <!-- 一级 -->
            <div
              class="menu-item"
              :class="{ active: isActive(group) && !group.children }"
              @click="onGroupClick(group)"
            >
              <el-icon class="menu-ico"><component :is="group.icon" /></el-icon>
              <span class="menu-label">{{ group.label }}</span>
              <el-icon
                v-if="group.children && group.children.length"
                class="menu-caret"
                :class="{ open: opened[group.key] }"
              ><ArrowDown /></el-icon>
            </div>

            <!-- 二级 -->
            <div v-if="group.children && opened[group.key]" class="submenu">
              <div
                v-for="item in group.children"
                :key="item.path"
                class="submenu-item"
                :class="{ active: route.path === item.path }"
                @click="go(item.path)"
              >
                <el-icon class="sub-ico"><Document /></el-icon>
                <span>{{ item.label }}</span>
              </div>
            </div>
          </div>
        </nav>
      </aside>

      <!-- 内容区 -->
      <main class="main-area">
        <div class="tabbar">
          <div
            v-for="tab in tabs"
            :key="tab.path"
            class="tab"
            :class="{ active: route.path === tab.path }"
            @click="go(tab.path)"
          >
            {{ tab.title }}
            <el-icon
              v-if="tabs.length > 1"
              class="tab-close"
              title="关闭页签"
              @click.stop="closeTab(tab)"
            ><Close /></el-icon>
          </div>
        </div>

        <div class="page-wrap">
          <router-view />
        </div>
      </main>
    </div>

    <el-dialog
      v-model="pwdVisible"
      title="修改密码"
      width="420px"
      :close-on-click-modal="false"
      append-to-body
    >
      <el-form :model="pwdForm" label-width="86px" @submit.prevent>
        <el-form-item label="原密码">
          <el-input
            v-model="pwdForm.oldPassword"
            type="password"
            show-password
            autocomplete="current-password"
            placeholder="请输入当前登录密码"
          />
        </el-form-item>
        <el-form-item label="新密码">
          <el-input
            v-model="pwdForm.newPassword"
            type="password"
            show-password
            autocomplete="new-password"
            placeholder="6-64 位，不能与原密码相同"
          />
        </el-form-item>
        <el-form-item label="确认新密码">
          <el-input
            v-model="pwdForm.confirmPassword"
            type="password"
            show-password
            autocomplete="new-password"
            placeholder="请再次输入新密码"
            @keyup.enter="savePassword"
          />
        </el-form-item>
      </el-form>
      <div class="pwd-tip">修改成功后，该账号所有已登录页面都会失效，需要重新登录。</div>
      <template #footer>
        <el-button @click="pwdVisible = false">取消</el-button>
        <el-button type="primary" :loading="pwdLoading" @click="savePassword">确认修改</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, computed, reactive, watch, nextTick, onMounted, onBeforeUnmount } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import http from '@/api/http'
import {
  Fold, Expand, Refresh, Search, Setting, Moon, Sunny, FullScreen, Bell,
  Monitor, ArrowDown, ArrowRight, Document, Close, HomeFilled, Files, Cpu, DataLine, Tools
} from '@element-plus/icons-vue'

const route = useRoute()
const router = useRouter()
const searchKey = ref('')
const searchInput = ref(null)
const searchOpen = ref(false)
const sidebarCollapsed = ref(localStorage.getItem('qn_admin_sidebar') === 'collapsed')
const refreshing = ref(false)
const darkMode = ref(localStorage.getItem('qn_admin_theme') === 'dark')
const isFullscreen = ref(false)
const feedbackPending = ref(0)
const noticeVisible = ref(false)

document.documentElement.classList.toggle('dark', darkMode.value)

const currentUser = computed(() => {
  try {
    return JSON.parse(localStorage.getItem('qn_admin_user') || '{}')
  } catch {
    return {}
  }
})
const avatarText = computed(() => (currentUser.value.realName || currentUser.value.username || '青').slice(0, 1))
const currentTitle = computed(() => route.meta.title || '知识库管理')
const parentTitle = computed(() => route.meta.parent || '知识库模块')

const baseTabs = [
  { title: '分析页', path: '/hlk/dashboard' },
  { title: '知识库管理', path: '/hlk/knowledge' }
]
const tabs = ref([...baseTabs])

const role = computed(() => currentUser.value.role || '只读用户')

const allMenus = [
  { key: 'overview', label: '概览', icon: HomeFilled, path: '/hlk/dashboard', children: [] },
  {
    key: 'llm',
    label: '知识库模块',
    icon: Files,
    children: [
      { label: '知识标识管理', path: '/hlk/tag' },
      { label: '设备型号管理', path: '/hlk/device' },
      { label: '知识源管理', path: '/hlk/source' },
      { label: '知识库管理', path: '/hlk/knowledge' },
      { label: '知识图谱', path: '/hlk/graph' },
      { label: '图谱大屏', path: '/hlk/graph-screen' }
    ]
  },
  { key: 'system', label: '系统管理', icon: Setting, path: '/hlk/system', children: [] },
  { key: 'infra', label: '基础设施', icon: Cpu, path: '/hlk/infra', children: [] },
  { key: 'report', label: '报表管理', icon: DataLine, path: '/hlk/report', children: [] },
  { key: 'feedback', label: '反馈管理', icon: Bell, path: '/hlk/feedback', children: [] },
  { key: 'test', label: '测试功能管理', icon: Tools, path: '/hlk/test', children: [] }
]

// 系统管理只对超级管理员显示；反馈管理只给超级管理员和知识库管理员。
// 只读用户仍可查看知识库、统计、基础设施、报表与检索测试。
const menus = computed(() => {
  if (role.value === '超级管理员') return allMenus
  return allMenus.filter((m) => {
    if (m.key === 'system') return false
    if (m.key === 'feedback') return role.value === '知识库管理员'
    return true
  })
})

// 顶栏搜索：只搜当前账号可见的功能页面，避免把无权限入口搜出来。
const searchEntries = computed(() => {
  const out = []
  menus.value.forEach((group) => {
    if (group.children && group.children.length) {
      group.children.forEach((child) => {
        out.push({
          title: child.label,
          parent: group.label,
          path: child.path,
          icon: Document,
          keywords: `${group.label} ${child.label}`
        })
      })
    } else if (group.path) {
      out.push({
        title: group.label,
        parent: '',
        path: group.path,
        icon: group.icon,
        keywords: group.label
      })
    }
  })
  return out
})

const searchResults = computed(() => {
  const key = searchKey.value.trim().toLowerCase()
  if (!key) return []
  return searchEntries.value
    .filter((item) => `${item.title} ${item.parent} ${item.keywords}`.toLowerCase().includes(key))
    .slice(0, 8)
})

const opened = ref({ llm: true })

const pwdVisible = ref(false)
const pwdLoading = ref(false)
const pwdForm = reactive({
  oldPassword: '',
  newPassword: '',
  confirmPassword: ''
})

function isActive(group) {
  if (group.children && group.children.length) {
    return group.children.some((c) => c.path === route.path)
  }
  return group.path === route.path
}

function onGroupClick(group) {
  if (group.children && group.children.length) {
    opened.value[group.key] = !opened.value[group.key]
  } else if (group.path) {
    go(group.path)
  }
}

function go(path) {
  if (route.path !== path) router.push(path)
}

function toggleSidebar() {
  sidebarCollapsed.value = !sidebarCollapsed.value
  localStorage.setItem('qn_admin_sidebar', sidebarCollapsed.value ? 'collapsed' : 'expanded')
}

function refreshPage() {
  if (refreshing.value) return
  refreshing.value = true
  // 留出一点时间让刷新图标转起来，再重新加载当前路由。
  setTimeout(() => window.location.reload(), 220)
}

function openSystemSettings() {
  if (role.value === '超级管理员') {
    go('/hlk/system')
    return
  }
  ElMessage.info('当前账号没有系统管理权限，可在右上角头像菜单修改密码')
}

function toggleTheme() {
  darkMode.value = !darkMode.value
  document.documentElement.classList.toggle('dark', darkMode.value)
  localStorage.setItem('qn_admin_theme', darkMode.value ? 'dark' : 'light')
  ElMessage.success(darkMode.value ? '已切换为深色模式' : '已切换为浅色模式')
}

async function toggleFullscreen() {
  try {
    if (document.fullscreenElement) {
      await document.exitFullscreen()
    } else {
      await document.documentElement.requestFullscreen()
    }
  } catch (err) {
    ElMessage.warning('当前浏览器不允许进入全屏：' + (err?.message || '未知原因'))
  }
}

function onFullscreenChange() {
  isFullscreen.value = Boolean(document.fullscreenElement)
}

async function loadFeedbackBadge() {
  if (role.value === '只读用户') {
    feedbackPending.value = 0
    return
  }
  try {
    const stats = await http.get('/kb/feedback/stats')
    feedbackPending.value = Number(stats?.pending || 0)
  } catch {
    // 拦截器已提示；顶栏角标保持上一次值即可
  }
}

function openFeedback() {
  if (role.value === '只读用户') {
    ElMessage.info('当前账号没有反馈处理权限')
    return
  }
  noticeVisible.value = false
  go('/hlk/feedback')
}

function focusSearch() {
  searchOpen.value = true
  nextTick(() => searchInput.value?.focus())
}

function onSearchFocus() {
  searchOpen.value = true
}

function closeSearch() {
  searchOpen.value = false
}

function onSearchEnter() {
  if (searchResults.value.length === 0) {
    ElMessage.info('没有找到匹配的功能页面')
    return
  }
  goSearch(searchResults.value[0])
}

function goSearch(item) {
  searchKey.value = ''
  searchOpen.value = false
  go(item.path)
}

function closeTab(tab) {
  if (tabs.value.length <= 1) {
    ElMessage.info('至少保留一个页签')
    return
  }
  const index = tabs.value.findIndex((t) => t.path === tab.path)
  if (index < 0) return
  const wasActive = route.path === tab.path
  tabs.value.splice(index, 1)
  if (wasActive) {
    const next = tabs.value[Math.min(index, tabs.value.length - 1)]
    go(next.path)
  }
}

function onGlobalKeydown(event) {
  if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === 'k') {
    event.preventDefault()
    focusSearch()
  }
}

watch(
  () => route.path,
  (path) => {
    if (!path.startsWith('/hlk')) return
    if (!tabs.value.some((tab) => tab.path === path)) {
      tabs.value.push({ title: route.meta.title || '页面', path })
    }
    loadFeedbackBadge()
  },
  { immediate: true }
)

onMounted(() => {
  document.addEventListener('keydown', onGlobalKeydown)
  document.addEventListener('fullscreenchange', onFullscreenChange)
  loadFeedbackBadge()
})

onBeforeUnmount(() => {
  document.removeEventListener('keydown', onGlobalKeydown)
  document.removeEventListener('fullscreenchange', onFullscreenChange)
})

function openChat() {
  // 已完成的问答前端（Python 静态服务 :3000）
  window.open('http://localhost:3000/index.html', '_blank')
}

function onUserCommand(command) {
  if (command === 'password') {
    openPasswordDialog()
  } else if (command === 'logout') {
    logout()
  }
}

function openPasswordDialog() {
  pwdForm.oldPassword = ''
  pwdForm.newPassword = ''
  pwdForm.confirmPassword = ''
  pwdVisible.value = true
}

async function savePassword() {
  if (!pwdForm.oldPassword) {
    ElMessage.warning('请输入原密码')
    return
  }
  if (pwdForm.newPassword.length < 6 || pwdForm.newPassword.length > 64) {
    ElMessage.warning('新密码长度需为 6-64 位')
    return
  }
  if (pwdForm.newPassword !== pwdForm.confirmPassword) {
    ElMessage.warning('两次输入的新密码不一致')
    return
  }
  pwdLoading.value = true
  try {
    await http.post('/auth/password', {
      oldPassword: pwdForm.oldPassword,
      newPassword: pwdForm.newPassword
    })
    pwdVisible.value = false
    localStorage.removeItem('qn_admin_token')
    localStorage.removeItem('qn_admin_user')
    ElMessage.success('密码已修改，请重新登录')
    router.push('/login')
  } catch {
    // http 拦截器已提示具体原因
  } finally {
    pwdLoading.value = false
  }
}

function logout() {
  localStorage.removeItem('qn_admin_token')
  localStorage.removeItem('qn_admin_user')
  ElMessage.success('已退出登录')
  router.push('/login')
}
</script>

<style scoped>
.admin-shell {
  display: flex;
  flex-direction: column;
  height: 100vh;
  overflow: hidden;
  background: var(--hlk-bg);
}

/* ---------------- 顶栏 ---------------- */
.topbar {
  height: 56px;
  flex-shrink: 0;
  display: flex;
  align-items: center;
  background: #0b131d;
  padding: 0 16px 0 18px;
  color: #fff;
  gap: 18px;
}

.brand {
  display: flex;
  align-items: center;
  gap: 9px;
  min-width: 190px;
}

.brand-logo {
  width: 26px;
  height: 26px;
  border-radius: 5px;
  background: linear-gradient(135deg, #1e5bd6, #123a8a);
  color: #fff;
  font-size: 12px;
  font-weight: 700;
  letter-spacing: 0.5px;
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 0 0 1px rgba(255, 255, 255, 0.12) inset;
}

.brand-name {
  font-size: 14.5px;
  font-weight: 600;
  letter-spacing: 0.3px;
  white-space: nowrap;
}

.topbar-tools {
  display: flex;
  align-items: center;
  gap: 14px;
  flex: 1;
  min-width: 0;
}

.tool-btn {
  width: 26px;
  height: 26px;
  flex-shrink: 0;
  padding: 0;
  border: none;
  border-radius: 5px;
  background: transparent;
  color: #7f8da1;
  font-size: 16px;
  line-height: 1;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  transition: color 0.2s, background 0.2s;
}
.tool-btn:hover { color: #cfe0f5; background: #16212e; }
.tool-btn.active { color: #6cb0ff; background: #16273a; }
.tool-btn.spinning .el-icon { animation: tool-spin 0.8s linear infinite; }
@keyframes tool-spin { to { transform: rotate(360deg); } }
.notice-btn { position: relative; }
.notice-count {
  position: absolute;
  top: -4px;
  right: -5px;
  min-width: 14px;
  height: 14px;
  padding: 0 3px;
  border-radius: 8px;
  background: #f56c6c;
  color: #fff;
  font-size: 9px;
  line-height: 14px;
  text-align: center;
  box-shadow: 0 0 0 1px #0b131d;
}

.crumb :deep(.el-breadcrumb__inner) { color: #8b98ab; }
.crumb :deep(.el-breadcrumb__separator) { color: #4a5666; }
.crumb-text { font-size: 13px; color: #8b98ab; }
.crumb-current { color: #e6ecf5; }

.topbar-right {
  display: flex;
  align-items: center;
  gap: 12px;
}

.qa-btn {
  display: flex;
  align-items: center;
  gap: 5px;
  height: 30px;
  padding: 0 12px;
  border: none;
  border-radius: 5px;
  background: #1677ff;
  color: #fff;
  font-size: 12.5px;
  cursor: pointer;
  white-space: nowrap;
  transition: background 0.2s;
}
.qa-btn:hover { background: #3c8bff; }
.qa-btn .el-icon { font-size: 14px; }

.top-search-wrap {
  position: relative;
}
.top-search {
  display: flex;
  align-items: center;
  gap: 6px;
  width: 200px;
  height: 30px;
  padding: 0 9px 0 6px;
  border-radius: 5px;
  background: #16212e;
  border: 1px solid #22303f;
  transition: border-color 0.18s, box-shadow 0.18s;
}
.top-search.focused {
  border-color: #2f6ea8;
  box-shadow: 0 0 0 2px rgba(22, 119, 255, 0.12);
}
.search-btn {
  width: 20px;
  height: 20px;
  padding: 0;
  border: none;
  background: transparent;
  color: #5f6d7f;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
}
.search-btn:hover { color: #9ec7f5; }
.top-search input {
  flex: 1;
  min-width: 0;
  border: none;
  outline: none;
  background: transparent;
  color: #dfe7f2;
  font-size: 12.5px;
}
.top-search input::placeholder { color: #5f6d7f; }
.search-ico { color: #5f6d7f; font-size: 13px; }
.kbd {
  font-size: 10.5px;
  color: #6c7a8c;
  border: 1px solid #2a3745;
  border-radius: 3px;
  padding: 0 4px;
  line-height: 15px;
  white-space: nowrap;
}
.search-panel {
  position: absolute;
  top: 36px;
  left: 0;
  width: 300px;
  z-index: 2600;
  padding: 6px;
  border-radius: 8px;
  background: #ffffff;
  border: 1px solid #e8edf4;
  box-shadow: 0 12px 32px rgba(15, 25, 40, 0.18);
}
.search-item {
  width: 100%;
  display: flex;
  align-items: center;
  gap: 9px;
  padding: 8px 9px;
  border: none;
  border-radius: 6px;
  background: transparent;
  color: #1f2d3d;
  text-align: left;
  cursor: pointer;
}
.search-item:hover { background: #f1f6ff; }
.search-item-ico { color: #6f84a0; font-size: 15px; flex-shrink: 0; }
.search-item-main { flex: 1; min-width: 0; display: flex; align-items: baseline; gap: 7px; }
.search-item-title { font-size: 13px; font-weight: 500; }
.search-item-parent { color: #98a4b5; font-size: 11px; }
.search-item-arrow { color: #a7b4c6; font-size: 12px; }
.search-empty {
  padding: 12px 10px 10px;
  color: #8794a5;
  font-size: 12.5px;
  line-height: 1.6;
}

.top-avatar {
  width: 28px;
  height: 28px;
  border-radius: 50%;
  background: #2a3b52;
  color: #cfe0f5;
  font-size: 11px;
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
}

.user-menu {
  display: flex;
  align-items: center;
  cursor: pointer;
  padding: 3px 5px 3px 3px;
  border-radius: 6px;
  transition: background 0.18s;
}
.user-menu:hover { background: #16212e; }
.user-chip {
  display: flex;
  align-items: center;
  gap: 6px;
  outline: none;
}
.user-name {
  max-width: 84px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 11.5px;
  color: #9aa8ba;
}
.user-menu:hover .user-name { color: #cfe0f5; }
.user-caret {
  font-size: 12px;
  color: #6c7a8c;
}
.pwd-tip {
  margin: -4px 0 4px 86px;
  color: #8a94a6;
  font-size: 12px;
  line-height: 1.6;
}

/* ---------------- 主体 ---------------- */
.shell-body {
  flex: 1;
  display: flex;
  min-height: 0;
}

.sidebar {
  width: 210px;
  flex-shrink: 0;
  background: #0b131d;
  padding: 6px 8px 20px;
  overflow-y: auto;
  transition: width 0.22s ease, padding 0.22s ease, opacity 0.18s ease;
}
.sidebar.collapsed {
  width: 0;
  padding-left: 0;
  padding-right: 0;
  overflow: hidden;
  opacity: 0.9;
}

.menu-item {
  display: flex;
  align-items: center;
  gap: 9px;
  height: 40px;
  padding: 0 10px;
  border-radius: 6px;
  color: #a9b6c7;
  font-size: 13.5px;
  cursor: pointer;
  user-select: none;
  transition: background 0.18s, color 0.18s;
}
.menu-item:hover { background: #14202d; color: #d6e2f1; }

.menu-item.active {
  background: #16273a;
  color: #ffffff;
}

.menu-ico { font-size: 15px; color: #6b7c90; }
.menu-item.active .menu-ico { color: #4b9bff; }

.menu-label { flex: 1; }

.menu-caret {
  font-size: 12px;
  color: #56657a;
  transition: transform 0.2s;
}
.menu-caret.open { transform: rotate(180deg); }

.submenu { padding: 2px 0 4px; }

.submenu-item {
  display: flex;
  align-items: center;
  gap: 8px;
  height: 36px;
  margin: 1px 0;
  padding: 0 10px 0 32px;
  border-radius: 6px;
  color: #98a6b8;
  font-size: 13px;
  cursor: pointer;
  transition: background 0.18s, color 0.18s;
  position: relative;
}
.submenu-item::before {
  content: "";
  position: absolute;
  left: 19px;
  top: 0;
  bottom: 0;
  width: 1px;
  background: #1b2634;
}
.submenu-item:hover { background: #14202d; color: #d6e2f1; }

.submenu-item.active {
  background: #16345c;
  color: #ffffff;
}
.submenu-item.active .sub-ico { color: #6cb0ff; }

.sub-ico { font-size: 13px; color: #6b7c90; }

/* ---------------- 内容区 ---------------- */
.main-area {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  background: var(--hlk-bg);
}

.tabbar {
  height: 44px;
  margin: 10px 12px 0;
  background: #fff;
  border-radius: 8px 8px 0 0;
  display: flex;
  align-items: center;
  gap: 4px;
  padding: 0 10px;
  border-bottom: 1px solid #eef0f4;
  overflow-x: auto;
  overflow-y: hidden;
}

.tab {
  display: flex;
  align-items: center;
  gap: 6px;
  height: 30px;
  padding: 0 10px 0 14px;
  border-radius: 6px;
  font-size: 13px;
  color: #6b7686;
  cursor: pointer;
  flex-shrink: 0;
  transition: background 0.18s, color 0.18s;
}
.tab:hover { background: #f4f7fb; }
.tab.active {
  background: #eaf2ff;
  color: var(--hlk-primary);
  font-weight: 500;
}
.tab-close {
  font-size: 12px;
  opacity: 0.22;
  border-radius: 50%;
  padding: 2px;
  transition: opacity 0.18s, background 0.18s;
}
.tab:hover .tab-close, .tab.active .tab-close { opacity: 0.75; }
.tab-close:hover { background: rgba(255, 255, 255, 0.7); opacity: 1; }

.page-wrap {
  flex: 1;
  min-height: 0;
  padding: 0 12px 12px;
  overflow: auto;
  background: #f5f6f8;
  margin: 0 12px 12px;
  border-radius: 0 0 8px 8px;
}
</style>
