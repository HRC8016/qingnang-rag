<template>
  <div class="screen-page" ref="pageRef">
    <!-- 顶栏 -->
    <header class="screen-head">
      <div class="head-title">
        <h1>中医药知识图谱可视化大屏</h1>
        <span class="head-sub">{{ nowText }}</span>
      </div>
      <div class="head-right">
        <span class="head-stat">{{ displayNodes.length }}节点 · {{ displayEdges.length }}关系</span>
        <button type="button" class="head-btn" @click="toggleFull">全屏</button>
        <button type="button" class="head-btn" @click="loadAll">刷新</button>
      </div>
    </header>

    <div class="screen-body">
      <!-- 左列：概览 + 分布 -->
      <aside class="left-col">
        <div class="panel">
          <div class="panel-title">系统概览</div>
          <div class="stat-grid">
            <div class="mini-stat">
              <div class="mini-num">{{ stats.nodeCount || 0 }}</div>
              <div class="mini-label">图谱节点</div>
            </div>
            <div class="mini-stat">
              <div class="mini-num">{{ stats.edgeCount || 0 }}</div>
              <div class="mini-label">关系数量</div>
            </div>
            <div class="mini-stat">
              <div class="mini-num">{{ stats.docCount || 0 }}</div>
              <div class="mini-label">解析文档</div>
            </div>
            <div class="mini-stat">
              <div class="mini-num">{{ countOf('证型') }}</div>
              <div class="mini-label">证型</div>
            </div>
            <div class="mini-stat">
              <div class="mini-num">{{ countOf('症状') }}</div>
              <div class="mini-label">症状</div>
            </div>
            <div class="mini-stat">
              <div class="mini-num">{{ countOf('方剂') }}</div>
              <div class="mini-label">方剂</div>
            </div>
          </div>
        </div>

        <div class="panel grow">
          <div class="panel-title">节点类型分布</div>
          <div ref="ringRef" class="chart-box"></div>
        </div>

        <div class="panel grow">
          <div class="panel-title">关系类型分布</div>
          <div ref="barRef" class="chart-box"></div>
        </div>
      </aside>

      <!-- 中列：核心图谱 -->
      <section class="center-col">
        <div class="center-head">
          <span class="center-title">知识图谱核心视图</span>
          <span class="center-tip">点击节点查看详情 · 拖拽/滚轮可缩放</span>
        </div>
        <div ref="graphRef" class="screen-graph"></div>

        <!-- 节点浮层 -->
        <div v-if="picked" class="float-card">
          <div class="fc-head">
            <span class="fc-cat" :style="{ background: catColor(picked.category) }">{{ picked.category }}</span>
            <span class="fc-name">{{ picked.name }}</span>
            <button type="button" class="fc-close" @click="picked = null">×</button>
          </div>
          <div class="fc-desc">{{ picked.description || '该节点暂无描述。' }}</div>
          <div class="fc-rel-title">关联节点 {{ pickedNeighbors.length }}</div>
          <div class="fc-rel-list">
            <div v-for="(r, i) in pickedNeighbors.slice(0, 8)" :key="i" class="fc-rel-row">
              <span class="fc-rel-arrow">{{ r.direction === 'out' ? '→' : '←' }}</span>
              <span class="fc-cat mini" :style="{ background: catColor(r.category) }">{{ r.category }}</span>
              <span class="fc-rel-name">{{ r.name }}</span>
              <span class="fc-rel-tag" :style="{ color: relColor(r.relation) }">{{ r.relation }}</span>
            </div>
            <div v-if="pickedNeighbors.length === 0" class="fc-rel-empty">暂无关联节点</div>
          </div>
        </div>
      </section>

      <!-- 右列：知识源 + 构建信息 -->
      <aside class="right-col">
        <div class="panel">
          <div class="panel-title">知识源文档分布</div>
          <div class="src-list">
            <div v-for="s in sources" :key="s.name" class="src-row">
              <div class="src-top">
                <span class="src-name">{{ s.name }}</span>
                <span class="src-num">{{ s.total }} 篇</span>
              </div>
              <div class="src-bar">
                <div class="src-fill" :style="{ width: srcWidth(s.total) }"></div>
              </div>
            </div>
          </div>
        </div>

        <div class="panel">
          <div class="panel-title">图谱概况</div>
          <div class="meta-list">
            <div class="meta-row"><span>构建时间</span><b>{{ stats.builtAt || '--' }}</b></div>
            <div class="meta-row"><span>数据来源</span><b>知识库源文档</b></div>
            <div class="meta-row"><span>实体类型</span><b>8 类</b></div>
            <div class="meta-row"><span>关系类型</span><b>{{ relationList.length }} 类</b></div>
          </div>
          <div class="meta-tip">
            图谱由「知识库源文档」按规则抽取（关键词、常见表现、代表方、组成、饮食、穴位、治法），
            文档更新后请在知识图谱页点击「重建图谱」。
          </div>
        </div>
      </aside>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, onBeforeUnmount, nextTick } from 'vue'
