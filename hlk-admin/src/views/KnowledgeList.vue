<template>
  <div class="kb-page">
    <!-- ============ 左侧：知识源 ============ -->
    <aside class="kb-side">
      <el-button type="primary" class="all-btn" @click="selectSource(null)">全部文档</el-button>

      <el-input
        v-model="sourceKey"
        placeholder="搜索知识源"
        :prefix-icon="Search"
        class="source-search"
      />

      <div class="source-tree">
        <div
          v-for="s in filteredSources"
          :key="s.id"
          class="tree-node"
          :class="{ on: activeSource === s.id }"
          @click="selectSource(s.id)"
        >
          <el-icon class="node-caret"><CaretRight /></el-icon>
          <el-icon class="node-folder"><Folder /></el-icon>
          <span class="node-name">{{ s.name }}</span>
          <span class="node-count">{{ s.docCount }}</span>
        </div>
      </div>
    </aside>

    <!-- ============ 右侧：筛选 + 表格 ============ -->
    <section class="kb-main">
      <!-- 筛选 -->
      <el-card class="filter-card" shadow="never">
        <div v-show="!collapsed">
          <div class="filter-row">
            <div class="f-item">
              <span class="f-label">文档名称</span>
              <el-input ref="nameInput" v-model="query.name" placeholder="请输入文档名称" clearable class="f-input" />
            </div>
            <div class="f-item">
              <span class="f-label">文档状态</span>
              <el-select v-model="query.docStatus" placeholder="请选择文档状态" clearable class="f-input">
                <el-option v-for="o in docStatusOptions" :key="o" :label="o" :value="o" />
              </el-select>
            </div>
            <div class="f-item">
              <span class="f-label">索引状态</span>
              <el-select v-model="query.indexStatus" placeholder="请选择索引状态" clearable class="f-input">
                <el-option v-for="o in indexStatusOptions" :key="o" :label="o" :value="o" />
              </el-select>
            </div>
          </div>

          <div class="filter-row">
            <div class="f-item">
              <span class="f-label">创建时间</span>
              <el-date-picker
                v-model="query.dateRange"
                type="daterange"
                range-separator="→"
                start-placeholder="开始时间"
                end-placeholder="结束时间"
                class="f-date"
              />
            </div>
            <div class="f-actions">
              <el-button @click="resetQuery">重置</el-button>
              <el-button type="primary" @click="doSearch">搜索</el-button>
              <el-button type="primary" plain @click="onExport">导出 Excel</el-button>
              <el-button link type="primary" class="collapse-btn" @click="collapsed = true">
                收起<el-icon class="ml2"><ArrowUp /></el-icon>
              </el-button>
            </div>
          </div>
        </div>

        <div v-show="collapsed" class="collapsed-bar">
          <div class="collapsed-info">
            <span class="collapsed-title">筛选条件已收起</span>
            <span class="collapsed-sub">{{ collapsedSummary }}</span>
          </div>
          <el-button link type="primary" @click="collapsed = false">
            展开筛选<el-icon class="ml2"><ArrowDown /></el-icon>
          </el-button>
        </div>
      </el-card>

      <!-- 表格 -->
      <el-card class="table-card" shadow="never">
        <div class="table-head">
          <div class="th-left">文档列表 - {{ activeSourceName }}</div>

          <div class="th-right">
            <el-button v-if="canWrite" size="small" :icon="Plus" @click="onAdd">新增文档</el-button>
            <el-button v-if="canWrite" size="small" :disabled="selection.length !== 1" @click="onEdit(selection[0])">编辑</el-button>
            <el-button v-if="canWrite" size="small" type="primary" @click="onInitSync">
              <el-icon><Refresh /></el-icon> 初始化同步知识库
            </el-button>
            <el-button v-if="canWrite" size="small" :disabled="!selection.length" @click="onBatchSync">批量同步</el-button>
            <el-button v-if="canWrite" size="small" :disabled="!selection.length" @click="onBatchDelete">批量删除</el-button>

            <div class="head-icons">
              <button type="button" class="head-icon-btn" title="聚焦文档名称搜索" @click="focusDocName">
                <el-icon><Search /></el-icon>
              </button>
              <button type="button" class="head-icon-btn" title="刷新文档列表" @click="refreshList">
                <el-icon><RefreshRight /></el-icon>
              </button>
              <button
                type="button"
                class="head-icon-btn"
                :class="{ active: denseTable }"
                :title="denseTable ? '切换为标准表格' : '切换为紧凑表格'"
                @click="toggleDensity"
              >
                <el-icon><Grid /></el-icon>
              </button>
              <el-popover placement="bottom-end" :width="194" trigger="click">
                <template #reference>
                  <button type="button" class="head-icon-btn" title="设置显示列">
                    <el-icon><Operation /></el-icon>
                  </button>
                </template>
                <div class="col-setting">
                  <div class="col-setting-title">表格显示列</div>
                  <el-checkbox v-model="colVisible.fileType">类型</el-checkbox>
                  <el-checkbox v-model="colVisible.sizeKb">大小</el-checkbox>
                  <el-checkbox v-model="colVisible.docStatus">文档状态</el-checkbox>
                  <el-checkbox v-model="colVisible.indexStatus">索引状态</el-checkbox>
                  <el-checkbox v-model="colVisible.lastSyncAt">最近同步时间</el-checkbox>
                  <div class="col-setting-tip">「文档名称」「操作」列固定显示</div>
                </div>
              </el-popover>
            </div>
          </div>
        </div>

        <el-table
          v-loading="loading"
          :data="rows"
          class="doc-table"
          :class="{ dense: denseTable }"
          :size="denseTable ? 'small' : 'default'"
          @selection-change="onSelectionChange"
          :header-cell-style="{ background: '#fafbfc' }"
        >
          <el-table-column v-if="canWrite" type="selection" width="40" align="center" />

          <el-table-column prop="title" label="文档名称" min-width="220" show-overflow-tooltip>
            <template #default="{ row }">
              <span class="doc-name">{{ row.title }}</span>
            </template>
          </el-table-column>

          <el-table-column v-if="colVisible.fileType" prop="fileType" label="类型" width="64" align="center" />
          <el-table-column v-if="colVisible.sizeKb" prop="sizeKb" label="大小(KB)" width="88" align="right">
            <template #default="{ row }">
              <span class="mono">{{ row.sizeKb ? Number(row.sizeKb).toFixed(2) + ' KB' : '—' }}</span>
            </template>
          </el-table-column>

          <el-table-column v-if="colVisible.docStatus" label="文档状态" width="96" align="center">
            <template #default="{ row }">
              <span class="tag" :class="statusClass(row.docStatus)">{{ row.docStatus }}</span>
            </template>
          </el-table-column>

          <el-table-column v-if="colVisible.indexStatus" label="索引状态" width="90" align="center">
            <template #default="{ row }">
              <span class="tag" :class="row.indexStatus === '已索引' ? 'tag-success' : 'tag-info'">
                {{ row.indexStatus }}
              </span>
            </template>
          </el-table-column>

          <el-table-column v-if="colVisible.lastSyncAt" prop="lastSyncAt" label="最近同步时间" width="156" align="center">
            <template #default="{ row }">
              <span class="nowrap">{{ row.lastSyncAt || '—' }}</span>
            </template>
          </el-table-column>

          <el-table-column label="操作" width="226" align="center">
            <template #default="{ row }">
              <div class="ops">
                <span v-if="canWrite" class="op" @click="onSync(row)">同步</span>
                <span v-if="canWrite" class="op" @click="onEdit(row)">编辑</span>
                <span v-if="canWrite" class="op op-danger" @click="onDelete(row)">删除</span>
                <span class="op op-graph" @click="onGraph(row)">图谱</span>
                <span class="op" @click="onMore(row)">更多</span>
              </div>
            </template>
          </el-table-column>

          <template #empty>
            <div class="empty-tip">{{ canWrite ? '暂无文档，点击右上角「新增文档」上传' : '暂无文档' }}</div>
          </template>
        </el-table>

        <div class="table-foot">
          <div class="foot-left">
            <span class="total-txt">共 {{ total }} 条记录</span>
            <el-select v-model="pageSize" class="size-select" size="small" @change="onSizeChange">
              <el-option :value="10" label="10条/页" />
              <el-option :value="20" label="20条/页" />
              <el-option :value="50" label="50条/页" />
              <el-option :value="100" label="100条/页" />
            </el-select>
          </div>

          <el-pagination
            v-model:current-page="page"
            :page-size="pageSize"
            :total="total"
            layout="prev, pager, next, jumper"
            :pager-count="5"
            background
            small
            @current-change="loadDocuments"
          />
        </div>
      </el-card>
    </section>

    <!-- ============ 初始化同步弹窗 ============ -->
    <el-dialog
      v-model="syncVisible"
      title="初始化同步知识库"
      width="560px"
      :close-on-click-modal="false"
      @close="closeSync"
    >
      <div class="sync-head">
        <span class="sync-status">
          {{ syncState.running ? ('正在同步：' + (syncState.current || '准备中…')) : '同步已完成' }}
        </span>
        <span class="sync-percent">{{ syncState.percent }}%</span>
      </div>
      <el-progress
        :percentage="syncState.percent"
        :stroke-width="10"
        :status="syncState.running ? '' : 'success'"
      />

      <div class="sync-stats">
        <div class="sync-stat"><div class="n">{{ syncState.indexed }}</div><div class="t">索引 / 对账</div></div>
        <div class="sync-stat"><div class="n">{{ syncState.added }}</div><div class="t">新增台账</div></div>
        <div class="sync-stat"><div class="n fail">{{ syncState.failed }}</div><div class="t">失败知识源</div></div>
      </div>

      <div class="sync-log">
        <div v-for="(m, i) in syncState.messages" :key="i" class="log-line">{{ m }}</div>
        <div v-if="!syncState.messages.length" class="log-empty">等待任务开始…</div>
      </div>

      <template #footer>
        <el-button @click="closeSync">关闭</el-button>
      </template>
    </el-dialog>

    <!-- ============ 新增文档弹窗 ============ -->
    <el-dialog
      v-model="uploadVisible"
      title="新增文档"
      width="520px"
      :close-on-click-modal="false"
    >
      <el-form label-width="76px">
        <el-form-item label="知识源" required>
          <el-select v-model="uploadSourceId" placeholder="请选择知识源" style="width: 100%">
            <el-option v-for="s in sources" :key="s.id" :label="s.name" :value="s.id" />
          </el-select>
        </el-form-item>

        <el-form-item label="文档">
          <el-upload
            v-model:file-list="uploadFileList"
            drag
            :auto-upload="false"
            :limit="1"
            :on-change="onFileChange"
            :on-remove="onFileRemove"
            accept=".txt,.md,.csv,.docx,.pdf,.xlsx"
            style="width: 100%"
          >
            <el-icon class="upload-ico"><UploadFilled /></el-icon>
            <div class="upload-text">点击上传或拖放文件</div>
            <div class="upload-tip">支持 txt / md / csv / docx / pdf，单文件 ≤ 50MB</div>
          </el-upload>
        </el-form-item>
      </el-form>

      <div class="upload-note">
        上传后会自动嵌入到所选知识库，立即可在「知识库问答」中检索到。
      </div>

      <template #footer>
        <el-button @click="uploadVisible = false">取消</el-button>
        <el-button type="primary" :loading="uploading" @click="doUpload">
          确定上传
        </el-button>
      </template>
    </el-dialog>

    <!-- ============ 编辑文档弹窗 ============ -->
    <el-dialog v-model="editVisible" title="编辑文档" width="480px" :close-on-click-modal="false">
      <el-form label-width="84px">
        <el-form-item label="文档名称">
          <el-input v-model="editForm.title" maxlength="120" show-word-limit />
        </el-form-item>
        <el-form-item label="文档类型">
          <el-input v-model="editForm.fileType" />
        </el-form-item>
        <el-form-item label="所属知识源">
          <el-input :model-value="editForm.sourceName" disabled />
        </el-form-item>
      </el-form>
      <div class="upload-note">
        仅修改后台台账里的显示名称，AnythingLLM 中已入库文档的原始标题保持不变。
      </div>
      <template #footer>
        <el-button @click="editVisible = false">取消</el-button>
        <el-button type="primary" :loading="editSaving" @click="doEdit">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, computed, watch, onMounted, nextTick } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  Search, Plus, Refresh, CaretRight, Folder, ArrowUp, ArrowDown, RefreshRight, Grid, Operation, UploadFilled
} from '@element-plus/icons-vue'
import {
  getSources, getDocuments, syncDoc, batchSync, delDoc, batchDelete, uploadDoc,
  startInitSync, getInitSyncStatus, exportDocumentsLocal, revealExportFile, updateDocument
} from '@/api/kb'
import { canWriteKb } from '@/auth'

