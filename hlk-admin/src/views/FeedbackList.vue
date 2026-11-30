<template>
  <div class="feedback-page">
    <section class="hero">
      <div>
        <div class="hero-badge"><el-icon><Bell /></el-icon> 反馈管理</div>
        <div class="hero-title">问答反馈与知识库补充清单</div>
        <div class="hero-desc">汇总问答页的「有帮助 / 未解决」反馈。未解决且未处理的问题，可以直接整理进下一轮知识库补充文档。</div>
      </div>
      <div class="hero-right">
        <el-button :icon="Refresh" :loading="loading" @click="loadAll">刷新反馈</el-button>
      </div>
    </section>

    <section class="stat-row">
      <div class="stat-card" v-for="c in cards" :key="c.key">
        <div class="stat-label">{{ c.label }}</div>
        <div class="stat-value">{{ c.value }}<span class="stat-unit">{{ c.unit }}</span></div>
        <div class="stat-extra">{{ c.extra }}</div>
      </div>
    </section>

    <section class="card">
      <div class="filter-row">
        <el-select v-model="filters.rating" placeholder="全部反馈类型" clearable style="width: 170px" @change="loadList">
          <el-option label="有帮助" value="helpful" />
          <el-option label="未解决" value="not_helpful" />
        </el-select>
        <el-select v-model="filters.status" placeholder="全部处理状态" clearable style="width: 170px" @change="loadList">
          <el-option label="待处理" value="待处理" />
          <el-option label="已处理" value="已处理" />
        </el-select>
        <span class="filter-tip">共 {{ rows.length }} 条反馈</span>
      </div>

      <el-table :data="rows" v-loading="loading" style="width: 100%" row-key="id">
        <el-table-column type="expand">
          <template #default="{ row }">
            <div class="detail-box">
              <div class="detail-label">用户问题</div>
              <div class="detail-text">{{ row.question }}</div>
              <div class="detail-label">当时的回答</div>
              <div class="detail-text answer-text">{{ row.answer || '（未保存回答）' }}</div>
              <div v-if="row.reason" class="detail-label">用户补充原因</div>
              <div v-if="row.reason" class="detail-text">{{ row.reason }}</div>
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="id" label="编号" width="80" align="center" />
        <el-table-column prop="question" label="问题" min-width="260" show-overflow-tooltip />
        <el-table-column label="反馈" width="100" align="center">
          <template #default="{ row }">
            <el-tag :type="row.rating === 'helpful' ? 'success' : 'warning'" effect="light">
              {{ row.rating === 'helpful' ? '有帮助' : '未解决' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="reason" label="补充原因" min-width="180" show-overflow-tooltip>
          <template #default="{ row }">{{ row.reason || '—' }}</template>
        </el-table-column>
        <el-table-column label="状态" width="100" align="center">
          <template #default="{ row }">
            <el-tag :type="row.status === '已处理' ? 'info' : 'danger'" effect="plain">{{ row.status }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="提交时间" width="170" align="center">
          <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="120" align="center">
          <template #default="{ row }">
            <el-button
              v-if="row.status !== '已处理'"
              type="primary"
              link
              @click="handle(row)"
            >标记已处理</el-button>
            <span v-else class="done-text">{{ row.handledAt ? formatTime(row.handledAt) : '已处理' }}</span>
          </template>
        </el-table-column>
      </el-table>

      <div class="table-foot">建议每轮整理一次「未解决」清单：优先补高频问题，其次补引用不到原文的文档。</div>
    </section>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Bell, Refresh } from '@element-plus/icons-vue'
import http from '@/api/http'

const loading = ref(false)
const rows = ref([])
const stats = reactive({ total: 0, pending: 0, notHelpful: 0, handled: 0 })
const filters = reactive({ rating: '', status: '' })

const cards = computed(() => [
  { key: 't', label: '累计反馈', value: stats.total ?? 0, unit: ' 条', extra: '来自问答页的真实反馈' },
  { key: 'p', label: '待处理', value: stats.pending ?? 0, unit: ' 条', extra: '需要整理进知识库' },
  { key: 'n', label: '未解决', value: stats.notHelpful ?? 0, unit: ' 条', extra: '用户点「未解决」' },
  { key: 'h', label: '已处理', value: stats.handled ?? 0, unit: ' 条', extra: '已完成补充或答复' }
])

function formatTime(value) {
  if (!value) return '—'
  const d = new Date(value)
  if (Number.isNaN(d.getTime())) return String(value)
  const p = (n) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())} ${p(d.getHours())}:${p(d.getMinutes())}`
}

async function loadList() {
  const params = {}
  if (filters.rating) params.rating = filters.rating
  if (filters.status) params.status = filters.status
  rows.value = await http.get('/kb/feedback', { params })
}

async function loadStats() {
  Object.assign(stats, await http.get('/kb/feedback/stats'))
}

async function loadAll() {
  loading.value = true
  try {
    await Promise.all([loadList(), loadStats()])
  } catch (e) {
    ElMessage.error(e?.message || '反馈加载失败')
  } finally {
    loading.value = false
  }
}

async function handle(row) {
  try {
    await ElMessageBox.confirm('把这条反馈标记为已处理？', '反馈处理', { type: 'info', confirmButtonText: '标记已处理' })
    await http.put(`/kb/feedback/${row.id}/handle`)
    ElMessage.success('已标记处理')
    await loadAll()
  } catch (e) {
    if (e !== 'cancel') ElMessage.error(e?.message || '操作失败')
  }
}

onMounted(loadAll)
</script>

<style scoped>
.feedback-page { display: flex; flex-direction: column; gap: 16px; }
.hero {
  background: linear-gradient(120deg, #f7faff 0%, #fff 58%, #f5f9ff 100%);
  border: 1px solid #e9effa; border-radius: 12px;
  padding: 22px 24px; display: flex; align-items: flex-start; justify-content: space-between; gap: 18px;
}
.hero-badge { display: inline-flex; align-items: center; gap: 6px; color: #2f6fd6; font-size: 13px; margin-bottom: 8px; }
.hero-title { font-size: 22px; font-weight: 600; color: #1f2329; margin-bottom: 6px; }
.hero-desc { font-size: 13px; color: #6b7583; line-height: 1.7; max-width: 720px; }
.hero-right { flex: 0 0 auto; }
.stat-row { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 14px; }
.stat-card { background: #fff; border: 1px solid #edf0f5; border-radius: 10px; padding: 18px 20px; }
.stat-label { color: #8a93a0; font-size: 13px; }
.stat-value { color: #1f2329; font-size: 28px; font-weight: 600; margin: 6px 0 4px; }
.stat-unit { font-size: 13px; color: #8a93a0; font-weight: 400; margin-left: 3px; }
.stat-extra { color: #9aa4b2; font-size: 12px; }
.card { background: #fff; border: 1px solid #edf0f5; border-radius: 10px; padding: 18px 20px; }
.filter-row { display: flex; align-items: center; gap: 12px; margin-bottom: 14px; }
.filter-tip { color: #8a93a0; font-size: 13px; margin-left: auto; }
.detail-box { padding: 10px 24px 18px; background: #fafcff; }
.detail-label { color: #8a93a0; font-size: 12px; margin: 10px 0 4px; }
.detail-text { color: #303844; font-size: 13px; line-height: 1.8; white-space: pre-wrap; }
.answer-text { max-height: 220px; overflow: auto; background: #fff; border: 1px solid #eef1f5; border-radius: 8px; padding: 10px 12px; }
.done-text { color: #9aa4b2; font-size: 12px; }
.table-foot { color: #9aa4b2; font-size: 12px; margin-top: 14px; }
</style>
