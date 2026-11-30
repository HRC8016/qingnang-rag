<template>
  <div class="dash">
    <!-- 概览头 -->
    <section class="hero">
      <div class="hero-left">
        <div class="hero-badge">知识库模块</div>
        <h2 class="hero-title">知识库概览</h2>
        <p class="hero-desc">
          实时统计本地知识库的文档规模、索引状态与同步趋势，数据来源于 MySQL 台账与 AnythingLLM 工作区。
        </p>
      </div>
      <div class="hero-right">
        <div class="hero-time">统计时间</div>
        <div class="hero-stamp">{{ updatedAt }}</div>
      </div>
    </section>

    <!-- 指标卡 -->
    <section class="stat-row">
      <div class="stat-card" v-for="item in statCards" :key="item.key">
        <div class="stat-ico" :style="{ background: item.bg, color: item.color }">
          <el-icon><component :is="item.icon" /></el-icon>
        </div>
        <div class="stat-body">
          <div class="stat-num">{{ item.value }}</div>
          <div class="stat-label">{{ item.label }}</div>
          <div class="stat-extra">{{ item.extra }}</div>
        </div>
      </div>
    </section>

    <!-- 双图 -->
    <section class="chart-row">
      <div class="card half">
        <div class="card-head">
          <span>知识源文档分布</span>
          <span class="head-sub">共 {{ sourceDist.length }} 个知识源</span>
        </div>
        <div class="src-list">
          <div class="src-item" v-for="s in sourceDist" :key="s.name">
            <div class="src-top">
              <span class="src-name">{{ s.name }}</span>
              <span class="src-num">
                <b>{{ s.total }}</b> 份
                <em>（已索引 {{ s.indexed || 0 }}）</em>
              </span>
            </div>
            <div class="bar-wrap">
              <div class="bar" :style="{ width: barWidth(s.total) }"></div>
            </div>
          </div>
        </div>
      </div>

      <div class="card half">
        <div class="card-head">
          <span>文档状态占比</span>
          <span class="head-sub">按台账状态统计</span>
        </div>
        <div ref="statusRef" class="chart-box"></div>
      </div>
    </section>

    <!-- 趋势 -->
    <section class="card">
      <div class="card-head">
        <span>同步时间分布</span>
        <span class="head-sub">最近 10 个有同步记录的日期</span>
      </div>
      <div ref="trendRef" class="chart-box tall"></div>
    </section>

    <!-- 最近入库 -->
    <section class="card">
      <div class="card-head">
        <span>最近入库文档</span>
        <span class="head-sub">最新 8 条台账记录</span>
      </div>
      <el-table :data="recent" size="small" :border="false" style="width: 100%">
        <el-table-column prop="title" label="文档名称" min-width="260" show-overflow-tooltip />
        <el-table-column prop="sourceName" label="所属知识源" width="140" />
        <el-table-column label="文档状态" width="100" align="center">
          <template #default="{ row }">
            <span class="pill" :class="statusClass(row.docStatus)">{{ row.docStatus }}</span>
          </template>
        </el-table-column>
        <el-table-column label="索引状态" width="100" align="center">
          <template #default="{ row }">
            <span class="pill" :class="row.indexStatus === '已索引' ? 'good' : 'wait'">
              {{ row.indexStatus }}
            </span>
          </template>
        </el-table-column>
        <el-table-column prop="lastSyncAt" label="最近同步时间" width="180" align="center" />
      </el-table>
    </section>
  </div>
</template>

<script setup>
import { ref, onMounted, onBeforeUnmount, nextTick } from 'vue'
import * as echarts from 'echarts'
import { Document, CircleCheck, Clock, FolderOpened } from '@element-plus/icons-vue'
import {
  getStats, getSourceDistribution, getStatusDistribution, getSyncTrend, getRecentDocs
} from '@/api/kb'

const stats = ref({ docTotal: 0, indexed: 0, pending: 0, failed: 0, sourceCount: 0 })
const sourceDist = ref([])
const statusDist = ref([])
const trend = ref([])
const recent = ref([])
const updatedAt = ref('--')
const statusRef = ref(null)
const trendRef = ref(null)
let statusChart = null
let trendChart = null

const statCards = ref([])