const canWrite = computed(() => canWriteKb())

const docStatusOptions = ['同步成功', '同步中', '同步失败', '待同步']
const indexStatusOptions = ['已索引', '未索引']

/* ---------- 知识源（真实接口） ---------- */
const sources = ref([])
const sourceKey = ref('')
const activeSource = ref(null)
const nameInput = ref(null)

const filteredSources = computed(() =>
  sources.value.filter((s) => s.name.includes(sourceKey.value.trim()))
)
const activeSourceName = computed(() => {
  if (!activeSource.value) return '全部知识源'
  const s = sources.value.find((x) => x.id === activeSource.value)
  return s ? s.name : '全部知识源'
})

async function loadSources() {
  try {
    sources.value = await getSources()
  } catch (e) {
    /* 错误已在拦截器提示 */
  }
}

function selectSource(id) {
  activeSource.value = id
  page.value = 1
  loadDocuments()
}

/* ---------- 筛选 ---------- */
const collapsed = ref(false)
const denseTable = ref(false)
const colVisible = ref({
  fileType: true,
  sizeKb: true,
  docStatus: true,
  indexStatus: true,
  lastSyncAt: true
})
const query = ref({ name: '', docStatus: '', indexStatus: '', dateRange: null })
const applied = ref({ name: '', docStatus: '', indexStatus: '' })

