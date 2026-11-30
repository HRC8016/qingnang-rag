<template>
  <div class="sys-page">
    <!-- 指标条 -->
    <section class="stat-row">
      <div class="stat-card" v-for="c in cards" :key="c.key">
        <div class="stat-ico" :style="{ color: c.color, background: c.bg }">
          <el-icon><component :is="c.icon" /></el-icon>
        </div>
        <div class="stat-body">
          <div class="stat-label">{{ c.label }}</div>
          <div class="stat-value">{{ c.value }}</div>
          <div class="stat-extra">{{ c.extra }}</div>
        </div>
      </div>
    </section>

    <!-- 主卡 -->
    <section class="card">
      <el-tabs v-model="tab" class="sys-tabs">
        <!-- 账号管理 -->
        <el-tab-pane label="账号管理" name="users">
          <div class="tab-bar">
            <span class="tab-tip">后台账号与角色权限，停用后无法登录</span>
            <div class="tab-actions">
              <el-button type="primary" plain :icon="Plus" @click="openCreate">新增账号</el-button>
              <el-button :icon="Refresh" :loading="loading" @click="refreshUsers">刷新</el-button>
            </div>
          </div>

          <el-table :data="users" v-loading="loading" style="width: 100%">
            <el-table-column label="账号" width="150">
              <template #default="{ row }">
                <span class="mono">{{ row.username }}</span>
              </template>
            </el-table-column>
            <el-table-column prop="realName" label="姓名" width="130" />
            <el-table-column label="角色" width="150">
              <template #default="{ row }">
                <span :class="['role-pill', roleClass(row.role)]">{{ row.role }}</span>
              </template>
            </el-table-column>
            <el-table-column label="状态" width="100" align="center">
              <template #default="{ row }">
                <span :class="['pill', row.status === '启用' ? 'good' : 'gray']">{{ row.status }}</span>
              </template>
            </el-table-column>
            <el-table-column prop="lastLogin" label="最近登录" width="180" align="center">
              <template #default="{ row }">
                <span class="muted">{{ row.lastLogin || '从未登录' }}</span>
              </template>
            </el-table-column>
            <el-table-column prop="createdAt" label="创建时间" width="180" align="center" />
            <el-table-column label="操作" align="center">
              <template #default="{ row }">
                <a class="op edit" @click="openEdit(row)">编辑</a>
                <a class="op del" @click="removeUser(row)">删除</a>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <!-- 参数配置 -->
        <el-tab-pane label="参数配置" name="settings">
          <div class="tab-bar">
            <span class="tab-tip">检索与生成参数，保存后对后续问答生效（不会重建已有向量）</span>
            <div class="tab-actions">
              <el-button type="primary" :icon="Check" :loading="savingSetting" @click="saveAllSettings">保存设置</el-button>
            </div>
          </div>

          <div class="setting-grid">
            <div class="setting-item" v-for="s in settings" :key="s.k">
              <label class="setting-label">{{ labelOf(s.k) }}</label>
              <el-input v-model="settingForm[s.k]" :placeholder="'请输入' + labelOf(s.k)" />
              <div class="setting-remark">{{ s.remark }}</div>
            </div>
          </div>
          <div class="setting-foot">共 {{ settings.length }} 项参数 · 键名分别为 <span class="mono">chunk_size / top_n / score_threshold / temperature / chat_model / embed_model</span></div>
        </el-tab-pane>

        <!-- 同步日志 -->
        <el-tab-pane label="同步日志" name="logs">
          <div class="tab-bar">
            <span class="tab-tip">最近 {{ logs.length }} 条文档同步记录（来自 kb_sync_log）</span>
            <div class="tab-actions">
              <el-button :icon="Refresh" :loading="loadingLog" @click="loadLogs">刷新</el-button>
            </div>
          </div>

          <el-table :data="logs" v-loading="loadingLog" style="width: 100%">
            <el-table-column prop="id" label="#" width="70" align="center" />
            <el-table-column label="关联文档" min-width="220" show-overflow-tooltip>
              <template #default="{ row }">{{ row.docTitle || '—' }}</template>
            </el-table-column>
            <el-table-column prop="action" label="动作" width="130" />
            <el-table-column label="结果" width="110" align="center">
              <template #default="{ row }">
                <span :class="['pill', logClass(row.result)]">{{ resultText(row.result) }}</span>
              </template>
            </el-table-column>
            <el-table-column prop="message" label="说明" min-width="260" show-overflow-tooltip>
              <template #default="{ row }">{{ row.message || '—' }}</template>
            </el-table-column>
            <el-table-column prop="createdAt" label="时间" width="180" align="center" />
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </section>

    <!-- 新增/编辑账号 -->
    <el-dialog v-model="dialogVisible" :title="editing ? '编辑账号' : '新增账号'" width="460px">
      <el-form :model="form" label-width="90px">
        <el-form-item label="账号" required>
          <el-input v-model="form.username" :disabled="!!editing" placeholder="3-20 位字母、数字或下划线" />
        </el-form-item>
        <el-form-item label="姓名" required>
          <el-input v-model="form.realName" placeholder="真实姓名" maxlength="20" />
        </el-form-item>
        <el-form-item label="角色">
          <el-select v-model="form.role" style="width: 100%">
            <el-option label="超级管理员" value="超级管理员" />
            <el-option label="知识库管理员" value="知识库管理员" />
            <el-option label="只读用户" value="只读用户" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-radio-group v-model="form.status">
            <el-radio value="启用">启用</el-radio>
            <el-radio value="停用">停用</el-radio>
          </el-radio-group>
        </el-form-item>
        <div class="dialog-tip">新建账号初始密码统一为 123456；账号本人可在右上角头像菜单自行修改。</div>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveUser">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Refresh, Check, User, CircleCheck, FolderOpened, Document } from '@element-plus/icons-vue'
