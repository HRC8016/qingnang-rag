<template>
  <div class="dev-page">
    <section class="filter-bar">
      <div class="filter-row">
        <span class="fl">设备编码</span>
        <el-input v-model="keyword" placeholder="请输入编码 / 型号名称" clearable style="width: 240px" />
        <el-button @click="reset">重置</el-button>
        <el-button type="primary" @click="doSearch">搜索</el-button>
        <div class="filter-right">
          <el-button v-if="canWrite" type="primary" plain :icon="Plus" @click="openCreate">新增型号</el-button>
          <el-button :icon="Refresh" :loading="loading" @click="load">刷新</el-button>
        </div>
      </div>
    </section>

    <section class="card">
      <div class="card-head">
        <div class="head-left">
          <span class="head-title">设备型号</span>
          <span class="head-sub">共 {{ filtered.length }} 个型号 · 对应问答页「设备型号」下拉选项</span>
        </div>
      </div>

      <el-table :data="filtered" v-loading="loading" style="width: 100%">
        <el-table-column prop="code" label="设备编码" width="170">
          <template #default="{ row }">
            <span class="code">{{ row.code }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="name" label="型号名称" min-width="200" />
        <el-table-column prop="remark" label="备注" min-width="220" show-overflow-tooltip>
          <template #default="{ row }">
            <span :class="{ muted: !row.remark }">{{ row.remark || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="createdAt" label="创建时间" width="200" align="center">
          <template #default="{ row }">
            <span class="time-text">{{ row.createdAt }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="160" align="center">
          <template #default="{ row }">
            <a v-if="canWrite" class="op edit" @click="openEdit(row)">编辑</a>
            <a v-if="canWrite" class="op del" @click="remove(row)">删除</a>
          </template>
        </el-table-column>
      </el-table>
    </section>

    <el-dialog v-model="dialogVisible" :title="editing ? '编辑设备型号' : '新增设备型号'" width="480px">
      <el-form :model="form" label-width="96px">
        <el-form-item label="设备编码" required>
          <el-input v-model="form.code" placeholder="例如：HL-TCM-03" maxlength="32" />
        </el-form-item>
        <el-form-item label="型号名称" required>
          <el-input v-model="form.name" placeholder="例如：智能脉诊仪" maxlength="40" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input
            v-model="form.remark"
            type="textarea"
            :rows="2"
            maxlength="120"
            show-word-limit
            placeholder="选填，例如：门诊脉象采集使用"
          />
        </el-form-item>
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
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Refresh } from '@element-plus/icons-vue'
import { getDevicesDetail, createDevice, updateDevice, deleteDevice } from '@/api/kb'
import { canWriteKb } from '@/auth'

const canWrite = computed(() => canWriteKb())

const list = ref([])
const loading = ref(false)
const saving = ref(false)
const keyword = ref('')
const appliedKeyword = ref('')
const dialogVisible = ref(false)
const editing = ref(null)
const form = ref({ code: '', name: '', remark: '' })

const filtered = computed(() => {
  const kw = appliedKeyword.value.trim().toLowerCase()
  if (!kw) return list.value
  return list.value.filter((d) =>
    String(d.code).toLowerCase().includes(kw) || String(d.name).includes(kw)
  )
})

function doSearch() {
  appliedKeyword.value = keyword.value.trim()
  const kw = appliedKeyword.value
  ElMessage.success(kw ? `已按“${kw}”筛选，共 ${filtered.value.length} 条` : `已显示全部 ${list.value.length} 条设备型号`)
}

async function load() {
  loading.value = true
  try {
    list.value = (await getDevicesDetail()) || []
  } catch (e) {
    ElMessage.error('设备型号加载失败')
  } finally {
    loading.value = false
  }
}

function reset() {
  keyword.value = ''
  appliedKeyword.value = ''
  ElMessage.success(`已重置，当前显示全部 ${list.value.length} 条设备型号`)
}

function openCreate() {
  editing.value = null
  form.value = { code: '', name: '', remark: '' }
  dialogVisible.value = true
}

function openEdit(row) {
  editing.value = row
  form.value = { code: row.code, name: row.name, remark: row.remark || '' }
  dialogVisible.value = true
}

async function save() {
  if (!form.value.code.trim() || !form.value.name.trim()) {
    ElMessage.warning('设备编码与型号名称都不能为空')
    return
  }
  saving.value = true
  try {
    if (editing.value) {
      await updateDevice(editing.value.id, { ...form.value })
      ElMessage.success('已保存')
    } else {
      await createDevice({ ...form.value })
      ElMessage.success('型号已新增')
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
    await ElMessageBox.confirm(`确认删除型号「${row.name}」？`, '删除设备型号', {
      type: 'warning', confirmButtonText: '确认删除', cancelButtonText: '取消'
    })
  } catch { return }
  try {
    await deleteDevice(row.id)
    ElMessage.success('已删除')
    await load()
  } catch (e) {
    ElMessage.error(e?.message || '删除失败')
  }
}

onMounted(load)
</script>

<style scoped>
.dev-page {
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
.code {
  font-family: Consolas, Menlo, monospace;
  font-size: 12px;
  color: #2f6fd6;
}
.muted {
  color: #a3adbd;
}
.time-text {
  font-size: 12px;
  color: #5a6572;
  white-space: nowrap;
}
.op {
  font-size: 13px;
  margin: 0 8px;
  cursor: pointer;
  text-decoration: none;
}
.op.edit { color: #2f6fd6; }
.op.del { color: #e04848; }
.op:hover { text-decoration: underline; }
</style>
