<template>
  <div class="report-page">
    <!-- 头部 -->
    <section class="hero">
      <div>
        <div class="hero-badge"><el-icon><DataLine /></el-icon> 报表管理</div>
        <div class="hero-title">知识库数据报表</div>
        <div class="hero-desc">按月统计文档入库、知识源维度的索引完成度与文档类型构成，数据实时取自 MySQL 台账。</div>
      </div>
      <div class="hero-right">
        <span class="last-sync">最近同步：{{ metrics.lastSync || '—' }}</span>
        <el-button class="btn-export" type="primary" :icon="Download" :loading="exporting" @click="onExport">导出文档明细</el-button>
      </div>
    </section>

    <!-- 关键指标 -->
    <section class="stat-row">
      <div class="stat-card" v-for="c in cards" :key="c.key">
        <div class="stat-label">{{ c.label }}</div>
        <div class="stat-value">{{ c.value }}<span class="stat-unit">{{ c.unit }}</span></div>
        <div class="stat-extra">{{ c.extra }}</div>
      </div>
    </section>

    <!-- 图表行 -->
    <section class="chart-row">
      <div class="card">
        <div class="card-head">
          <div class="head-left">
            <span class="head-title">月度入库趋势</span>
            <span class="head-sub">按文档创建月份统计</span>
          </div>
        </div>
        <div ref="barRef" class="chart"></div>
      </div>
      <div class="card">
        <div class="card-head">
          <div class="head-left">
            <span class="head-title">文档类型分布</span>
            <span class="head-sub">按文件后缀统计</span>
          </div>
        </div>
        <div ref="pieRef" class="chart"></div>
      </div>
    </section>

    <!-- 知识源报表 -->
    <section class="card">
      <div class="card-head">
        <div class="head-left">
          <span class="head-title">知识源报表</span>
          <span class="head-sub">共 {{ sources.length }} 个知识源</span>
        </div>
        <el-button :icon="Refresh" :loading="loading" @click="load">刷新数据</el-button>
      </div>

      <el-table :data="sources" v-loading="loading" style="width: 100%">
        <el-table-column prop="name" label="知识源" min-width="170">
          <template #default="{ row }">
            <span class="src-ico">📁</span><span class="src-name">{{ row.name }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="total" label="文档数" width="100" align="center" />
        <el-table-column prop="indexed" label="已索引" width="100" align="center" />
        <el-table-column label="待同步 / 失败" width="130" align="center">
          <template #default="{ row }">
            <span class="pending">{{ row.pending || 0 }}</span>
            <span class="slash">/</span>
            <span :class="row.failed ? 'failed' : 'zero'">{{ row.failed || 0 }}</span>
          </template>
        </el-table-column>
        <el-table-column label="索引完成度" min-width="220">
          <template #default="{ row }">
            <el-progress
              :percentage="row.total ? Math.round((row.indexed || 0) * 100 / row.total) : 0"
              :stroke-width="10"
              :color="progressColor(row)"
            />
          </template>
        </el-table-column>
        <el-table-column label="平均体积" width="120" align="center">
          <template #default="{ row }">{{ row.avgSize != null ? row.avgSize + ' KB' : '—' }}</template>
        </el-table-column>
      </el-table>
      <div class="table-foot">导出明细包含「文档名称 / 所属知识源 / 类型 / 大小 / 文档状态 / 索引状态 / 最近同步时间」，最多 10000 行。</div>
    </section>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted, onBeforeUnmount, nextTick } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Refresh, Download, DataLine } from '@element-plus/icons-vue'
import * as echarts from 'echarts'
import { getReportSummary, exportDocumentsLocal, revealExportFile } from '@/api/kb'

const loading = ref(false)
const months = ref([])
const sources = ref([])
const types = ref([])
const metrics = reactive({ total: 0, indexed: 0, avgKb: 0, maxKb: 0, indexRate: 0, thisMonth: 0, lastSync: null })

const barRef = ref(null)
const pieRef = ref(null)
let barChart = null
let pieChart = null

const exporting = ref(false)

function onExport() {
  exporting.value = true
  exportDocumentsLocal({ fileBase: '知识库文档明细' })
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
      ).then(() => { revealExportFile(res.path).catch(() => {}) }).catch(() => {})
    })
    .catch((e) => ElMessage.error('导出失败：' + (e?.message || '未知错误')))
    .finally(() => { exporting.value = false })
}

const cards = computed(() => [
  { key: 't', label: '累计文档', value: metrics.total ?? 0, unit: ' 份', extra: `覆盖 ${sources.value.length} 个知识源` },
  { key: 'm', label: '本月新增', value: metrics.thisMonth ?? 0, unit: ' 份', extra: '按创建时间统计' },
  { key: 'a', label: '平均体积', value: metrics.avgKb ?? 0, unit: ' KB', extra: `最大 ${metrics.maxKb ?? 0} KB` },
  { key: 'i', label: '索引率', value: metrics.indexRate ?? 0, unit: ' %', extra: `已索引 ${metrics.indexed ?? 0} 份` }
])

function progressColor(row) {
  if (row.failed) return '#e6a23c'
  const pct = row.total ? (row.indexed || 0) * 100 / row.total : 0
  return pct >= 100 ? '#2f9e44' : '#2f6fd6'
}