import * as echarts from 'echarts'
import { ElMessage } from 'element-plus'
import { getGraphOverview, getSourceDistribution } from '@/api/kb'

const pageRef = ref(null)
const ringRef = ref(null)
const barRef = ref(null)
const graphRef = ref(null)
let ringChart = null
let barChart = null
let graphChart = null
let clockTimer = null
let refreshTimer = null

const nodes = ref([])
const edges = ref([])
const stats = ref({})
const sources = ref([])
const picked = ref(null)
const nowText = ref('')

const CATEGORY_META = {
  疾病: '#ff6b6b',
  证型: '#ffb84d',
  症状: '#58a6ff',
  方剂: '#b07cff',
  中药: '#4ecb8f',
  食物: '#ffd166',
  穴位: '#38c8d8',
  治法: '#9aa7b8'
}
const RELATION_COLORS = {
  常见表现: '#58a6ff',
  辨证分型: '#ffb84d',
  常用方剂: '#b07cff',
  组成: '#4ecb8f',
  食疗食材: '#ffd166',
  辅助穴位: '#38c8d8',
  治法: '#9aa7b8',
  相关药物: '#e8838f',
  配伍增效: '#6fd3a7',
  合并风险: '#ff6b6b',
  血管风险: '#ff6b6b'
}

function catColor(c) {
  return CATEGORY_META[c] || '#9aa7b8'
}
function relColor(r) {
  return RELATION_COLORS[r] || '#5b6b80'
}
function countOf(cat) {
  return (stats.value.categories || []).find((c) => c.category === cat)?.count || 0
}
function srcWidth(total) {
  const max = Math.max(...sources.value.map((s) => s.total || 0), 1)
  return `${Math.round(((total || 0) / max) * 100)}%`
}

/* 核心视图：按重要度取前 140 个节点，保证大屏可读 */
const displayNodes = computed(() => {
  const sorted = [...nodes.value].sort((a, b) => (b.weight || 0) - (a.weight || 0))
  return sorted.slice(0, 140)
})
const displayEdges = computed(() => {
  const keep = new Set(displayNodes.value.map((n) => n.id))
  return edges.value.filter((e) => keep.has(e.sourceId) && keep.has(e.targetId))
})
const relationList = computed(() => stats.value.relations || [])

const pickedNeighbors = computed(() => {
  if (!picked.value) return []
  const out = []
  edges.value.forEach((e) => {
    const other = e.sourceId === picked.value.id ? e.targetId : e.targetId === picked.value.id ? e.sourceId : null
    if (other == null) return
    const node = nodes.value.find((n) => n.id === other)
    if (node) {
      out.push({
        id: node.id,
        name: node.name,
        category: node.category,
        relation: e.relation,
        direction: e.sourceId === picked.value.id ? 'out' : 'in'
      })
    }
  })
  return out.sort((a, b) => (b.relation === a.relation ? 0 : 0))
})

/* ---------------- 图表 ---------------- */