import {
  getSystemOverview, getUsers, createUser, updateUser, deleteUser,
  getSettings, saveSettings, getSyncLogs
} from '@/api/kb'

const tab = ref('users')
const loading = ref(false)
const loadingLog = ref(false)
const saving = ref(false)
const savingSetting = ref(false)

const overview = reactive({ userTotal: 0, userEnabled: 0, sourceTotal: 0, docTotal: 0, logTotal: 0, settingTotal: 0 })
const cards = ref([])
const users = ref([])
const settings = ref([])
const settingForm = reactive({})
const logs = ref([])

const dialogVisible = ref(false)
const editing = ref(null)
const form = reactive({ username: '', realName: '', role: '只读用户', status: '启用' })

const LABELS = {
  chunk_size: '分片长度（字符）',
  top_n: '检索返回条数',
  score_threshold: '相似度阈值',
  temperature: '生成温度',
  chat_model: '对话模型',
  embed_model: '向量模型'
}
function labelOf(k) { return LABELS[k] || k }
function roleClass(role) {
  if (role === '超级管理员') return 'super'
  if (role === '知识库管理员') return 'admin'
  return 'read'
}
function logClass(r) {
  if (r === '成功' || r === 'SUCCESS') return 'good'
  if (r === '失败' || r === 'FAILED') return 'bad'
  return 'gray'
}
function resultText(r) {
  if (r === 'SUCCESS') return '成功'
  if (r === 'FAILED') return '失败'
  return r || '—'
}

function refreshCards() {
  cards.value = [
    { key: 'u', label: '后台账号', value: overview.userTotal, icon: User, color: '#2f6fd6', bg: '#ecf3ff', extra: `其中 ${overview.userEnabled} 个启用` },
    { key: 'e', label: '启用账号', value: overview.userEnabled, icon: CircleCheck, color: '#2f9e44', bg: '#eaf7ee', extra: '可登录后台' },
    { key: 's', label: '知识源', value: overview.sourceTotal, icon: FolderOpened, color: '#d98600', bg: '#fdf3e3', extra: 'AnythingLLM 工作区' },
    { key: 'd', label: '台账文档', value: overview.docTotal, icon: Document, color: '#5b6b8c', bg: '#eef1f6', extra: `同步日志 ${overview.logTotal} 条` }
  ]
}

async function loadOverview() {
  try {
    const res = await getSystemOverview()
    Object.assign(overview, res || {})
  } catch { /* 保留旧值 */ }
  refreshCards()
}

async function loadUsers() {
  loading.value = true
  try {
    users.value = (await getUsers()) || []
  } catch (e) {
    ElMessage.error(e?.message || '账号加载失败')
  } finally {
    loading.value = false
  }
}
function refreshUsers() {
  loadUsers()
  loadOverview()
}
async function loadSettings() {
  try {
    settings.value = (await getSettings()) || []
    settings.value.forEach((s) => { settingForm[s.k] = s.v })
  } catch (e) {
    ElMessage.error(e?.message || '参数加载失败')
  }
}
async function loadLogs() {
  loadingLog.value = true
  try {
    logs.value = (await getSyncLogs(50)) || []
  } catch (e) {
    ElMessage.error(e?.message || '日志加载失败')
  } finally {
    loadingLog.value = false
  }
}