function refreshStatCards() {
  const s = stats.value
  statCards.value = [
    {
      key: 'total', label: '文档总数', value: s.docTotal,
      icon: Document, color: '#2f6fd6', bg: '#ecf3ff',
      extra: `覆盖 ${s.sourceCount} 个知识源`
    },
    {
      key: 'indexed', label: '已索引', value: s.indexed,
      icon: CircleCheck, color: '#2f9e44', bg: '#eaf7ee',
      extra: s.docTotal ? `索引率 ${Math.round(s.indexed * 100 / s.docTotal)}%` : '暂无数据'
    },
    {
      key: 'pending', label: '待同步', value: s.pending,
      icon: Clock, color: '#d98600', bg: '#fdf3e3',
      extra: s.failed ? `另有 ${s.failed} 份同步失败` : '无失败记录'
    },
    {
      key: 'source', label: '知识源数', value: s.sourceCount,
      icon: FolderOpened, color: '#5b6b8c', bg: '#eef1f6',
      extra: '对应 AnythingLLM 工作区'
    }
  ]
}

function barWidth(v) {
  const max = Math.max(...sourceDist.value.map((x) => Number(x.total) || 0), 1)
  const pct = Math.max(4, Math.round((Number(v) || 0) * 100 / max))
  return pct + '%'
}

function statusClass(s) {
  if (s === '同步成功') return 'good'
  if (s === '同步失败') return 'bad'
  return 'wait'
}

function renderStatusChart() {
  if (!statusRef.value) return
  if (!statusChart) statusChart = echarts.init(statusRef.value)
  const colors = { 同步成功: '#67c23a', 待同步: '#e6a23c', 同步失败: '#f56c6c' }
  const data = statusDist.value.map((x) => ({
    name: x.docStatus,
    value: Number(x.total) || 0,
    itemStyle: { color: colors[x.docStatus] || '#7c8ba1' }
  }))
  statusChart.setOption({
    tooltip: { trigger: 'item', formatter: '{b}：{c} 份（{d}%）' },
    legend: {
      bottom: 0, itemWidth: 8, itemHeight: 8, icon: 'circle',
      textStyle: { fontSize: 12, color: '#5a6572' }
    },
    series: [{
      type: 'pie',
      radius: ['46%', '68%'],
      center: ['50%', '44%'],
      avoidLabelOverlap: true,
      label: { show: true, formatter: '{d}%', fontSize: 12, color: '#4a5568' },
      labelLine: { length: 8, length2: 8 },
      data
    }]
  })
}

function renderTrendChart() {
  if (!trendRef.value) return
  if (!trendChart) trendChart = echarts.init(trendRef.value)
  const days = trend.value.map((x) => x.dt)
  const nums = trend.value.map((x) => Number(x.total) || 0)
  trendChart.setOption({
    grid: { left: 40, right: 20, top: 20, bottom: 28 },
    tooltip: { trigger: 'axis', formatter: '{b}<br/>同步 {c} 份' },
    xAxis: {
      type: 'category', data: days.length ? days : ['暂无数据'],
      axisLine: { lineStyle: { color: '#e3e8f0' } },
      axisLabel: { color: '#8a95a5', fontSize: 12 },
      axisTick: { show: false }
    },
    yAxis: {
      type: 'value',
      splitLine: { lineStyle: { color: '#f0f3f7' } },
      axisLabel: { color: '#8a95a5', fontSize: 12 }
    },
    series: [{
      type: 'line',
      smooth: true,
      symbol: 'circle',
      symbolSize: 7,
      data: nums.length ? nums : [0],
      lineStyle: { width: 2, color: '#2f6fd6' },
      itemStyle: { color: '#2f6fd6' },
      areaStyle: {
        color: new echarts.graphic.LinearGradient(0, 0, 0, 1, [
          { offset: 0, color: 'rgba(47,111,214,0.22)' },
          { offset: 1, color: 'rgba(47,111,214,0.02)' }
        ])
      }
    }]
  })
}

function resizeCharts() {
  statusChart && statusChart.resize()
  trendChart && trendChart.resize()
}

async function loadAll() {
  try {
    const [s, sd, std, tr, rc] = await Promise.all([
      getStats(), getSourceDistribution(), getStatusDistribution(), getSyncTrend(10), getRecentDocs(8)
    ])
    stats.value = s || {}
    sourceDist.value = sd || []
    statusDist.value = std || []
    trend.value = tr || []
    recent.value = rc || []
    const d = new Date()
    updatedAt.value = `${d.getMonth() + 1}月${d.getDate()}日 ${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`
    refreshStatCards()
    await nextTick()
    renderStatusChart()
    renderTrendChart()
  } catch (e) {
    refreshStatCards()
  }
}

