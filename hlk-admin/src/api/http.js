import axios from 'axios'
import { ElMessage } from 'element-plus'

const TOKEN_KEY = 'qn_admin_token'
const USER_KEY = 'qn_admin_user'

const http = axios.create({
  baseURL: '/api',
  timeout: 15000
})

http.interceptors.request.use((config) => {
  const token = localStorage.getItem(TOKEN_KEY)
  if (token) {
    config.headers = config.headers || {}
    config.headers['X-Admin-Token'] = token
  }
  return config
})

http.interceptors.response.use(
  (res) => res.data,
  (err) => {
    const status = err?.response?.status
    const msg = err?.response?.data?.message || err.message || '请求失败'
    if (status === 401) {
      localStorage.removeItem(TOKEN_KEY)
      localStorage.removeItem(USER_KEY)
      // 登录接口自己处理错误，避免在登录页反复跳转
      if (!err?.config?.url?.includes('/auth/login') && window.location.pathname !== '/login') {
        window.location.href = '/login'
      }
    }
    ElMessage.error(`接口错误：${msg}`)
    return Promise.reject(err)
  }
)

export { TOKEN_KEY, USER_KEY }
export default http
