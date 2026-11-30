<template>
  <div class="graph-page" ref="pageRef">
    <!-- 顶部工具栏 -->
    <div class="graph-toolbar">
      <div class="toolbar-left">
        <span class="tb-badge">图谱可视化</span>
        <el-input
          v-model="keyword"
          class="kw-input"
          placeholder="搜索节点（可空格分隔多个词）"
          clearable
          @keyup.enter="applySearch"
          @clear="resetSearch"
        />
        <el-select v-model="hops" class="hops-select">
          <el-option label="1跳" value="1" />
          <el-option label="2跳" value="2" />
          <el-option label="全部" value="0" />
        </el-select>
        <el-button type="primary" size="small" @click="applySearch">搜索</el-button>
        <el-button size="small" @click="resetSearch">重置</el-button>
      </div>
      <div class="toolbar-right">
        <span class="stat-line">{{ displayNodes.length }}节点·{{ displayEdges.length }}关系</span>
        <el-button size="small" @click="loadGraph">刷新图谱</el-button>
        <el-button
          v-if="canRebuild"
          size="small"
          type="warning"
          plain
          :loading="rebuilding"
          @click="rebuild"
        >
          重建图谱
        </el-button>
        <el-button size="small" @click="toggleFull">全屏</el-button>
      </div>
    </div>

    <!-- 文档模式横幅 -->
    <div v-if="docTitle" class="doc-banner">
      <el-icon class="doc-ico"><Document /></el-icon>
      <span class="doc-label">当前查看文档</span>
      <span class="doc-name">{{ docTitle }}</span>
      <span class="doc-stat">{{ nodes.length }}节点 · {{ edges.length }}关系</span>
      <button type="button" class="doc-back" @click="backToFull">返回全图</button>
    </div>

    <!-- 主体：图例 + 画布 + 详情面板 -->
    <div class="graph-body">
      <aside class="legend-panel">
        <div class="legend-title">图例筛选</div>
        <div
          v-for="c in categoryList"
          :key="c.name"
          class="legend-item"
          :class="{ off: !c.visible }"
          @click="toggleCategory(c.name)"
        >
          <span class="dot" :style="{ background: c.color }"></span>
          <span class="legend-name">{{ c.name }}</span>
          <span class="legend-count">{{ c.count }}</span>
        </div>

        <div class="legend-title rel-title">关系类型</div>
        <div v-for="r in relationList" :key="r.name" class="rel-item">
          <span class="rel-line" :style="{ background: r.color }"></span>
          <span class="legend-name">{{ r.name }}</span>
          <span class="legend-count">{{ r.count }}</span>
        </div>

        <div class="legend-title meta-title">图谱概况</div>
        <div class="meta-row"><span>构建时间</span><b>{{ stats.builtAt || '--' }}</b></div>
        <div class="meta-row"><span>解析文档</span><b>{{ stats.docCount || 0 }} 篇</b></div>
      </aside>

      <div class="canvas-wrap">
        <div ref="chartRef" class="graph-canvas"></div>

        <!-- 空状态 -->
        <div v-if="nodes.length === 0" class="graph-empty">
          <div class="empty-icon">🕸</div>
          <div class="empty-title">还没有构建知识图谱</div>
          <div class="empty-desc">
            将从「知识库源文档」中抽取疾病、证型、症状、方剂、中药、穴位等实体及其关系
          </div>
          <el-button type="primary" :loading="rebuilding" @click="rebuild">
            一键构建图谱
          </el-button>
        </div>

        <!-- 搜索无结果 -->
        <div v-else-if="displayNodes.length === 0" class="graph-empty">
          <div class="empty-icon">🔍</div>
          <div class="empty-title">没有匹配到节点</div>
          <div class="empty-desc">换个关键词试试，例如“肝阳上亢”“天麻”“胸痛”</div>
          <el-button size="small" @click="resetSearch">返回全图</el-button>
        </div>
      </div>

      <aside class="detail-panel">
        <template v-if="selected">
          <div class="dp-head">
            <span class="dp-title">节点信息</span>
            <button type="button" class="dp-close" title="关闭" @click="clearSelection">×</button>
          </div>
          <div class="dp-name-row">
            <span class="dp-cat" :style="{ background: catColor(selected.category) }">{{ selected.category }}</span>
            <span class="dp-name">{{ selected.name }}</span>
          </div>
          <div class="dp-desc">
            {{ selected.description || '该节点暂无描述。' }}
          </div>
          <div class="dp-meta">
            <div class="dp-meta-row"><span>类型</span><b>{{ selected.category }}</b></div>
            <div class="dp-meta-row"><span>来源文档</span><b class="ellip">{{ selected.docTitle || '--' }}</b></div>
            <div class="dp-meta-row"><span>来源知识库</span><b>{{ selected.workspace || '--' }}</b></div>
            <div class="dp-meta-row"><span>重要度</span><b>{{ selected.weight || 1 }}</b></div>
          </div>
          <div class="dp-rel-title">关联节点 {{ related.length }}</div>
          <div class="dp-rel-list">
            <div
              v-for="(r, i) in related"
              :key="i"
              class="dp-rel-row"
              @click="jumpToNode(r.id)"
            >
              <span class="rel-arrow">{{ r.direction === '出' ? '→' : '←' }}</span>
              <span class="dp-cat mini" :style="{ background: catColor(r.category) }">{{ r.category }}</span>
              <span class="rel-name ellip">{{ r.name }}</span>
              <span class="rel-tag" :style="{ color: relColor(r.relation) }">{{ r.relation }}</span>
            </div>
            <div v-if="related.length === 0" class="dp-rel-empty">该节点暂无关联。</div>
          </div>
        </template>

        <template v-else>
          <div class="dp-head">
            <span class="dp-title">图谱说明</span>
          </div>
          <div class="dp-tip">
            点击任意节点即可聚焦放大，并在这里查看它的类型、描述与全部关联节点。
          </div>
          <div class="dp-tip">
            图谱数据由「知识库源文档」按规则抽取（关键词、常见表现、代表方、组成、饮食、穴位、治法），
            文档有更新时点击「重建图谱」即可刷新。
          </div>
          <div class="dp-example-title">试试点击这些节点</div>
          <div class="dp-example-list">
            <button
              v-for="n in hotNodes"
              :key="n.id"
              type="button"
              class="dp-example"
              @click="jumpToNode(n.id)"
            >
              <span class="dp-cat mini" :style="{ background: catColor(n.category) }">{{ n.category }}</span>
              <span class="ellip">{{ n.name }}</span>
            </button>
          </div>
        </template>
      </aside>
    </div>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted, onBeforeUnmount, nextTick } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import * as echarts from 'echarts'