// 表头右侧四个快捷入口：聚焦搜索、刷新、表格密度、显示列。
function focusDocName() {
  collapsed.value = false
  nextTick(() => nameInput.value?.focus())
  ElMessage.info('已展开筛选，请输入文档名称后点击「搜索」')
}

function refreshList() {
  loadSources()
  loadDocuments()
  ElMessage.success('文档列表已刷新')
}

function toggleDensity() {
  denseTable.value = !denseTable.value
  ElMessage.success(denseTable.value ? '已切换为紧凑表格' : '已切换为标准表格')
}

const collapsedSummary = computed(() => {
  const parts = []
  if (activeSource.value) parts.push('知识源：' + activeSourceName.value)
  if (applied.value.name) parts.push('名称：' + applied.value.name)
  if (applied.value.docStatus) parts.push('文档：' + applied.value.docStatus)
  if (applied.value.indexStatus) parts.push('索引：' + applied.value.indexStatus)
  return parts.length ? parts.join(' · ') : '当前显示全部文档'
})

function doSearch() {
  applied.value = {
    name: query.value.name.trim(),
    docStatus: query.value.docStatus,
    indexStatus: query.value.indexStatus
  }
  page.value = 1
  loadDocuments()
}

function resetQuery() {
  query.value = { name: '', docStatus: '', indexStatus: '', dateRange: null }
  applied.value = { name: '', docStatus: '', indexStatus: '' }
  activeSource.value = null
  page.value = 1
  loadDocuments()
}