function openCreate() {
  editing.value = null
  Object.assign(form, { username: '', realName: '', role: '只读用户', status: '启用' })
  dialogVisible.value = true
}
function openEdit(row) {
  editing.value = row
  Object.assign(form, { username: row.username, realName: row.realName, role: row.role, status: row.status })
  dialogVisible.value = true
}
async function saveUser() {
  if (!editing.value && !/^[A-Za-z0-9_]{3,20}$/.test(form.username)) {
    return ElMessage.warning('账号需为 3-20 位字母、数字或下划线')
  }
  if (!form.realName.trim()) return ElMessage.warning('姓名不能为空')
  saving.value = true
  try {
    if (editing.value) {
      await updateUser(editing.value.id, {
        realName: form.realName, role: form.role, status: form.status
      })
      ElMessage.success('已保存')
    } else {
      await createUser({ ...form })
      ElMessage.success('账号已新增')
    }
    dialogVisible.value = false
    await Promise.all([loadUsers(), loadOverview()])
  } catch (e) {
    ElMessage.error(e?.message || '保存失败')
  } finally {
    saving.value = false
  }
}
async function removeUser(row) {
  try {
    await ElMessageBox.confirm(`确定删除账号「${row.username}」吗？`, '删除确认', {
      type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消'
    })
  } catch { return }
  try {
    await deleteUser(row.id)
    ElMessage.success('已删除')
    await Promise.all([loadUsers(), loadOverview()])
  } catch (e) {
    ElMessage.error(e?.message || '删除失败')
  }
}
async function saveAllSettings() {
  for (const s of settings.value) {
    if (!String(settingForm[s.k] || '').trim()) {
      return ElMessage.warning(`「${labelOf(s.k)}」不能为空`)
    }
  }
  savingSetting.value = true
  try {
    await saveSettings({ ...settingForm })
    ElMessage.success('参数已保存')
    await loadSettings()
  } catch (e) {
    ElMessage.error(e?.message || '保存失败')
  } finally {
    savingSetting.value = false
  }
}

onMounted(() => {
  loadOverview()
  loadUsers()
  loadSettings()
  loadLogs()
})
</script>

<style scoped>
.sys-page { display: flex; flex-direction: column; gap: 12px; }

.stat-row { display: grid; grid-template-columns: repeat(4, 1fr); gap: 12px; }
.stat-card {
  display: flex; gap: 14px; align-items: center;
  background: #fff; border: 1px solid #e9edf4; border-radius: 10px; padding: 16px 18px;
}
.stat-ico {
  width: 42px; height: 42px; border-radius: 10px;
  display: flex; align-items: center; justify-content: center;
  font-size: 20px; flex-shrink: 0;
}
.stat-label { font-size: 12.5px; color: #8a95a5; }
.stat-value { font-size: 22px; font-weight: 600; color: #1f2d3d; line-height: 30px; }
.stat-extra { font-size: 12px; color: #a3adbd; }

.card { background: #fff; border: 1px solid #e9edf4; border-radius: 10px; padding: 4px 18px 18px; }
.sys-tabs :deep(.el-tabs__header) { margin-bottom: 4px; }
.tab-bar { display: flex; justify-content: space-between; align-items: center; padding: 8px 0 14px; }
.tab-tip { font-size: 12.5px; color: #8a95a5; }
.tab-actions { display: flex; gap: 10px; }

.mono { font-family: Consolas, Menlo, monospace; font-size: 12.5px; color: #2f6fd6; }
.muted { color: #8a95a5; font-size: 12.5px; }
.op { font-size: 13px; margin: 0 7px; cursor: pointer; text-decoration: none; }
.op.edit { color: #2f6fd6; }
.op.del { color: #e04848; }
.op:hover { text-decoration: underline; }
.pill { display: inline-block; padding: 1px 8px; border-radius: 10px; font-size: 12px; line-height: 20px; }
.pill.good { color: #2f9e44; background: #eaf7ee; }
.pill.bad { color: #d64545; background: #fdecec; }
.pill.gray { color: #7c8798; background: #f0f2f6; }
.role-pill { display: inline-block; padding: 1px 8px; border-radius: 4px; font-size: 12px; line-height: 20px; }
.role-pill.super { color: #b25ddb; background: #f6ecfb; }
.role-pill.admin { color: #2f6fd6; background: #ecf3ff; }
.role-pill.read { color: #5f6b7d; background: #f1f3f7; }

.setting-grid { display: grid; grid-template-columns: repeat(3, 1fr); gap: 16px 20px; padding: 6px 2px 4px; }
.setting-item { display: flex; flex-direction: column; gap: 6px; }
.setting-label { font-size: 13px; color: #4a5568; }
.setting-remark { font-size: 12px; color: #a3adbd; }
.setting-foot { margin-top: 18px; font-size: 12px; color: #8a95a5; }
.dialog-tip { margin-left: 90px; font-size: 12px; color: #a3adbd; }
</style>
