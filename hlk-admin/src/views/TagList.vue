<template>
  <div class="tag-page">
    <section class="filter-bar">
      <div class="filter-row">
        <span class="fl">标识名称</span>
        <el-input v-model="keyword" placeholder="请输入标识名称" clearable style="width: 220px" />
        <el-button @click="reset">重置</el-button>
        <el-button type="primary" @click="doSearch">搜索</el-button>
        <div class="filter-right">
          <el-button v-if="canWrite" type="primary" plain :icon="Plus" @click="openCreate">新增标识</el-button>
          <el-button :icon="Refresh" :loading="loading" @click="load">刷新</el-button>
        </div>
      </div>
    </section>

    <section class="card">
      <div class="card-head">
        <div class="head-left">
          <span class="head-title">知识标识</span>
          <span class="head-sub">共 {{ filtered.length }} 个标识 · 用于给知识文档打分类标签</span>
        </div>
      </div>

      <el-table :data="filtered" v-loading="loading" style="width: 100%">
        <el-table-column label="标识名称" min-width="200">
          <template #default="{ row }">
            <span class="tag-pill" :style="pillStyle(row.color)">{{ row.name }}</span>
          </template>
        </el-table-column>
        <el-table-column label="颜色" width="160" align="center">
          <template #default="{ row }">
            <span class="dot" :style="{ background: colorOf(row.color) }"></span>
            <span class="color-text">{{ colorLabel(row.color) }}</span>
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

    <el-dialog v-model="dialogVisible" :title="editing ? '编辑标识' : '新增标识'" width="440px">
      <el-form :model="form" label-width="88px">
        <el-form-item label="标识名称" required>
          <el-input v-model="form.name" placeholder="例如：脾胃湿热证" maxlength="20" show-word-limit />
        </el-form-item>
        <el-form-item label="标识颜色">
          <div class="color-picker">
            <div
              v-for="c in colors"
              :key="c.key"
              class="color-block"
              :class="{ active: form.color === c.key }"
              :style="{ background: c.hex }"
              @click="form.color = c.key"
            >
              <span v-if="form.color === c.key" class="check">✓</span>
            </div>
          </div>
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
import { getTagsDetail, createTag, updateTag, deleteTag } from '@/api/kb'
import { canWriteKb } from '@/auth'

const canWrite = computed(() => canWriteKb())

const colors = [
  { key: 'blue', label: '蓝色', hex: '#2f6fd6' },
  { key: 'green', label: '绿色', hex: '#2f9e44' },
  { key: 'orange', label: '橙色', hex: '#d98600' },
  { key: 'red', label: '红色', hex: '#d64545' },
  { key: 'purple', label: '紫色', hex: '#7b61ff' },
  { key: 'gray', label: '灰色', hex: '#7c8798' }
]

const list = ref([])
const loading = ref(false)
const saving = ref(false)
const keyword = ref('')
const appliedKeyword = ref('')
const dialogVisible = ref(false)
const editing = ref(null)
const form = ref({ name: '', color: 'blue' })

const filtered = computed(() => {
  const kw = appliedKeyword.value.trim()
  return kw ? list.value.filter((t) => String(t.name).includes(kw)) : list.value
})

function doSearch() {
  appliedKeyword.value = keyword.value.trim()
  const kw = appliedKeyword.value
  ElMessage.success(kw ? `已按“${kw}”筛选，共 ${filtered.value.length} 个标识` : `已显示全部 ${list.value.length} 个标识`)
}

function colorOf(key) {
  const c = colors.find((x) => x.key === key)
  return c ? c.hex : '#7c8798'
}
function colorLabel(key) {
  const c = colors.find((x) => x.key === key)
  return c ? c.label : '默认'
}
function pillStyle(key) {
  const hex = colorOf(key)
  return {
    color: hex,
    background: hex + '14',
    border: '1px solid ' + hex + '33'
  }
}

async function load() {
  loading.value = true
  try {
    list.value = (await getTagsDetail()) || []
  } catch (e) {
    ElMessage.error('标识列表加载失败')
  } finally {
    loading.value = false
  }
}

function reset() {
  keyword.value = ''
  appliedKeyword.value = ''
  ElMessage.success(`已重置，当前显示全部 ${list.value.length} 个标识`)
}

function openCreate() {
  editing.value = null
  form.value = { name: '', color: 'blue' }
  dialogVisible.value = true
}

function openEdit(row) {
  editing.value = row
  form.value = { name: row.name, color: row.color || 'blue' }
  dialogVisible.value = true
}

async function save() {
  if (!form.value.name.trim()) {
    ElMessage.warning('请填写标识名称')
    return
  }
  saving.value = true
  try {
    if (editing.value) {
      await updateTag(editing.value.id, { ...form.value })
      ElMessage.success('已保存')
    } else {
      await createTag({ ...form.value })
      ElMessage.success('标识已新增')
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
    await ElMessageBox.confirm(`确认删除标识「${row.name}」？`, '删除标识', {
      type: 'warning', confirmButtonText: '确认删除', cancelButtonText: '取消'
    })
  } catch { return }
  try {
    await deleteTag(row.id)
    ElMessage.success('已删除')
    await load()
  } catch (e) {
    ElMessage.error(e?.message || '删除失败')
  }
}

onMounted(load)
</script>

<style scoped>
.tag-page {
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
.tag-pill {
  display: inline-block;
  padding: 2px 12px;
  border-radius: 12px;
  font-size: 13px;
  line-height: 20px;
}
.dot {
  display: inline-block;
  width: 10px;
  height: 10px;
  border-radius: 50%;
  margin-right: 6px;
  vertical-align: middle;
}
.color-text {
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
  margin: 0 8px;
  cursor: pointer;
  text-decoration: none;
}
.op.edit { color: #2f6fd6; }
.op.del { color: #e04848; }
.op:hover { text-decoration: underline; }
.color-picker {
  display: flex;
  gap: 12px;
  align-items: center;
}
.color-block {
  width: 28px;
  height: 28px;
  border-radius: 8px;
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: center;
  border: 2px solid transparent;
  box-sizing: border-box;
}
.color-block.active {
  border-color: #1f2d3d;
  box-shadow: 0 0 0 2px #fff inset;
}
.check {
  color: #fff;
  font-size: 14px;
  line-height: 1;
}
</style>
