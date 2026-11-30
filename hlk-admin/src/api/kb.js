import http from './http'

export const getSources = () => http.get('/kb/sources')

export const getDocuments = (params) => http.get('/kb/documents', { params })

export const syncDoc = (id) => http.post(`/kb/documents/${id}/sync`)

export const batchSync = (ids) => http.post('/kb/documents/batch-sync', { ids })

export const delDoc = (id) => http.delete(`/kb/documents/${id}`)

export const batchDelete = (ids) => http.post('/kb/documents/batch-delete', { ids })

export const getStats = () => http.get('/kb/stats/overview')

export const uploadDoc = (formData) =>
  http.post('/kb/documents/upload', formData, { timeout: 120000 })

export const startInitSync = () => http.post('/kb/documents/init-sync')

export const getInitSyncStatus = () => http.get('/kb/documents/init-sync/status')

export const getSourceDistribution = () => http.get('/kb/stats/source-distribution')
export const getStatusDistribution = () => http.get('/kb/stats/status-distribution')
export const getSyncTrend = (days = 7) => http.get('/kb/stats/trend', { params: { days } })
export const getRecentDocs = (limit = 8) => http.get('/kb/stats/recent-documents', { params: { limit } })

/** 导出 Excel（拿二进制流，前端自行触发保存，避免浏览器下载拦截） */
export const exportDocuments = (params) =>
  http.get('/kb/documents/export', { params, responseType: 'blob', timeout: 60000 })

/** 后端直接写盘导出，返回 { path, fileName, rows } */
export const exportDocumentsLocal = (params) =>
  http.get('/kb/documents/export-local', { params, timeout: 60000 })

/** 在资源管理器中定位导出文件 */
export const revealExportFile = (path) => http.post('/kb/documents/reveal', { path })

/** 编辑文档台账（别名 / 类型） */
export const updateDocument = (id, data) => http.put(`/kb/documents/${id}`, data)

export const getSourceDetail = () => http.get('/kb/sources/detail')
export const createSource = (name) => http.post('/kb/sources', { name })
export const updateSource = (id, data) => http.put(`/kb/sources/${id}`, data)
export const deleteSource = (id) => http.delete(`/kb/sources/${id}`)

export const getTagsDetail = () => http.get('/kb/tags/detail')
export const createTag = (data) => http.post('/kb/tags', data)
export const updateTag = (id, data) => http.put(`/kb/tags/${id}`, data)
export const deleteTag = (id) => http.delete(`/kb/tags/${id}`)

export const getDevicesDetail = () => http.get('/kb/device-models/detail')
export const createDevice = (data) => http.post('/kb/device-models', data)
export const updateDevice = (id, data) => http.put(`/kb/device-models/${id}`, data)
export const deleteDevice = (id) => http.delete(`/kb/device-models/${id}`)

/* ---------------- 系统管理 ---------------- */
export const getSystemOverview = () => http.get('/kb/system/overview')
export const getUsers = () => http.get('/kb/system/users')
export const createUser = (data) => http.post('/kb/system/users', data)
export const updateUser = (id, data) => http.put(`/kb/system/users/${id}`, data)
export const deleteUser = (id) => http.delete(`/kb/system/users/${id}`)
export const getSettings = () => http.get('/kb/system/settings')
export const saveSettings = (data) => http.put('/kb/system/settings', data)
export const getSyncLogs = (limit = 20) => http.get('/kb/system/logs', { params: { limit } })

/* ---------------- 基础设施 ---------------- */
export const getInfraStatus = () => http.get('/kb/infra/status', { timeout: 120000 })

/* ---------------- 报表管理 ---------------- */
export const getReportSummary = () => http.get('/kb/report/summary')

/* ---------------- 测试功能 ---------------- */
export const retrieveTest = (data) => http.post('/kb/test/retrieve', data, { timeout: 120000 })

/* ---------------- 知识图谱 ---------------- */
export const getGraphOverview = (params) => http.get('/kb/graph/overview', { params })
export const getGraphNode = (id) => http.get(`/kb/graph/node/${id}`)
export const searchGraph = (q) => http.get('/kb/graph/search', { params: { q } })
export const rebuildGraph = () => http.post('/kb/graph/rebuild', null, { timeout: 120000 })