import { ElMessage } from 'element-plus'
import { Document } from '@element-plus/icons-vue'
import { getGraphOverview, getGraphNode, rebuildGraph } from '@/api/kb'
import { canWriteKb } from '@/auth'

const route = useRoute()
const router = useRouter()
const canRebuild = canWriteKb()
const docTitle = ref(String(route.query.doc || ''))

const pageRef = ref(null)
const chartRef = ref(null)
let chart = null

const nodes = ref([])
const edges = ref([])
const stats = ref({})
const keyword = ref('')
const hops = ref('1')
const searchedTerms = ref([])
const rebuilding = ref(false)
const selected = ref(null)
const related = ref([])

/* ---------------- 分类与配色 ---------------- */

const CATEGORY_META = {
  疾病: { color: '#ff6b6b' },
  证型: { color: '#ffb84d' },
  症状: { color: '#58a6ff' },
  方剂: { color: '#b07cff' },
  中药: { color: '#4ecb8f' },
  食物: { color: '#ffd166' },
  穴位: { color: '#38c8d8' },
  治法: { color: '#9aa7b8' }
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

const visibleCats = ref({})

function catColor(category) {
  return CATEGORY_META[category]?.color || '#9aa7b8'
}

function relColor(relation) {
  return RELATION_COLORS[relation] || '#5b6b80'
}

function toggleCategory(name) {
  visibleCats.value[name] = !visibleCats.value[name]
  renderChart()
}

const categoryList = computed(() => {
  const countMap = {}
  nodes.value.forEach((n) => {
    countMap[n.category] = (countMap[n.category] || 0) + 1
  })
  return Object.keys(CATEGORY_META)
    .filter((c) => countMap[c])
    .map((c) => ({
      name: c,
      color: CATEGORY_META[c].color,
      count: countMap[c],
      visible: visibleCats.value[c] !== false
    }))
})

const relationList = computed(() => {
  const countMap = {}
  edges.value.forEach((e) => {
    countMap[e.relation] = (countMap[e.relation] || 0) + 1
  })
  return Object.keys(countMap)
    .sort((a, b) => countMap[b] - countMap[a])
    .slice(0, 8)
    .map((r) => ({ name: r, count: countMap[r], color: relColor(r) }))
})

/* ---------------- 过滤逻辑 ---------------- */

function bfsFrom(seedIds, depth) {
  const map = new Map(nodes.value.map((n) => [n.id, n]))
  const adj = new Map()
  edges.value.forEach((e) => {
    if (!adj.has(e.sourceId)) adj.set(e.sourceId, [])
    if (!adj.has(e.targetId)) adj.set(e.targetId, [])
    adj.get(e.sourceId).push(e.targetId)
    adj.get(e.targetId).push(e.sourceId)
  })
  const keep = new Set(seedIds)
  let frontier = new Set(seedIds)
  for (let step = 0; step < depth; step++) {
    const next = new Set()
    frontier.forEach((id) => {
      ;(adj.get(id) || []).forEach((nb) => {
        if (!keep.has(nb)) {
          next.add(nb)
          keep.add(nb)
        }
      })
    })
    frontier = next
  }
  return keep
}

const displayNodes = computed(() => {
  let list = nodes.value.filter((n) => visibleCats.value[n.category] !== false)
  if (searchedTerms.value.length > 0) {
    const terms = searchedTerms.value
    const matched = list
      .filter((n) => terms.every((t) => n.name.includes(t)))
      .map((n) => n.id)
    if (matched.length === 0) return []
    const depth = Number(hops.value)
    if (depth > 0) {
      const keep = bfsFrom(matched, depth)
      return list.filter((n) => keep.has(n.id))
    }
  }
  return list
})

const displayEdges = computed(() => {
  const keep = new Set(displayNodes.value.map((n) => n.id))
  return edges.value.filter((e) => keep.has(e.sourceId) && keep.has(e.targetId))
})

const hotNodes = computed(() => {
  const hot = ['高血压', '糖尿病', '冠心病', '肝阳上亢证', '半夏白术天麻汤', '天麻钩藤饮']
  return nodes.value.filter((n) => hot.includes(n.name)).slice(0, 6)
})

/* ---------------- 图谱渲染 ---------------- */

function sizeOf(n) {
  const base = 10 + Math.min(n.weight || 1, 30) * 0.9
  return Math.min(base, 38)
}

function buildOption() {
  const nodeList = displayNodes.value
  const edgeList = displayEdges.value
  const selectedId = selected.value ? selected.value.id : null

  // 选中节点时：邻居高亮，其余节点/关系淡出，选中节点放大
  let neighborSet = null
  if (selectedId != null) {
    neighborSet = new Set()
    edgeList.forEach((e) => {
      if (e.sourceId === selectedId) neighborSet.add(e.targetId)
      if (e.targetId === selectedId) neighborSet.add(e.sourceId)
    })
  }

  const data = nodeList.map((n) => {
    const isSelected = n.id === selectedId
    const isNeighbor = neighborSet && neighborSet.has(n.id)
    const dimmed = selectedId != null && !isSelected && !isNeighbor
    return {
      id: n.id,
      name: n.name,
      category: n.category,
      description: n.description,
      docTitle: n.docTitle,
      workspace: n.workspace,
      weight: n.weight || 1,
      symbolSize: isSelected ? 56 : sizeOf(n),
      itemStyle: {
        color: catColor(n.category),
        opacity: dimmed ? 0.12 : 1,
        shadowBlur: isSelected ? 24 : 0,
        shadowColor: 'rgba(255,255,255,0.5)'
      },
      label: {
        show: isSelected || (n.weight || 1) >= 3,
        color: '#dbe6f2',
        fontSize: isSelected ? 13 : 10,
        position: 'bottom',
        distance: 4
      }
    }
  })

  const links = edgeList.map((e) => {
    const incident = selectedId == null || e.sourceId === selectedId || e.targetId === selectedId
    return {
      source: e.sourceId,
      target: e.targetId,
      relation: e.relation,
      sourceName: nodeList.find((n) => n.id === e.sourceId)?.name || e.sourceId,
      targetName: nodeList.find((n) => n.id === e.targetId)?.name || e.targetId,
      lineStyle: {
        color: relColor(e.relation),
        opacity: selectedId == null ? 0.55 : incident ? 0.95 : 0.05,
        width: selectedId != null && incident ? 2 : 1,
        curveness: 0.08
      }
    }
  })

  return {
    backgroundColor: 'transparent',
    tooltip: {
      backgroundColor: '#0f1a28',
      borderColor: '#2a3b52',
      textStyle: { color: '#dbe6f2', fontSize: 12 },
      formatter: (p) => {
        if (p.dataType === 'edge') {
          return `<b style="color:#9ec7f5">${p.data.sourceName}</b><br/>
                  <span style="color:#ffb84d">— ${p.data.relation} —</span><br/>
                  <b style="color:#9ec7f5">${p.data.targetName}</b>`
        }
        return `<b style="color:#fff;font-size:13px">${p.data.name}</b><br/>
                <span style="color:${catColor(p.data.category)}">${p.data.category}</span>
                ${p.data.description ? `<br/><span style="color:#8fa0b5">${p.data.description.slice(0, 60)}…</span>` : ''}`
      }
    },
    animationDurationUpdate: 500,
    series: [
      {
        type: 'graph',
        layout: 'force',
        roam: true,
        draggable: true,
        data,
        links,
        force: {
          repulsion: 300,
          edgeLength: [50, 150],
          gravity: 0.08,
          friction: 0.25,
          layoutAnimation: true
        },
        emphasis: {
          focus: 'adjacency',
          lineStyle: { width: 2.5, opacity: 1 },
          itemStyle: { shadowBlur: 20, shadowColor: 'rgba(255,255,255,0.35)' },
          label: { show: true, color: '#ffffff', fontSize: 11 }
        },
        blur: {
          itemStyle: { opacity: 0.1 },
          lineStyle: { opacity: 0.05 },
          label: { show: false }
        },
        edgeSymbol: ['none', 'arrow'],
        edgeSymbolSize: 6,
        lineStyle: { opacity: 0.55 }
      }
    ]
  }
}

function renderChart() {
  if (!chart) return
  chart.setOption(buildOption(), true)
}

function initChart() {
  if (!chartRef.value) return
  chart = echarts.init(chartRef.value)
  chart.on('click', (params) => {
    if (params.dataType === 'node') {
      selectNode(params.data.id)
    }
  })
  chart.getZr().on('click', (e) => {
    if (!e.target) {
      clearSelection()
    }
  })
  chart.setOption(buildOption())
}

function focusChart() {
  if (!chart || !selected.value) return
  const idx = displayNodes.value.findIndex((n) => n.id === selected.value.id)
  if (idx < 0) return
  chart.dispatchAction({ type: 'focusNodeAdjacency', seriesIndex: 0, dataIndex: idx, focusScope: 'adjacency' })
}

function clearSelection() {
  selected.value = null
  related.value = []
  if (chart) {
    chart.dispatchAction({ type: 'unfocusNodeAdjacency', seriesIndex: 0 })
  }
  renderChart()
}

/* ---------------- 数据交互 ---------------- */

async function selectNode(id) {
  const node = nodes.value.find((n) => n.id === id)
  if (!node) return
  selected.value = node
  renderChart()
  nextTick(focusChart)
  try {
    const detail = await getGraphNode(id)
    if (!detail) return
    if (detail.node && selected.value && selected.value.id === id) {
      selected.value = { ...selected.value, ...detail.node }
    }
    related.value = detail.related || []
  } catch {
    related.value = []
  }
}

function jumpToNode(id) {
  selectNode(id)
}

async function loadGraph() {
  try {
    const params = {}
    if (docTitle.value) params.doc = docTitle.value
    const data = await getGraphOverview(params)
    nodes.value = data.nodes || []
    edges.value = data.edges || []
    stats.value = data.stats || {}
    const catSet = {}
    nodes.value.forEach((n) => {
      if (visibleCats.value[n.category] === undefined) catSet[n.category] = true
    })
    visibleCats.value = { ...visibleCats.value, ...catSet }
    // 文档模式下过滤掉的类别不显示在图例里，直接重置可见性
    Object.keys(visibleCats.value).forEach((k) => {
      if (!nodes.value.some((n) => n.category === k)) delete visibleCats.value[k]
    })
    renderChart()
  } catch {
    // 拦截器已提示
  }
}

/** 文档模式：返回全图 */
function backToFull() {
  docTitle.value = ''
  searchedTerms.value = []
  keyword.value = ''
  clearSelection()
  router.replace({ path: '/hlk/graph' })
  loadGraph()
}

async function rebuild() {
  if (rebuilding.value) return
  rebuilding.value = true
  try {
    const result = await rebuildGraph()
    ElMessage.success(`图谱重建完成：${result.nodeCount} 个节点、${result.edgeCount} 条关系`)
    await loadGraph()
  } catch {
    // 拦截器已提示
  } finally {
    rebuilding.value = false
  }
}

function applySearch() {
  const terms = keyword.value
    .trim()
    .split(/\s+/)
    .filter(Boolean)
  if (terms.length === 0) {
    resetSearch()
    return
  }
  searchedTerms.value = terms
  const matches = nodes.value.filter((n) => terms.every((t) => n.name.includes(t)))
  if (matches.length === 0) {
    renderChart()
    return
  }
  renderChart()
  // 命中唯一节点时直接打开详情，体验对齐参考图
  if (matches.length === 1 && Number(hops.value) > 0) {
    selectNode(matches[0].id)
  }
}

function resetSearch() {
  keyword.value = ''
  searchedTerms.value = []
  clearSelection()
  renderChart()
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
  chart?.resize()
}

/* ---------------- 生命周期 ---------------- */

onMounted(async () => {
  await loadGraph()
  await nextTick()
  initChart()
  window.addEventListener('resize', onResize)
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', onResize)
  chart?.dispose()
  chart = null
})
</script>

<style scoped>
.graph-page {
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 0;
  gap: 10px;
}

/* ---------------- 文档模式横幅 ---------------- */
.doc-banner {
  flex-shrink: 0;
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 8px 12px;
  border-radius: 8px;
  background: #16273a;
  border: 1px solid #24405f;
  color: #cfe0f5;
  font-size: 12.5px;
}
.doc-ico { color: #4b9bff; }
.doc-label { color: #8fa0b5; }
.doc-name {
  max-width: 460px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-weight: 600;
  color: #e6ecf5;
}
.doc-stat { color: #8fa0b5; margin-left: auto; }
.doc-back {
  height: 26px;
  padding: 0 10px;
  border: 1px solid #2f6ea8;
  border-radius: 5px;
  background: transparent;
  color: #9ec7f5;
  font-size: 12px;
  cursor: pointer;
}
.doc-back:hover { background: #1e3a5f; }

/* ---------------- 工具栏 ---------------- */
.graph-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-shrink: 0;
  flex-wrap: wrap;
}
.toolbar-left {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}
.toolbar-right {
  display: flex;
  align-items: center;
  gap: 8px;
}
.tb-badge {
  font-size: 15px;
  font-weight: 600;
  color: var(--hlk-text);
}
.kw-input { width: 240px; }
.hops-select { width: 88px; }
.stat-line {
  font-size: 12px;
  color: var(--hlk-text-sub);
  white-space: nowrap;
}

/* ---------------- 主体 ---------------- */
.graph-body {
  flex: 1;
  min-height: 0;
  display: flex;
  gap: 10px;
  border-radius: 10px;
  overflow: hidden;
  background: #0b131d;
}

.legend-panel {
  width: 168px;
  flex-shrink: 0;
  padding: 12px 10px;
  overflow-y: auto;
  background: #0b131d;
  border-right: 1px solid #18232f;
}
.legend-title {
  font-size: 12px;
  font-weight: 600;
  color: #9fb0c4;
  margin-bottom: 8px;
}
.legend-title.rel-title,
.legend-title.meta-title { margin-top: 16px; }
.legend-item {
  display: flex;
  align-items: center;
  gap: 7px;
  height: 26px;
  padding: 0 6px;
  border-radius: 5px;
  cursor: pointer;
  user-select: none;
}
.legend-item:hover { background: #131f2c; }
.legend-item.off { opacity: 0.35; }
.dot {
  width: 9px;
  height: 9px;
  border-radius: 50%;
  flex-shrink: 0;
}
.legend-name {
  flex: 1;
  min-width: 0;
  font-size: 12px;
  color: #c3cddb;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.legend-count {
  font-size: 11px;
  color: #6c7a8c;
}
.rel-item {
  display: flex;
  align-items: center;
  gap: 7px;
  height: 22px;
  padding: 0 6px;
}
.rel-line {
  width: 14px;
  height: 2px;
  border-radius: 1px;
  flex-shrink: 0;
}
.meta-row {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 6px;
  padding: 2px 6px;
  font-size: 11.5px;
  color: #6c7a8c;
}
.meta-row b { color: #c3cddb; font-weight: 500; }

.canvas-wrap {
  position: relative;
  flex: 1;
  min-width: 0;
  background:
    radial-gradient(1200px 600px at 50% 40%, rgba(38, 76, 138, 0.16), transparent 60%),
    #0b131d;
}
.graph-canvas {
  position: absolute;
  inset: 0;
}
.graph-empty {
  position: absolute;
  inset: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 10px;
  pointer-events: auto;
  text-align: center;
  padding: 20px;
}
.empty-icon { font-size: 40px; }
.empty-title { font-size: 15px; font-weight: 600; color: #c3cddb; }
.empty-desc { font-size: 12.5px; color: #6c7a8c; max-width: 420px; line-height: 1.7; }

/* ---------------- 详情面板 ---------------- */
.detail-panel {
  width: 336px;
  flex-shrink: 0;
  display: flex;
  flex-direction: column;
  background: #0d1622;
  border-left: 1px solid #18232f;
  overflow-y: auto;
}
.dp-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px 14px 8px;
}
.dp-title {
  font-size: 13.5px;
  font-weight: 600;
  color: #e6ecf5;
}
.dp-close {
  width: 22px;
  height: 22px;
  border: none;
  border-radius: 5px;
  background: transparent;
  color: #6c7a8c;
  font-size: 16px;
  cursor: pointer;
}
.dp-close:hover { background: #16212e; color: #c3cddb; }

.dp-name-row {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 4px 14px 10px;
}
.dp-cat {
  flex-shrink: 0;
  padding: 2px 8px;
  border-radius: 4px;
  font-size: 11px;
  color: #0b131d;
  font-weight: 600;
}
.dp-cat.mini {
  padding: 1px 6px;
  font-size: 10.5px;
}
.dp-name {
  font-size: 17px;
  font-weight: 700;
  color: #ffffff;
  word-break: break-all;
}
.dp-desc {
  margin: 0 14px 10px;
  padding: 9px 11px;
  border-radius: 6px;
  background: #101b28;
  border: 1px solid #1b2a3a;
  font-size: 12.5px;
  line-height: 1.7;
  color: #a9b8ca;
}
.dp-meta {
  margin: 0 14px 12px;
  border-radius: 6px;
  background: #101b28;
  border: 1px solid #1b2a3a;
  padding: 4px 10px;
}
.dp-meta-row {
  display: flex;
  gap: 10px;
  padding: 5px 0;
  font-size: 12px;
  color: #6c7a8c;
  border-bottom: 1px dashed #1b2a3a;
}
.dp-meta-row:last-child { border-bottom: none; }
.dp-meta-row span { width: 64px; flex-shrink: 0; }
.dp-meta-row b { color: #c3cddb; font-weight: 500; word-break: break-all; }

.dp-rel-title {
  padding: 0 14px 6px;
  font-size: 12.5px;
  font-weight: 600;
  color: #9fb0c4;
}
.dp-rel-list { padding: 0 8px 14px; }
.dp-rel-row {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 7px 6px;
  border-radius: 6px;
  cursor: pointer;
  user-select: none;
}
.dp-rel-row:hover { background: #131f2c; }
.rel-arrow {
  width: 14px;
  flex-shrink: 0;
  text-align: center;
  color: #4b9bff;
  font-size: 13px;
}
.rel-name {
  flex: 1;
  min-width: 0;
  font-size: 12.5px;
  color: #dbe6f2;
}
.rel-tag {
  flex-shrink: 0;
  max-width: 74px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 11px;
}
.dp-rel-empty {
  padding: 10px 6px;
  font-size: 12px;
  color: #6c7a8c;
}
.ellip {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.dp-tip {
  margin: 0 14px 10px;
  padding: 9px 11px;
  border-radius: 6px;
  background: #101b28;
  border: 1px solid #1b2a3a;
  font-size: 12px;
  line-height: 1.7;
  color: #8fa0b5;
}
.dp-example-title {
  padding: 0 14px 8px;
  font-size: 12.5px;
  font-weight: 600;
  color: #9fb0c4;
}
.dp-example-list { padding: 0 8px 14px; }
.dp-example {
  display: flex;
  align-items: center;
  gap: 7px;
  width: 100%;
  padding: 7px 6px;
  border: none;
  border-radius: 6px;
  background: transparent;
  color: #dbe6f2;
  font-size: 12.5px;
  text-align: left;
  cursor: pointer;
}
.dp-example:hover { background: #131f2c; }
.dp-example .ellip { flex: 1; min-width: 0; }
</style>
