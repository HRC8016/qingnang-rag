<template>
  <div class="infra-page">
    <!-- 头部 -->
    <section class="hero">
      <div class="hero-left">
        <div class="hero-badge"><el-icon><Cpu /></el-icon> 基础设施</div>
        <div class="hero-title">基础设施运行状态</div>
        <div class="hero-desc">实时探测后端服务、知识库引擎、大模型服务与元数据库，绿色代表本轮探测连通。</div>
      </div>
      <div class="hero-right">
        <span class="checked">最近检测：{{ checkedAt || '—' }}</span>
        <div class="auto-wrap">
          <span class="auto-label">自动刷新</span>
          <el-switch v-model="autoRefresh" size="small" @change="toggleAuto" />
        </div>
        <el-button type="primary" :icon="Refresh" :loading="loading" @click="load">重新检测</el-button>
      </div>
    </section>

    <!-- 汇总指标 -->
    <section class="stat-row">
      <div class="stat-card" v-for="c in cards" :key="c.key">
        <div class="stat-label">{{ c.label }}</div>
        <div class="stat-value">{{ c.value }}<span class="stat-unit">{{ c.unit }}</span></div>
        <div class="stat-extra">{{ c.extra }}</div>
      </div>
    </section>

    <!-- 组件状态 -->
    <section class="card">
      <div class="card-head">
        <div class="head-left">
          <span class="head-title">依赖组件</span>
          <span class="head-sub">共 {{ components.length }} 个 · 逐个探测接口耗时</span>
        </div>
        <span class="overall" :class="overallClass">
          <span class="dot"></span>{{ overallText }}
        </span>
      </div>

      <div class="comp-grid" v-loading="loading">
        <div class="comp-card" v-for="c in components" :key="c.name">
          <div class="comp-top">
            <div class="comp-name">
              <span :class="['dot', c.status === '正常' ? 'ok' : 'bad']"></span>
              {{ c.name }}
            </div>
            <span :class="['status-pill', c.status === '正常' ? 'good' : 'bad']">{{ c.status }}</span>
          </div>
          <div class="comp-type">{{ c.type }}</div>
          <div class="comp-endpoint mono">{{ c.endpoint }}</div>
          <div class="comp-foot">
            <span class="latency" :class="latencyClass(c.latencyMs)">
              {{ c.latencyMs != null ? c.latencyMs + ' ms' : '—' }}
            </span>
            <span class="comp-detail">{{ c.detail }}</span>
          </div>
        </div>
      </div>
    </section>

    <!-- 资源覆盖 -->
    <section class="card">
      <div class="card-head">
        <div class="head-left">
          <span class="head-title">资源覆盖</span>
          <span class="head-sub">台账 / 向量 / 数据库占用</span>
        </div>
      </div>
      <div class="bar-list">
        <div class="bar-item" v-for="b in bars" :key="b.label">
          <div class="bar-head">
            <span class="bar-label">{{ b.label }}</span>
            <span class="bar-value">{{ b.text }}</span>
          </div>
          <div class="bar-track">
            <div class="bar-fill" :style="{ width: b.pct + '%', background: b.color }"></div>
          </div>
        </div>
      </div>
    </section>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, onBeforeUnmount } from 'vue'
import { ElMessage } from 'element-plus'
import { Refresh, Cpu } from '@element-plus/icons-vue'
import { getInfraStatus } from '@/api/kb'

const loading = ref(false)
const checkedAt = ref('')
const components = ref([])
const stats = ref({})
const autoRefresh = ref(false)
let timer = null

const dbText = computed(() => {
  const kb = Number(stats.value.dbSizeKb || 0)
  return kb >= 1024 ? (kb / 1024).toFixed(2) + ' MB' : kb + ' KB'
})

const cards = computed(() => [
  { key: 's', label: '知识源', value: stats.value.sourceCount ?? '—', unit: ' 个', extra: 'AnythingLLM 工作区' },
  { key: 'd', label: '台账文档', value: stats.value.docCount ?? '—', unit: ' 份', extra: `已索引 ${stats.value.indexedCount ?? '—'} 份` },
  { key: 'v', label: '向量文档', value: stats.value.vectorDocCount ?? '—', unit: ' 份', extra: 'LanceDB 已建向量' },
  { key: 'm', label: '数据库体积', value: dbText.value, unit: '', extra: `${stats.value.tableCount ?? '—'} 张表 · hlk_kb` }
])

const overallText = computed(() =>
  components.value.every((c) => c.status === '正常') ? '全部正常' : '存在异常组件'
)
const overallClass = computed(() => (components.value.every((c) => c.status === '正常') ? 'ok' : 'bad'))

const bars = computed(() => {
  const doc = Number(stats.value.docCount || 0)
  const idx = Number(stats.value.indexedCount || 0)
  const vec = Number(stats.value.vectorDocCount || 0)
  const kb = Number(stats.value.dbSizeKb || 0)
  return [
    {
      label: '台账索引率',
      text: doc ? `${idx} / ${doc} 份 · ${Math.round((idx / doc) * 100)}%` : '暂无数据',
      pct: doc ? Math.round((idx / doc) * 100) : 0,
      color: 'linear-gradient(90deg, #4a86e8, #2f6fd6)'
    },
    {
      label: '向量覆盖率',
      text: doc ? `${vec} / ${doc} 份 · ${Math.round((vec / doc) * 100)}%` : '暂无数据',
      pct: doc ? Math.round((vec / doc) * 100) : 0,
      color: 'linear-gradient(90deg, #67c23a, #2f9e44)'
    },
    {
      label: '数据库占用',
      text: `${dbText.value} · ${stats.value.tableCount ?? 0} 张表`,
      pct: Math.min(100, Math.round((kb / 512) * 100)),
      color: 'linear-gradient(90deg, #e6a23c, #d98600)'
    }
  ]
})