watch(collapsed, (v) => { if (v) doSearch() })

/* ---------- 文档列表（真实接口，服务端分页） ---------- */
const rows = ref([])
const total = ref(0)
const page = ref(1)
const pageSize = ref(20)
const loading = ref(false)

async function loadDocuments() {
  loading.value = true
  try {
    const res = await getDocuments({
      name: applied.value.name || undefined,
      docStatus: applied.value.docStatus || undefined,
      indexStatus: applied.value.indexStatus || undefined,
      sourceId: activeSource.value || undefined,
      page: page.value,
      size: pageSize.value
    })
    rows.value = res.rows || []
    total.value = res.total || 0
  } catch (e) {
    rows.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

function onSizeChange() {
  page.value = 1
  loadDocuments()
}

/* ---------- 选择 ---------- */
const selection = ref([])
function onSelectionChange(sel) { selection.value = sel }

/* ---------- 初始化同步 ---------- */
const syncVisible = ref(false)
const syncing = ref(false)
const syncState = ref({ running: false, percent: 0, current: '', indexed: 0, added: 0, failed: 0, messages: [] })

/* ---------- 上传弹窗 ---------- */
const uploadVisible = ref(false)
const uploading = ref(false)
const uploadSourceId = ref(null)
const uploadFile = ref(null)
const uploadFileList = ref([])

function onFileChange(file) { uploadFile.value = file.raw }
function onFileRemove() { uploadFile.value = null }

async function doUpload() {
  if (!uploadSourceId.value) {
    ElMessage.warning('请选择要入库的知识源')
    return
  }
  if (!uploadFile.value) {
    ElMessage.warning('请选择要上传的文档')
    return
  }
  uploading.value = true
  try {
    const fd = new FormData()
    fd.append('file', uploadFile.value)
    fd.append('sourceId', uploadSourceId.value)
    await uploadDoc(fd)
    ElMessage.success('上传并同步成功，已生成向量索引')
    uploadVisible.value = false
    uploadFileList.value = []
    uploadFile.value = null
    page.value = 1
    await loadDocuments()
    await loadSources()
  } catch (e) {
    /* 已提示 */
  } finally {
    uploading.value = false
  }
}

/* ---------- 操作（真实接口） ---------- */
function statusClass(s) {
  if (s === '同步成功') return 'tag-success'
  if (s === '同步失败') return 'tag-danger'
  if (s === '待同步') return 'tag-warning'
  return 'tag-info'
}

async function onSync(row) {
  try {
    await syncDoc(row.id)
    ElMessage.success(`同步成功：${row.title}`)
    await loadDocuments()
  } catch (e) { /* 已提示 */ }
}

async function onBatchSync() {
  try {
    const res = await batchSync(selection.value.map((r) => r.id))
    ElMessage.success(`已批量同步 ${res.count} 个文档`)
    await loadDocuments()
    await loadSources()
  } catch (e) { /* 已提示 */ }
}

async function onDelete(row) {
  try {
    await ElMessageBox.confirm(`确认删除「${row.title}」？`, '删除文档', { type: 'warning' })
    await delDoc(row.id)
    ElMessage.success('已删除')
    if (rows.value.length === 1 && page.value > 1) page.value -= 1
    await loadDocuments()
    await loadSources()
  } catch (e) { /* 取消或已提示 */ }
}

async function onBatchDelete() {
  try {
    await ElMessageBox.confirm(
      `确认删除选中的 ${selection.value.length} 个文档？`, '批量删除', { type: 'warning' })
    const res = await batchDelete(selection.value.map((r) => r.id))
    ElMessage.success(`已删除 ${res.count} 个文档`)
    page.value = 1
    await loadDocuments()
    await loadSources()
  } catch (e) { /* 取消或已提示 */ }
}

function onAdd() {
  uploadSourceId.value = activeSource.value || null
  uploadFileList.value = []
  uploadFile.value = null
  uploadVisible.value = true
}
function onInitSync() {
  syncVisible.value = true
  syncing.value = true
  syncState.value = {
    running: true, percent: 0, current: '', indexed: 0, added: 0, failed: 0, messages: []
  }
  startInitSync()
    .then(() => pollSync())
    .catch(() => { syncing.value = false })
}

let syncTimer = null
function pollSync() {
  clearTimeout(syncTimer)
  syncTimer = setTimeout(async () => {
    try {
      const s = await getInitSyncStatus()
      syncState.value = s
      if (s.running) {
        pollSync()
      } else {
        syncing.value = false
        ElMessage.success(
          `同步完成：索引/对账 ${s.indexed} 份，新增台账 ${s.added} 条`
        )
        await loadDocuments()
        await loadSources()
      }
    } catch (e) {
      syncing.value = false
    }
  }, 900)
}

function closeSync() {
  clearTimeout(syncTimer)
  syncVisible.value = false
}

const exporting = ref(false)

const editVisible = ref(false)
const editSaving = ref(false)
const editForm = ref({ id: null, title: '', fileType: 'txt', sourceName: '' })

function onExport() {
  const params = { fileBase: '知识库文档列表' }
  if (applied.value.name) params.name = applied.value.name
  if (applied.value.docStatus) params.docStatus = applied.value.docStatus
  if (applied.value.indexStatus) params.indexStatus = applied.value.indexStatus
  if (activeSource.value) params.sourceId = activeSource.value

  exporting.value = true
  exportDocumentsLocal(params)
    .then((res) => {
      ElMessageBox.alert(
        `<div style="font-size:13px;line-height:1.7">已生成 <b>${res.rows}</b> 行数据，文件保存到：<br><span style="color:#2f6fd6;word-break:break-all">${res.path}</span></div>`,
        '导出成功',
        {
          dangerouslyUseHTMLString: true,
          confirmButtonText: '打开所在文件夹',
          showCancelButton: true,
          cancelButtonText: '知道了'
        }
      ).then(() => {
        revealExportFile(res.path).catch(() => {})
      }).catch(() => {})
    })
    .catch((e) => ElMessage.error('导出失败：' + (e?.message || '未知错误')))
    .finally(() => { exporting.value = false })
}
function onEdit(row) {
  Object.assign(editForm.value, {
    id: row.id,
    title: row.title,
    fileType: row.fileType || 'txt',
    sourceName: row.sourceName || ''
  })
  editVisible.value = true
}

async function doEdit() {
  if (!editForm.value.title.trim()) { ElMessage.warning('文档名称不能为空'); return }
  editSaving.value = true
  try {
    const res = await updateDocument(editForm.value.id, {
      title: editForm.value.title.trim(),
      fileType: editForm.value.fileType
    })
    if (res && res.success === false) { ElMessage.warning(res.message || '保存失败'); return }
    ElMessage.success('已保存')
    editVisible.value = false
    await loadDocuments()
  } catch (e) {
    ElMessage.error('保存失败：' + (e?.message || '未知错误'))
  } finally { editSaving.value = false }
}

const router = useRouter()

function onMore(row) {
  ElMessageBox.alert(
    `<div style="font-size:13px;line-height:1.8">
      文档：${row.title}<br>
      知识源：${row.sourceName || '-'}<br>
      类型 / 大小：${row.fileType || '-'} / ${row.sizeKb || 0} KB<br>
      状态：${row.docStatus || '-'} · ${row.indexStatus || '-'}<br>
      最近同步：${row.lastSyncAt || '-'}
    </div>`,
    '文档详情',
    { dangerouslyUseHTMLString: true, confirmButtonText: '知道了' }
  ).catch(() => {})
}

/** 打开该文档的知识图谱（图谱页按文档标题过滤） */
function onGraph(row) {
  router.push(`/hlk/graph?doc=${encodeURIComponent(row.title || '')}`)
}

/* ---------- 初始化 ---------- */
onMounted(async () => {
  await loadSources()
  await loadDocuments()
})
</script>

<style scoped>
.kb-page {
  display: flex;
  gap: 0;
  height: 100%;
  padding: 12px 0 0;
}

/* ---------------- 左侧知识源 ---------------- */
.kb-side {
  width: 208px;
  flex-shrink: 0;
  padding: 12px;
  margin-right: 12px;
  overflow-y: auto;
  background: #fff;
  border-radius: 8px;
  border: 1px solid #eef0f4;
}

.all-btn {
  width: 100%;
  height: 34px;
  font-size: 13.5px;
  border-radius: 5px;
}

.source-search {
  margin-top: 12px;
}

.source-search :deep(.el-input__wrapper) {
  background: #f5f7fa;
  box-shadow: none;
  border: 1px solid #e8ecf2;
  border-radius: 5px;
}

.source-tree {
  margin-top: 8px;
}

.tree-node {
  display: flex;
  align-items: center;
  gap: 6px;
  height: 34px;
  padding: 0 8px;
  border-radius: 5px;
  cursor: pointer;
  color: #3d4655;
  font-size: 13px;
  transition: background 0.18s, color 0.18s;
}
.tree-node:hover { background: #f5f8fd; }
.tree-node.on { background: #eaf2ff; color: #1677ff; }

.node-caret { font-size: 10px; color: #b6bfcc; }
.tree-node.on .node-caret { color: #1677ff; }
.node-folder { font-size: 14px; color: #6b7686; }
.tree-node.on .node-folder { color: #1677ff; }
.node-name { flex: 1; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.node-count { font-size: 11.5px; color: #9aa4b2; }

/* ---------------- 右侧主区 ---------------- */
.kb-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding-bottom: 14px;
}

.filter-card { padding: 2px; }
.filter-card :deep(.el-card__body) { padding: 14px 16px; }

.filter-row {
  display: flex;
  align-items: center;
  gap: 26px;
  flex-wrap: wrap;
}
.filter-row + .filter-row { margin-top: 14px; }

.f-item { display: flex; align-items: center; gap: 10px; }
.f-label { font-size: 13px; color: #5c6675; white-space: nowrap; }

.f-input { width: 196px; }
.f-date { width: 268px; }

.f-actions {
  margin-left: auto;
  display: flex;
  align-items: center;
  gap: 10px;
}
.collapse-btn { color: #1677ff; }
.ml2 { margin-left: 3px; font-size: 12px; }

.collapsed-bar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 16px;
  min-height: 24px;
}
.collapsed-info {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}
.collapsed-title { font-size: 13px; font-weight: 600; color: #1f2329; white-space: nowrap; }
.collapsed-sub {
  font-size: 12.5px;
  color: #8a93a0;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

/* ---------------- 表格卡 ---------------- */
.table-card { flex: 1; min-height: 0; padding: 0; }
.table-card :deep(.el-card__body) {
  padding: 0;
  height: 100%;
  display: flex;
  flex-direction: column;
}

.table-head {
  display: flex;
  align-items: center;
  padding: 13px 16px;
  border-bottom: 1px solid #f0f2f6;
}
.th-left { font-size: 13.5px; font-weight: 600; color: #1f2329; }
.th-right {
  margin-left: auto;
  display: flex;
  align-items: center;
  gap: 8px;
}

.head-icons {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-left: 6px;
  padding-left: 12px;
  border-left: 1px solid #eef0f4;
  color: #8a93a0;
}
.head-icon-btn {
  width: 24px;
  height: 24px;
  padding: 0;
  border: none;
  border-radius: 4px;
  background: transparent;
  color: #8a93a0;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  transition: color 0.18s, background 0.18s;
}
.head-icon-btn:hover, .head-icon-btn.active { color: #1677ff; background: #f1f6ff; }
.head-icon-btn .el-icon { font-size: 15px; }
.col-setting { display: flex; flex-direction: column; gap: 7px; padding: 3px 2px; }
.col-setting-title { font-size: 13px; font-weight: 600; color: #1f2d3d; margin-bottom: 2px; }
.col-setting :deep(.el-checkbox) { height: 22px; margin-right: 0; }
.col-setting-tip { margin-top: 3px; padding-top: 7px; border-top: 1px solid #f0f2f6; font-size: 11px; color: #98a2b3; }

.doc-table.dense :deep(td.el-table__cell) { padding: 2px 0; }
.doc-table.dense :deep(th.el-table__cell) { padding: 4px 0; }

.doc-table { flex: 1; min-height: 0; font-size: 12.5px; }
.doc-table :deep(.el-table__inner-wrapper) { height: 100%; }
.doc-table :deep(td.el-table__cell) { padding: 6px 0; font-size: 12.5px; }
.doc-table :deep(th.el-table__cell) { padding: 8px 0; }

.nowrap { white-space: nowrap; font-size: 12px; color: #5c6675; }

.doc-name { color: #1f2329; }

.mono { font-family: Consolas, "Courier New", monospace; font-size: 12.5px; color: #4b5563; }

.tag {
  display: inline-block;
  padding: 1px 8px;
  border-radius: 3px;
  font-size: 12px;
  line-height: 19px;
}
.tag-success { background: #e7f6ee; color: #18a058; }
.tag-danger { background: #fdecec; color: #f56c6c; }
.tag-warning { background: #fdf3e3; color: #d99119; }
.tag-info { background: #f0f2f5; color: #8a93a0; }

.ops {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 10px;
  font-size: 12.5px;
}
.op { color: #1677ff; cursor: pointer; white-space: nowrap; }
.op:hover { text-decoration: underline; }
.op-danger { color: #f56c6c; }
.op-graph { color: #13a8a8; }

.empty-tip { color: #9aa4b2; font-size: 13px; padding: 26px 0; }

/* ---------------- 表格脚 ---------------- */
.table-foot {
  display: flex;
  align-items: center;
  padding: 10px 16px;
  border-top: 1px solid #f0f2f6;
}
.foot-left { display: flex; align-items: center; gap: 10px; }
.total-txt { font-size: 12.5px; color: #5c6675; }
.size-select { width: 100px; }

.table-foot :deep(.el-pagination) {
  margin-left: auto;
}
/* ---------- 上传弹窗 ---------- */
.upload-ico {
  font-size: 34px;
  color: #a8b3c5;
  margin-bottom: 6px;
}
.upload-text {
  font-size: 13px;
  color: #4a5568;
}
.upload-tip {
  font-size: 12px;
  color: #98a2b3;
  margin-top: 4px;
}
.upload-note {
  font-size: 12px;
  color: #98a2b3;
  line-height: 20px;
  padding-left: 6px;
}

/* ---------- 导出按钮（原生链接，确保点击必定下载） ---------- */
.btn-export {
  display: inline-flex;
  align-items: center;
  height: 24px;
  padding: 0 11px;
  margin-left: 8px;
  font-size: 12px;
  color: #2f6fd6;
  background: #ecf3ff;
  border: 1px solid #b6d1f7;
  border-radius: 4px;
  text-decoration: none;
  white-space: nowrap;
  cursor: pointer;
  font-family: inherit;
}
.btn-export:hover {
  background: #dfeaff;
}
.btn-export:disabled {
  opacity: 0.7;
  cursor: not-allowed;
}

/* ---------- 初始化同步弹窗 ---------- */
.sync-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 8px;
}
.sync-status {
  font-size: 13px;
  color: #4a5568;
}
.sync-percent {
  font-size: 13px;
  color: #2f6fd6;
  font-weight: 600;
}
.sync-stats {
  display: flex;
  gap: 10px;
  margin: 16px 0 12px;
}
.sync-stat {
  flex: 1;
  text-align: center;
  background: #f7f8fa;
  border-radius: 6px;
  padding: 10px 0;
}
.sync-stat .n {
  font-size: 20px;
  font-weight: 600;
  color: #1f2d3d;
  line-height: 26px;
}
.sync-stat .n.fail {
  color: #e6a23c;
}
.sync-stat .t {
  font-size: 12px;
  color: #8a95a5;
}
.sync-log {
  height: 168px;
  overflow-y: auto;
  background: #fafbfc;
  border: 1px solid #ebeef5;
  border-radius: 6px;
  padding: 10px 12px;
  font-size: 12px;
  line-height: 22px;
  color: #5a6572;
}
.log-line {
  white-space: pre-wrap;
  word-break: break-all;
}
.log-empty {
  color: #a8b3c5;
}
</style>