function renderRing() {
  if (!ringChart) return
  const cats = (stats.value.categories || []).filter((c) => CATEGORY_META[c.category])
  ringChart.setOption({
    backgroundColor: 'transparent',
    tooltip: { trigger: 'item', backgroundColor: '#0f1a28', borderColor: '#2a3b52', textStyle: { color: '#dbe6f2' } },
    series: [
      {
        type: 'pie',
        radius: ['48%', '72%'],
        center: ['50%', '52%'],
        label: { color: '#9fb0c4', fontSize: 10, formatter: '{b}\n{c}' },
        labelLine: { lineStyle: { color: '#2a3b52' } },
        itemStyle: { borderColor: '#0b131d', borderWidth: 2 },
        data: cats.map((c) => ({ name: c.category, value: c.count, itemStyle: { color: catColor(c.category) } }))
      }
    ]
  })
}

function renderBar() {
  if (!barChart) return
  const rels = relationList.value.slice(0, 10).slice().reverse()
  barChart.setOption({
    backgroundColor: 'transparent',
    grid: { left: 8, right: 28, top: 6, bottom: 6, containLabel: true },
    tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' }, backgroundColor: '#0f1a28', borderColor: '#2a3b52', textStyle: { color: '#dbe6f2' } },
    xAxis: { type: 'value', splitLine: { lineStyle: { color: '#18232f' } }, axisLabel: { color: '#6c7a8c', fontSize: 10 } },
    yAxis: {
      type: 'category',
      data: rels.map((r) => r.relation),
      axisLabel: { color: '#9fb0c4', fontSize: 10 },
      axisLine: { lineStyle: { color: '#18232f' } },
      axisTick: { show: false }
    },
    series: [
      {
        type: 'bar',
        barWidth: 10,
        data: rels.map((r) => ({
          value: r.count,
          itemStyle: { color: relColor(r.relation), borderRadius: [0, 4, 4, 0] }
        })),
        label: { show: true, position: 'right', color: '#6c7a8c', fontSize: 10 }
      }
    ]
  })
}

function renderGraph() {
  if (!graphChart) return
  const nodeList = displayNodes.value
  const edgeList = displayEdges.value
  const pickedId = picked.value ? picked.value.id : null

  const data = nodeList.map((n) => ({
    id: n.id,
    name: n.name,
    category: n.category,
    description: n.description,
    symbolSize: n.id === pickedId ? 52 : 10 + Math.min(n.weight || 1, 30) * 0.8,
    itemStyle: { color: catColor(n.category) },
    label: { show: (n.weight || 1) >= 2, color: '#c3cddb', fontSize: 9, position: 'bottom' }
  }))

  const links = edgeList.map((e) => ({
    source: e.sourceId,
    target: e.targetId,
    relation: e.relation,
    lineStyle: { color: relColor(e.relation), opacity: 0.5, width: 1, curveness: 0.08 }
  }))

  graphChart.setOption(
    {
      backgroundColor: 'transparent',
      tooltip: {
        backgroundColor: '#0f1a28',
        borderColor: '#2a3b52',
        textStyle: { color: '#dbe6f2', fontSize: 11 },
        formatter: (p) => {
          if (p.dataType === 'edge') {
            return `<span style="color:#ffb84d">— ${p.data.relation} —</span>`
          }
          return `<b style="color:#fff">${p.data.name}</b><br/><span style="color:${catColor(p.data.category)}">${p.data.category}</span>`
        }
      },
      animationDurationUpdate: 400,
      series: [
        {
          type: 'graph',
          layout: 'force',
          roam: true,
          draggable: true,
          data,
          links,
          force: { repulsion: 320, edgeLength: [50, 140], gravity: 0.08, layoutAnimation: true },
          emphasis: {
            focus: 'adjacency',
            lineStyle: { width: 2, opacity: 1 },
            label: { show: true, color: '#ffffff' }
          },
          blur: { itemStyle: { opacity: 0.08 }, lineStyle: { opacity: 0.04 } },
          lineStyle: { opacity: 0.5 }
        }
      ]
    },
    true
  )
}