function latencyClass(ms) {
  if (ms == null) return 'gray'
  if (ms < 120) return 'ok'
  if (ms < 500) return 'mid'
  return 'slow'
}

async function load() {
  loading.value = true
  try {
    const res = await getInfraStatus()
    components.value = res?.components || []
    stats.value = res?.stats || {}
    checkedAt.value = res?.checkedAt || ''
  } catch (e) {
    ElMessage.error(e?.message || '探测失败')
  } finally {
    loading.value = false
  }
}

function toggleAuto(v) {
  if (timer) { clearInterval(timer); timer = null }
  if (v) {
    timer = setInterval(load, 30000)
    ElMessage.success('已开启自动刷新（30 秒）')
  }
}

onMounted(load)
onBeforeUnmount(() => { if (timer) clearInterval(timer) })
</script>

<style scoped>
.infra-page { display: flex; flex-direction: column; gap: 12px; }

.hero {
  display: flex; justify-content: space-between; align-items: center; gap: 18px;
  background: #fff; border: 1px solid #e9edf4; border-radius: 10px; padding: 18px 22px;
}
.hero-badge {
  display: inline-flex; align-items: center; gap: 6px;
  font-size: 12px; color: #2f6fd6; background: #ecf3ff;
  border-radius: 4px; padding: 3px 10px; margin-bottom: 8px;
}
.hero-title { font-size: 21px; font-weight: 600; color: #1f2d3d; }
.hero-desc { font-size: 12.5px; color: #8a95a5; margin-top: 6px; }
.hero-right { display: flex; align-items: center; gap: 14px; }
.checked { font-size: 12px; color: #a3adbd; white-space: nowrap; }
.auto-wrap { display: flex; align-items: center; gap: 6px; }
.auto-label { font-size: 12px; color: #8a95a5; }

.stat-row { display: grid; grid-template-columns: repeat(4, 1fr); gap: 12px; }
.stat-card { background: #fff; border: 1px solid #e9edf4; border-radius: 10px; padding: 15px 18px; }
.stat-label { font-size: 12.5px; color: #8a95a5; }
.stat-value { font-size: 24px; font-weight: 600; color: #1f2d3d; line-height: 34px; }
.stat-unit { font-size: 13px; color: #a3adbd; font-weight: 400; margin-left: 2px; }
.stat-extra { font-size: 12px; color: #a3adbd; }

.card { background: #fff; border: 1px solid #e9edf4; border-radius: 10px; padding: 6px 18px 18px; }
.card-head { display: flex; justify-content: space-between; align-items: center; padding: 12px 0 14px; }
.head-left { display: flex; align-items: baseline; gap: 10px; }
.head-title { font-size: 15px; font-weight: 600; color: #1f2d3d; }
.head-sub { font-size: 12px; color: #a3adbd; }
.overall { display: inline-flex; align-items: center; gap: 6px; font-size: 12.5px; }
.overall.ok { color: #2f9e44; }
.overall.bad { color: #d64545; }
.overall .dot { width: 8px; height: 8px; border-radius: 50%; }
.overall.ok .dot { background: #67c23a; }
.overall.bad .dot { background: #f56c6c; }

.comp-grid { display: grid; grid-template-columns: repeat(2, 1fr); gap: 12px; }
.comp-card { border: 1px solid #eef1f6; border-radius: 8px; padding: 14px 16px; background: #fbfcfe; }
.comp-top { display: flex; justify-content: space-between; align-items: center; }
.comp-name { display: flex; align-items: center; gap: 8px; font-size: 14px; font-weight: 600; color: #1f2d3d; }
.comp-name .dot { width: 8px; height: 8px; border-radius: 50%; }
.comp-name .dot.ok { background: #67c23a; box-shadow: 0 0 0 3px rgba(103, 194, 58, 0.16); }
.comp-name .dot.bad { background: #f56c6c; box-shadow: 0 0 0 3px rgba(245, 108, 108, 0.16); }
.status-pill { font-size: 12px; border-radius: 10px; padding: 1px 9px; }
.status-pill.good { color: #2f9e44; background: #eaf7ee; }
.status-pill.bad { color: #d64545; background: #fdecec; }
.comp-type { font-size: 12px; color: #a3adbd; margin: 6px 0 8px 16px; }
.comp-endpoint { display: block; font-size: 12px; color: #7c8798; margin-left: 16px; word-break: break-all; }
.comp-foot { display: flex; align-items: center; gap: 10px; margin: 12px 0 0 16px; }
.latency { font-size: 12px; border-radius: 4px; padding: 1px 8px; font-family: Consolas, Menlo, monospace; }
.latency.ok { color: #2f9e44; background: #eaf7ee; }
.latency.mid { color: #d98600; background: #fdf3e3; }
.latency.slow { color: #d64545; background: #fdecec; }
.latency.gray { color: #8a95a5; background: #f0f2f6; }
.comp-detail { font-size: 12px; color: #5a6572; }

.bar-list { display: flex; flex-direction: column; gap: 16px; padding: 4px 2px 4px; }
.bar-item { display: flex; flex-direction: column; gap: 8px; }
.bar-head { display: flex; justify-content: space-between; align-items: baseline; }
.bar-label { font-size: 13px; color: #4a5568; }
.bar-value { font-size: 12px; color: #8a95a5; }
.bar-track { height: 10px; border-radius: 6px; background: #f1f4f9; overflow: hidden; }
.bar-fill { height: 100%; border-radius: 6px; transition: width 0.4s ease; }
.mono { font-family: Consolas, Menlo, monospace; }
</style>
