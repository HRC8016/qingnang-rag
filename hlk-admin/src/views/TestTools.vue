<template>
  <div class="test-page">
    <div class="layout">
      <!-- 左侧检索条件 -->
      <section class="card form-card">
        <div class="card-head">
          <div class="head-left">
            <span class="head-title">检索调试</span>
            <span class="head-sub">只查向量库，不调用大模型</span>
          </div>
        </div>

        <div class="form-item">
          <label>检索问题</label>
          <el-input
            v-model="query"
            type="textarea"
            :rows="4"
            maxlength="200"
            show-word-limit
            placeholder="例如：高血压患者适合哪些食疗调养方？"
          />
        </div>

        <div class="form-item">
          <label>检索范围</label>
          <el-select v-model="slug" style="width: 100%">
            <el-option label="全部启用知识源" value="__all" />
            <el-option v-for="s in sources" :key="s.slug" :label="s.name" :value="s.slug" />
          </el-select>
        </div>

        <div class="form-item">
          <div class="slider-head">
            <label>返回条数</label>
            <span class="slider-value">{{ topN }} 条</span>
          </div>
          <el-slider v-model="topN" :min="1" :max="10" :step="1" show-stops />
        </div>

        <div class="form-item">
          <div class="slider-head">
            <label>相似度阈值</label>
            <span class="slider-value">{{ threshold.toFixed(2) }}</span>
          </div>
          <el-slider v-model="threshold" :min="0.1" :max="0.9" :step="0.05" />
        </div>

        <div class="form-actions">
          <el-button type="primary" :icon="Search" :loading="loading" @click="runTest">开始检索</el-button>
          <el-button :icon="Delete" @click="clearAll">清空</el-button>
        </div>

        <div class="form-tip">
          命中片段来自 AnythingLLM 的 LanceDB 向量索引，分数越高越接近问题语义；可用于调 chunk_size / top_n / 阈值。
        </div>
      </section>

      <!-- 右侧结果 -->
      <section class="card result-card">
        <div class="card-head">
          <div class="head-left">
            <span class="head-title">命中结果</span>
            <span class="head-sub" v-if="resultSummary">{{ resultSummary }}</span>
            <span class="head-sub" v-else>尚未检索</span>
          </div>
          <span v-if="searched.length" class="search-scope">{{ scopeText }}</span>
        </div>

        <div v-if="!hits.length" class="empty">
          <div class="empty-ico">🔍</div>
          <div class="empty-title">输入问题后点击「开始检索」</div>
          <div class="empty-desc">系统会按向量相似度召回片段，并显示所属知识源与得分，便于核对知识覆盖情况。</div>
        </div>

        <div v-else class="hit-list">
          <div class="hit" v-for="h in hits" :key="h.rank + h.source + h.title">
            <div class="hit-top">
              <span class="rank">#{{ h.rank }}</span>
              <span class="hit-title">{{ h.title || '未命名片段' }}</span>
              <span class="src-tag">{{ h.source }}</span>
              <span class="score-wrap">
                <span class="score-bar"><span class="score-fill" :style="{ width: scorePct(h.score) + '%' }"></span></span>
                <span class="score-text">{{ scorePct(h.score) }}%</span>
              </span>
            </div>
            <div class="hit-text" :class="{ expand: expanded[h.rank] }">{{ h.text }}</div>
            <div class="hit-foot">
              <span class="hit-meta">片段长度 {{ h.rawLength }} 字符 · 距离 {{ h.distance != null ? Number(h.distance).toFixed(3) : '—' }}</span>
              <a class="op" @click="toggleExpand(h.rank)">
                {{ expanded[h.rank] ? '收起' : '展开全文' }}
              </a>
            </div>
          </div>
        </div>
      </section>
    </div>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { Search, Delete } from '@element-plus/icons-vue'
import { getSources, retrieveTest } from '@/api/kb'

const query = ref('')
const slug = ref('__all')
const topN = ref(6)
const threshold = ref(0.3)
const loading = ref(false)
const hits = ref([])
const searched = ref([])
const elapsedMs = ref(null)
const sources = ref([])
const expanded = reactive({})

const resultSummary = computed(() => {
  if (elapsedMs.value == null) return ''
  const okCount = searched.value.filter((s) => s.count != null).length
  return `命中 ${hits.value.length} 条 · 耗时 ${elapsedMs.value} ms · 检索 ${okCount} 个知识库`
})

const scopeText = computed(() => {
  if (slug.value && slug.value !== '__all') {
    const s = sources.value.find((x) => x.slug === slug.value)
    return s ? `范围：${s.name}` : ''
  }
  return '范围：全部启用知识源'
})

function scorePct(score) {
  const n = Number(score)
  if (isNaN(n)) return 0
  return Math.round(n * 1000) / 10
}