function renderBar() {
  if (!barRef.value) return
  if (!barChart) barChart = echarts.init(barRef.value)
  const labels = months.value.map((x) => x.ym)
  const nums = months.value.map((x) => Number(x.total) || 0)
  barChart.setOption({
    grid: { left: 46, right: 20, top: 24, bottom: 28 },
    tooltip: { trigger: 'axis', formatter: '{b}<br/>入库 {c} 份' },
    xAxis: {
      type: 'category', data: labels.length ? labels : ['暂无数据'],
      axisLine: { lineStyle: { color: '#e3e8f0' } },
      axisLabel: { color: '#8a95a5', fontSize: 12 },
      axisTick: { show: false }
    },
    yAxis: {
      type: 'value', minInterval: 1,
      splitLine: { lineStyle: { color: '#f0f3f7' } },
      axisLabel: { color: '#8a95a5', fontSize: 12 }
    },
    series: [{
      type: 'bar',
      barWidth: 34,
      data: nums.length ? nums : [0],
      itemStyle: {
        borderRadius: [5, 5, 0, 0],
        color: new echarts.graphic.LinearGradient(0, 0, 0, 1, [
          { offset: 0, color: '#63a0ff' },
          { offset: 1, color: '#2f6fd6' }
        ])
      },
      label: { show: true, position: 'top', color: '#4a5568', fontSize: 12 }
    }]
  })
}

function renderPie() {
  if (!pieRef.value) return
  if (!pieChart) pieChart = echarts.init(pieRef.value)
  const palette = { docx: '#2f6fd6', pdf: '#67c23a', txt: '#e6a23c', md: '#b25ddb' }
  const data = types.value.map((x) => ({
    name: x.type || '未知',
    value: Number(x.total) || 0,
    itemStyle: { color: palette[String(x.type).toLowerCase()] || '#7c8ba1' }
  }))
  pieChart.setOption({
    tooltip: { trigger: 'item', formatter: '{b}：{c} 份（{d}%）' },
    legend: { bottom: 0, itemWidth: 8, itemHeight: 8, icon: 'circle', textStyle: { fontSize: 12, color: '#5a6572' } },
    series: [{
      type: 'pie',
      radius: ['46%', '68%'],
      center: ['50%', '44%'],
      label: { show: true, formatter: '{d}%', fontSize: 12, color: '#4a5568' },
      labelLine: { length: 8, length2: 8 },
      data: data.length ? data : [{ name: '暂无数据', value: 0, itemStyle: { color: '#dfe5ee' } }]
    }]
  })
}

function resizeCharts() {
  barChart && barChart.resize()
  pieChart && pieChart.resize()
}

async function load() {
  loading.value = true
  try {
    const res = await getReportSummary()
    months.value = res?.months || []
    sources.value = res?.sources || []
    types.value = res?.types || []
    Object.assign(metrics, res?.metrics || {})
    await nextTick()
    renderBar()
    renderPie()
  } catch (e) {
    ElMessage.error(e?.message || '报表加载失败')
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  load()
  window.addEventListener('resize', resizeCharts)
})
onBeforeUnmount(() => {
  window.removeEventListener('resize', resizeCharts)
  barChart && barChart.dispose()
  pieChart && pieChart.dispose()
})
</script>

<style scoped>
.report-page { display: flex; flex-direction: column; gap: 12px; }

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
.last-sync { font-size: 12px; color: #a3adbd; }
.btn-export {
  display: inline-flex; align-items: center; gap: 6px;
  background: #2f6fd6; color: #fff; font-size: 13px;
  border-radius: 6px; padding: 8px 14px; text-decoration: none;
}
.btn-export:hover { background: #2560c0; }

.stat-row { display: grid; grid-template-columns: repeat(4, 1fr); gap: 12px; }
.stat-card { background: #fff; border: 1px solid #e9edf4; border-radius: 10px; padding: 15px 18px; }
.stat-label { font-size: 12.5px; color: #8a95a5; }
.stat-value { font-size: 24px; font-weight: 600; color: #1f2d3d; line-height: 34px; }
.stat-unit { font-size: 13px; color: #a3adbd; font-weight: 400; margin-left: 2px; }
.stat-extra { font-size: 12px; color: #a3adbd; }

.chart-row { display: grid; grid-template-columns: 1.15fr 1fr; gap: 12px; }
.card { background: #fff; border: 1px solid #e9edf4; border-radius: 10px; padding: 6px 18px 16px; }
.card-head { display: flex; justify-content: space-between; align-items: center; padding: 12px 0 10px; }
.head-left { display: flex; align-items: baseline; gap: 10px; }
.head-title { font-size: 15px; font-weight: 600; color: #1f2d3d; }
.head-sub { font-size: 12px; color: #a3adbd; }
.chart { width: 100%; height: 250px; }

.src-ico { margin-right: 6px; font-size: 14px; }
.src-name { color: #2f6fd6; font-size: 13px; }
.pending { color: #d98600; font-size: 12.5px; }
.slash { color: #c4ccd8; margin: 0 4px; }
.failed { color: #d64545; font-size: 12.5px; }
.zero { color: #a3adbd; font-size: 12.5px; }
.table-foot { margin-top: 12px; font-size: 12px; color: #a3adbd; }
</style>