onMounted(() => {
  refreshStatCards()
  loadAll()
  window.addEventListener('resize', resizeCharts)
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', resizeCharts)
  statusChart && statusChart.dispose()
  trendChart && trendChart.dispose()
})
</script>

<style scoped>
.dash {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

/* ---------- 头部 ---------- */
.hero {
  display: flex;
  justify-content: space-between;
  align-items: center;
  background: #fff;
  border: 1px solid #e9edf4;
  border-radius: 10px;
  padding: 18px 22px;
}
.hero-badge {
  display: inline-block;
  font-size: 12px;
  color: #2f6fd6;
  background: #ecf3ff;
  border-radius: 10px;
  padding: 1px 8px;
  margin-bottom: 8px;
}
.hero-title {
  margin: 0 0 6px;
  font-size: 21px;
  font-weight: 700;
  color: #1f2d3d;
}
.hero-desc {
  margin: 0;
  font-size: 13px;
  color: #8a95a5;
  line-height: 22px;
  max-width: 760px;
}
.hero-right {
  text-align: right;
}
.hero-time {
  font-size: 12px;
  color: #a3adbd;
}
.hero-stamp {
  font-size: 14px;
  color: #4a5568;
  margin-top: 2px;
}

/* ---------- 指标卡 ---------- */
.stat-row {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 12px;
}
.stat-card {
  position: relative;
  background: #fff;
  border: 1px solid #e9edf4;
  border-radius: 10px;
  padding: 16px 18px;
  display: flex;
  align-items: center;
  gap: 14px;
}
.stat-ico {
  width: 44px;
  height: 44px;
  border-radius: 10px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 20px;
  flex: none;
}
.stat-body {
  flex: 1;
  min-width: 0;
}
.stat-num {
  font-size: 24px;
  font-weight: 700;
  color: #1f2d3d;
  line-height: 30px;
}
.stat-label {
  font-size: 13px;
  color: #7c8798;
}
.stat-extra {
  font-size: 11px;
  color: #a3adbd;
  margin-top: 2px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

/* ---------- 卡片通用 ---------- */
.card {
  background: #fff;
  border: 1px solid #e9edf4;
  border-radius: 10px;
  padding: 14px 18px 18px;
}
.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 14px;
  font-weight: 600;
  color: #1f2d3d;
  padding-bottom: 12px;
  border-bottom: 1px solid #f2f5f9;
  margin-bottom: 14px;
}
.head-sub {
  font-size: 12px;
  font-weight: 400;
  color: #a3adbd;
}
.chart-row {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
}
.chart-box {
  height: 230px;
  width: 100%;
}
.chart-box.tall {
  height: 210px;
}

/* ---------- 知识源条形 ---------- */
.src-list {
  display: flex;
  flex-direction: column;
  gap: 14px;
  padding-top: 4px;
}
.src-top {
  display: flex;
  justify-content: space-between;
  align-items: baseline;
  margin-bottom: 6px;
}
.src-name {
  font-size: 13px;
  color: #3d4b61;
}
.src-num {
  font-size: 12px;
  color: #8a95a5;
}
.src-num b {
  font-size: 15px;
  color: #2f6fd6;
  margin-right: 2px;
}
.src-num em {
  font-style: normal;
  color: #a3adbd;
}
.bar-wrap {
  height: 8px;
  background: #f0f3f8;
  border-radius: 4px;
  overflow: hidden;
}
.bar {
  height: 100%;
  border-radius: 4px;
  background: linear-gradient(90deg, #4a86e8, #7fb0f5);
  transition: width 0.4s ease;
}

/* ---------- 状态胶囊 ---------- */
.pill {
  display: inline-block;
  padding: 1px 8px;
  border-radius: 10px;
  font-size: 12px;
  line-height: 20px;
}
.pill.good {
  color: #2f9e44;
  background: #eaf7ee;
}
.pill.wait {
  color: #d98600;
  background: #fdf3e3;
}
.pill.bad {
  color: #d64545;
  background: #fdecec;
}
</style>