function initCharts() {
  if (ringRef.value) ringChart = echarts.init(ringRef.value)
  if (barRef.value) barChart = echarts.init(barRef.value)
  if (graphRef.value) {
    graphChart = echarts.init(graphRef.value)
    graphChart.on('click', (params) => {
      if (params.dataType === 'node') {
        const node = nodes.value.find((n) => n.id === params.data.id)
        picked.value = node || null
        renderGraph()
      }
    })
    graphChart.getZr().on('click', (e) => {
      if (!e.target && picked.value) {
        picked.value = null
        renderGraph()
      }
    })
  }
  renderRing()
  renderBar()
  renderGraph()
}

/* ---------------- 数据 ---------------- */

async function loadAll() {
  try {
    const data = await getGraphOverview()
    nodes.value = data.nodes || []
    edges.value = data.edges || []
    stats.value = data.stats || {}
    renderRing()
    renderBar()
    renderGraph()
  } catch {
    // 拦截器已提示
  }
  try {
    sources.value = await getSourceDistribution()
  } catch {
    sources.value = []
  }
}

function tickClock() {
  const d = new Date()
  const pad = (x) => String(x).padStart(2, '0')
  nowText.value = `${d.getFullYear()}/${pad(d.getMonth() + 1)}/${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`
}

function toggleFull() {
  if (!pageRef.value) return
  if (document.fullscreenElement) {
    document.exitFullscreen().catch(() => {})
  } else {
    pageRef.value.requestFullscreen().catch(() => {
      ElMessage.warning('当前浏览器不允许进入全屏')
    })
  }
}

function onResize() {
  ringChart?.resize()
  barChart?.resize()
  graphChart?.resize()
}

onMounted(async () => {
  tickClock()
  clockTimer = setInterval(tickClock, 1000)
  refreshTimer = setInterval(loadAll, 60000)
  await loadAll()
  await nextTick()
  initCharts()
  window.addEventListener('resize', onResize)
})

onBeforeUnmount(() => {
  clearInterval(clockTimer)
  clearInterval(refreshTimer)
  window.removeEventListener('resize', onResize)
  ringChart?.dispose()
  barChart?.dispose()
  graphChart?.dispose()
})
</script>

<style scoped>
.screen-page {
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 0;
  background:
    radial-gradient(1000px 500px at 20% 0%, rgba(38, 76, 138, 0.25), transparent 60%),
    radial-gradient(900px 500px at 85% 100%, rgba(31, 96, 74, 0.2), transparent 55%),
    #0b131d;
  border-radius: 10px;
  overflow: hidden;
}