function toggleExpand(rank) {
  expanded[rank] = !expanded[rank]
}

async function loadSources() {
  try {
    const list = (await getSources()) || []
    sources.value = list.filter((s) => (s.status || '启用') === '启用' && s.slug)
  } catch { /* 忽略 */ }
}

async function runTest() {
  if (!query.value.trim()) {
    return ElMessage.warning('请先输入检索问题')
  }
  loading.value = true
  try {
    const res = await retrieveTest({
      query: query.value.trim(),
      slug: slug.value === '__all' ? '' : slug.value,
      topN: topN.value,
      threshold: threshold.value
    })
    hits.value = res?.hits || []
    searched.value = res?.searched || []
    elapsedMs.value = res?.elapsedMs ?? null
    hits.value.forEach((h) => { expanded[h.rank] = false })
    if (!hits.value.length) {
      const failed = searched.value.find((s) => s.error)
      if (failed) ElMessage.error('检索失败：' + failed.error)
      else ElMessage.info('没有命中片段，可降低相似度阈值再试')
    }
  } catch (e) {
    ElMessage.error(e?.message || '检索失败')
  } finally {
    loading.value = false
  }
}

function clearAll() {
  query.value = ''
  slug.value = '__all'
  topN.value = 6
  threshold.value = 0.3
  hits.value = []
  searched.value = []
  elapsedMs.value = null
}

onMounted(loadSources)
</script>

<style scoped>
.test-page { display: flex; flex-direction: column; gap: 12px; }
.layout { display: grid; grid-template-columns: 380px 1fr; gap: 12px; align-items: start; }

.card { background: #fff; border: 1px solid #e9edf4; border-radius: 10px; padding: 6px 18px 18px; }
.card-head { display: flex; justify-content: space-between; align-items: center; padding: 12px 0 12px; }
.head-left { display: flex; align-items: baseline; gap: 10px; }
.head-title { font-size: 15px; font-weight: 600; color: #1f2d3d; }
.head-sub { font-size: 12px; color: #a3adbd; }
.search-scope { font-size: 12px; color: #5a6572; background: #f3f6fb; border-radius: 4px; padding: 2px 8px; }

.form-item { margin-bottom: 16px; }
.form-item label { display: block; font-size: 13px; color: #4a5568; margin-bottom: 7px; }
.slider-head { display: flex; justify-content: space-between; align-items: baseline; }
.slider-value { font-size: 12px; color: #2f6fd6; font-family: Consolas, Menlo, monospace; }
.form-actions { display: flex; gap: 10px; margin-top: 4px; }
.form-tip { margin-top: 14px; font-size: 12px; color: #a3adbd; line-height: 20px; }

.empty { padding: 54px 10px 60px; text-align: center; }
.empty-ico { font-size: 34px; }
.empty-title { font-size: 14px; color: #4a5568; margin-top: 12px; }
.empty-desc { font-size: 12.5px; color: #a3adbd; margin-top: 8px; line-height: 20px; }

.hit-list { display: flex; flex-direction: column; gap: 12px; padding-bottom: 4px; }
.hit { border: 1px solid #eef1f6; border-radius: 8px; padding: 12px 14px; background: #fbfcfe; }
.hit-top { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.rank { font-size: 12px; color: #fff; background: #2f6fd6; border-radius: 4px; padding: 1px 7px; font-family: Consolas, Menlo, monospace; }
.hit-title { font-size: 13.5px; font-weight: 600; color: #1f2d3d; }
.src-tag { font-size: 12px; color: #2f6fd6; background: #ecf3ff; border-radius: 4px; padding: 1px 8px; }
.score-wrap { margin-left: auto; display: flex; align-items: center; gap: 8px; }
.score-bar { width: 92px; height: 8px; border-radius: 5px; background: #eef1f6; overflow: hidden; }
.score-fill { display: block; height: 100%; background: linear-gradient(90deg, #67c23a, #2f9e44); border-radius: 5px; }
.score-text { font-size: 12px; color: #2f9e44; font-family: Consolas, Menlo, monospace; }
.hit-text {
  margin-top: 10px; font-size: 13px; color: #44505f; line-height: 22px;
  white-space: pre-wrap; word-break: break-word;
  display: -webkit-box; -webkit-line-clamp: 3; -webkit-box-orient: vertical; overflow: hidden;
}
.hit-text.expand { display: block; -webkit-line-clamp: unset; overflow: visible; }
.hit-foot { display: flex; justify-content: space-between; align-items: center; margin-top: 10px; }
.hit-meta { font-size: 12px; color: #a3adbd; }
.op { font-size: 12.5px; color: #2f6fd6; cursor: pointer; text-decoration: none; }
.op:hover { text-decoration: underline; }
</style>
