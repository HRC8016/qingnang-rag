<template>
  <div class="src-page">
    <!-- 筛选条 -->
    <section class="filter-bar">
      <div class="filter-row">
        <span class="fl">知识源名称</span>
        <el-input v-model="keyword" placeholder="请输入知识源名称" clearable style="width: 220px" />
        <span class="fl">状态</span>
        <el-select v-model="statusFilter" placeholder="请选择状态" clearable style="width: 160px">
          <el-option label="启用" value="启用" />
          <el-option label="停用" value="停用" />
        </el-select>
        <el-button @click="reset">重置</el-button>
        <el-button type="primary" @click="doSearch">搜索</el-button>
        <div class="filter-right">
          <el-button v-if="canWrite" type="primary" plain :icon="Plus" @click="openCreate">新增知识源</el-button>
          <el-button :icon="Refresh" :loading="loading" @click="load">刷新统计</el-button>
        </div>
      </div>
    </section>

    <!-- 列表卡 -->
    <section class="card">
      <div class="card-head">
        <div class="head-left">
          <span class="head-title">知识源列表</span>
          <span class="head-sub">共 {{ filtered.length }} 个知识源 · 对应 AnythingLLM 工作区</span>
        </div>
      </div>

      <el-table :data="filtered" v-loading="loading" size="default" style="width: 100%">
        <el-table-column prop="name" label="知识源名称" min-width="180">
          <template #default="{ row }">
            <span class="src-ico">📁</span>
            <span class="src-name">{{ row.name }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="slug" label="工作区标识" min-width="190" show-overflow-tooltip>
          <template #default="{ row }">
            <span class="slug">{{ row.slug || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="台账文档" width="110" align="center">
          <template #default="{ row }">{{ row.docCount }}</template>
        </el-table-column>
        <el-table-column label="向量库文档" width="120" align="center">
          <template #default="{ row }">
            <span v-if="row.remoteCount === -1" class="pill bad">读取失败</span>
            <span v-else :class="['pill', row.remoteCount === row.docCount ? 'good' : 'wait']">
              {{ row.remoteCount }} 份
            </span>
          </template>
        </el-table-column>
        <el-table-column label="对账" width="100" align="center">
          <template #default="{ row }">
            <span v-if="row.remoteCount === -1" class="muted">—</span>
            <span v-else-if="row.remoteCount === row.docCount" class="ok-text">一致</span>
            <span v-else class="diff-text">差 {{ row.docCount - row.remoteCount }} 份</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="90" align="center">
          <template #default="{ row }">
            <span :class="['pill', row.status === '启用' ? 'good' : 'gray']">{{ row.status }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="createdAt" label="创建时间" width="190" align="center">
          <template #default="{ row }">
            <span class="time-text">{{ row.createdAt }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="180" align="center">
          <template #default="{ row }">
            <a v-if="canWrite" class="op edit" @click="openEdit(row)">编辑</a>
            <a class="op view" @click="goDocs(row)">查看文档</a>
            <a v-if="canWrite" class="op del" @click="remove(row)">删除</a>
          </template>
        </el-table-column>
      </el-table>
    </section>

    <!-- 新增 / 编辑 -->
    <el-dialog v-model="dialogVisible" :title="editing ? '编辑知识源' : '新增知识源'" width="460px">
      <el-form :model="form" label-width="108px">
        <el-form-item label="知识源名称" required>
          <el-input v-model="form.name" placeholder="例如：高血压知识库" maxlength="40" show-word-limit />
        </el-form-item>
        <el-form-item label="状态">
          <el-radio-group v-model="form.status">
            <el-radio value="启用">启用</el-radio>
            <el-radio value="停用">停用</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number v-model="form.sort" :min="1" :max="99" />
        </el-form-item>
        <div class="dialog-tip">
          新增时会在 AnythingLLM 里真实创建一个同名工作区，创建完可到「知识库管理」页上传文档。
        </div>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Refresh } from '@element-plus/icons-vue'
import { getSourceDetail, createSource, updateSource, deleteSource } from '@/api/kb'
import { canWriteKb } from '@/auth'

const canWrite = computed(() => canWriteKb())
const router = useRouter()
const list = ref([])
const loading = ref(false)
const keyword = ref('')
const statusFilter = ref('')
const appliedKeyword = ref('')
const appliedStatus = ref('')
const dialogVisible = ref(false)
const editing = ref(null)
const saving = ref(false)
const form = ref({ name: '', status: '启用', sort: 1 })

const filtered = computed(() => list.value.filter((s) => {
  const kw = appliedKeyword.value.trim()
  if (kw && !String(s.name).includes(kw)) return false
  if (appliedStatus.value && s.status !== appliedStatus.value) return false
  return true
}))

function doSearch() {
  appliedKeyword.value = keyword.value.trim()
  appliedStatus.value = statusFilter.value
  ElMessage.success(appliedKeyword.value || appliedStatus.value
    ? `已筛选，共 ${filtered.value.length} 个知识源`
    : `已显示全部 ${list.value.length} 个知识源`)
}

async function load() {
  loading.value = true
  try {
    list.value = (await getSourceDetail()) || []
  } catch (e) {
    ElMessage.error('知识源列表加载失败')
  } finally {
    loading.value = false
  }
}

function reset() {
  keyword.value = ''
  statusFilter.value = ''
  appliedKeyword.value = ''
  appliedStatus.value = ''
  ElMessage.success(`已重置，当前显示全部 ${list.value.length} 个知识源`)
}

function openCreate() {
  editing.value = null
  form.value = { name: '', status: '启用', sort: list.value.length + 1 }
  dialogVisible.value = true
}

function openEdit(row) {
  editing.value = row
  form.value = { name: row.name, status: row.status || '启用', sort: row.sort || 1 }
  dialogVisible.value = true
}

async function save() {
  if (!form.value.name.trim()) {
    ElMessage.warning('请填写知识源名称')
    return
  }
  saving.value = true
  try {
    if (editing.value) {
      await updateSource(editing.value.id, { ...form.value })
      ElMessage.success('已保存')
    } else {
      await createSource(form.value.name.trim())
      ElMessage.success('知识源已创建，AnythingLLM 工作区同步生成')
    }
    dialogVisible.value = false
    await load()
  } catch (e) {
    ElMessage.error(e?.message || '保存失败')
  } finally {
    saving.value = false
  }
}

async function remove(row) {
  try {
    await ElMessageBox.confirm(
      `确认删除「${row.name}」？将同时删除 AnythingLLM 工作区中该知识源的向量数据与台账 ${row.docCount} 条文档记录。`,
      '删除知识源',
      { type: 'warning', confirmButtonText: '确认删除', cancelButtonText: '取消' }
    )
  } catch { return }
  try {
    const res = await deleteSource(row.id)
    if (res && res.warning) ElMessage.warning(res.warning)
    else ElMessage.success('已删除')
    await load()
  } catch (e) {
    ElMessage.error(e?.message || '删除失败')
  }
}

function goDocs(row) {
  router.push({ path: '/hlk/knowledge', query: { sourceId: row.id } })
}

onMounted(load)
</script>

<style scoped>
.src-page {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.filter-bar {
  background: #fff;
  border: 1px solid #e9edf4;
  border-radius: 10px;
  padding: 16px 18px;
}
.filter-row {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}
.fl {
  font-size: 13px;
  color: #5a6572;
}
.filter-right {
  margin-left: auto;
  display: flex;
  gap: 10px;
}
.card {
  background: #fff;
  border: 1px solid #e9edf4;
  border-radius: 10px;
  padding: 6px 18px 18px;
}
.card-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 12px 0 14px;
}
.head-left {
  display: flex;
  align-items: baseline;
  gap: 10px;
}
.head-title {
  font-size: 15px;
  font-weight: 600;
  color: #1f2d3d;
}
.head-sub {
  font-size: 12px;
  color: #a3adbd;
}
.src-ico {
  margin-right: 6px;
  font-size: 14px;
}
.src-name {
  color: #2f6fd6;
  font-size: 13px;
}
.slug {
  font-family: Consolas, Menlo, monospace;
  font-size: 12px;
  color: #7c8798;
}
.time-text {
  font-size: 12px;
  color: #5a6572;
  white-space: nowrap;
}
.op {
  font-size: 13px;
  margin: 0 7px;
  cursor: pointer;
  text-decoration: none;
}
.op.edit { color: #2f6fd6; }
.op.view { color: #4a86e8; }
.op.del { color: #e04848; }
.op:hover { text-decoration: underline; }
.ok-text { color: #2f9e44; font-size: 12px; }
.diff-text { color: #d98600; font-size: 12px; }
.muted { color: #a3adbd; }
.pill {
  display: inline-block;
  padding: 1px 8px;
  border-radius: 10px;
  font-size: 12px;
  line-height: 20px;
}
.pill.good { color: #2f9e44; background: #eaf7ee; }
.pill.wait { color: #d98600; background: #fdf3e3; }
.pill.bad { color: #d64545; background: #fdecec; }
.pill.gray { color: #7c8798; background: #f0f2f6; }
.dialog-tip {
  margin-left: 108px;
  font-size: 12px;
  color: #a3adbd;
  line-height: 20px;
}
</style>