.screen-head {
  flex-shrink: 0;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px 18px;
  border-bottom: 1px solid #18232f;
}
.head-title h1 {
  margin: 0;
  font-size: 18px;
  font-weight: 700;
  color: #e6ecf5;
  letter-spacing: 1px;
}
.head-sub {
  font-size: 11px;
  color: #6c7a8c;
  margin-top: 3px;
  display: inline-block;
}
.head-right { display: flex; align-items: center; gap: 10px; }
.head-stat { font-size: 12px; color: #9fb0c4; }
.head-btn {
  height: 28px;
  padding: 0 12px;
  border: 1px solid #2a3b52;
  border-radius: 5px;
  background: #101b28;
  color: #c3cddb;
  font-size: 12px;
  cursor: pointer;
}
.head-btn:hover { border-color: #2f6ea8; color: #9ec7f5; }

.screen-body {
  flex: 1;
  min-height: 0;
  display: flex;
  gap: 10px;
  padding: 10px;
}

.left-col,
.right-col {
  width: 232px;
  flex-shrink: 0;
  display: flex;
  flex-direction: column;
  gap: 10px;
  min-height: 0;
}
.left-col .grow { flex: 1; min-height: 0; }

.panel {
  background: #0d1622;
  border: 1px solid #18232f;
  border-radius: 8px;
  padding: 10px 12px;
}
.panel-title {
  font-size: 12.5px;
  font-weight: 600;
  color: #9fb0c4;
  margin-bottom: 8px;
}

.stat-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 8px;
}
.mini-stat {
  padding: 8px 4px;
  border-radius: 6px;
  background: #101b28;
  border: 1px solid #1b2a3a;
  text-align: center;
}
.mini-num { font-size: 16px; font-weight: 700; color: #6cb0ff; }
.mini-label { font-size: 10.5px; color: #6c7a8c; margin-top: 2px; }

.chart-box { height: 100%; min-height: 120px; }

.center-col {
  position: relative;
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  background: #0d1622;
  border: 1px solid #18232f;
  border-radius: 8px;
  overflow: hidden;
}
.center-head {
  flex-shrink: 0;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 10px 14px;
  border-bottom: 1px solid #18232f;
}
.center-title { font-size: 13px; font-weight: 600; color: #e6ecf5; }
.center-tip { font-size: 11px; color: #6c7a8c; }
.screen-graph { flex: 1; min-height: 0; }

.float-card {
  position: absolute;
  top: 48px;
  right: 12px;
  width: 264px;
  max-height: calc(100% - 64px);
  overflow-y: auto;
  background: rgba(13, 22, 34, 0.96);
  border: 1px solid #24405f;
  border-radius: 8px;
  padding: 10px 12px;
  box-shadow: 0 12px 32px rgba(0, 0, 0, 0.5);
}
.fc-head { display: flex; align-items: center; gap: 8px; }
.fc-cat {
  flex-shrink: 0;
  padding: 1px 7px;
  border-radius: 4px;
  font-size: 10.5px;
  color: #0b131d;
  font-weight: 600;
}
.fc-cat.mini { font-size: 10px; padding: 0 5px; }
.fc-name { font-size: 14px; font-weight: 700; color: #ffffff; word-break: break-all; }
.fc-close {
  margin-left: auto;
  width: 20px;
  height: 20px;
  flex-shrink: 0;
  border: none;
  border-radius: 4px;
  background: transparent;
  color: #6c7a8c;
  font-size: 14px;
  cursor: pointer;
}
.fc-close:hover { background: #16212e; color: #c3cddb; }
.fc-desc {
  margin: 8px 0;
  font-size: 11.5px;
  line-height: 1.7;
  color: #8fa0b5;
}
.fc-rel-title { font-size: 11.5px; font-weight: 600; color: #9fb0c4; margin-bottom: 4px; }
.fc-rel-row {
  display: flex;
  align-items: center;
  gap: 5px;
  padding: 4px 0;
  font-size: 11.5px;
}
.fc-rel-arrow { width: 12px; flex-shrink: 0; color: #4b9bff; text-align: center; }
.fc-rel-name { flex: 1; min-width: 0; color: #dbe6f2; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.fc-rel-tag { flex-shrink: 0; font-size: 10.5px; }
.fc-rel-empty { font-size: 11px; color: #6c7a8c; padding: 4px 0; }

.src-list { display: flex; flex-direction: column; gap: 8px; }
.src-row { font-size: 11.5px; }
.src-top { display: flex; align-items: baseline; justify-content: space-between; margin-bottom: 3px; }
.src-name { color: #c3cddb; }
.src-num { color: #6c7a8c; }
.src-bar { height: 6px; border-radius: 3px; background: #101b28; overflow: hidden; }
.src-fill { height: 100%; border-radius: 3px; background: linear-gradient(90deg, #1e5bd6, #4b9bff); }

.meta-list { display: flex; flex-direction: column; gap: 6px; }
.meta-row {
  display: flex;
  justify-content: space-between;
  gap: 8px;
  font-size: 11.5px;
  color: #6c7a8c;
}
.meta-row b { color: #c3cddb; font-weight: 500; text-align: right; }
.meta-tip {
  margin-top: 10px;
  padding: 8px 10px;
  border-radius: 6px;
  background: #101b28;
  border: 1px solid #1b2a3a;
  font-size: 11px;
  line-height: 1.7;
  color: #8fa0b5;
}
</style>
