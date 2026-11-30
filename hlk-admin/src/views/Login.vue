<template>
  <div class="login-page">
    <div class="glow glow-a"></div>
    <div class="glow glow-b"></div>

    <section class="login-card">
      <div class="brand-row">
        <div class="brand-logo">青</div>
        <div>
          <h1>青囊智答</h1>
          <p>中医慢病知识库 · 后台管理</p>
        </div>
      </div>

      <div class="divider"></div>

      <h2>登录管理后台</h2>
      <p class="sub">请输入管理员账号，登录后可管理知识库、用户与系统参数。</p>

      <el-form class="login-form" @submit.prevent="doLogin">
        <el-form-item>
          <el-input
            v-model="form.username"
            size="large"
            placeholder="管理员账号"
            autocomplete="username"
            @keyup.enter="doLogin"
          >
            <template #prefix><el-icon><User /></el-icon></template>
          </el-input>
        </el-form-item>
        <el-form-item>
          <el-input
            v-model="form.password"
            size="large"
            type="password"
            show-password
            placeholder="登录密码"
            autocomplete="current-password"
            @keyup.enter="doLogin"
          >
            <template #prefix><el-icon><Lock /></el-icon></template>
          </el-input>
        </el-form-item>

        <div v-if="errorText" class="error-text">{{ errorText }}</div>

        <button class="login-btn" type="button" :disabled="loading" @click="doLogin">
          <span v-if="loading" class="spinner"></span>
          {{ loading ? '正在登录…' : '登录' }}
        </button>
      </el-form>

      <div class="login-foot">
        <span>青囊智答 · 知识库管理</span>
        <span class="dot"></span>
        <span>本地部署</span>
      </div>
    </section>
  </div>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { User, Lock } from '@element-plus/icons-vue'
import http, { TOKEN_KEY, USER_KEY } from '@/api/http'

const router = useRouter()
const loading = ref(false)
const errorText = ref('')
const form = reactive({ username: 'admin', password: '' })

async function doLogin() {
  if (loading.value) return
  errorText.value = ''
  if (!form.username.trim()) {
    errorText.value = '请输入管理员账号'
    return
  }
  if (!form.password) {
    errorText.value = '请输入登录密码'
    return
  }

  loading.value = true
  try {
    const data = await http.post('/auth/login', {
      username: form.username.trim(),
      password: form.password
    })
    if (!data?.token) throw new Error('登录响应缺少令牌')
    localStorage.setItem(TOKEN_KEY, data.token)
    localStorage.setItem(USER_KEY, JSON.stringify({
      id: data.id,
      username: data.username,
      realName: data.realName,
      role: data.role
    }))
    ElMessage.success(`欢迎回来，${data.realName || data.username}`)
    router.push('/hlk/dashboard')
  } catch (err) {
    errorText.value = err?.response?.data?.message || '登录失败，请稍后重试'
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.login-page {
  position: relative;
  min-height: 100vh;
  display: grid;
  place-items: center;
  overflow: hidden;
  background:
    radial-gradient(circle at 20% 20%, rgba(37, 123, 101, 0.28), transparent 38%),
    radial-gradient(circle at 80% 80%, rgba(30, 79, 120, 0.35), transparent 42%),
    #0b131d;
  padding: 24px;
  box-sizing: border-box;
}

.glow {
  position: absolute;
  border-radius: 50%;
  filter: blur(70px);
  opacity: 0.55;
  pointer-events: none;
}
.glow-a {
  width: 320px;
  height: 320px;
  left: -80px;
  top: -50px;
  background: rgba(35, 140, 113, 0.28);
}
.glow-b {
  width: 420px;
  height: 420px;
  right: -120px;
  bottom: -120px;
  background: rgba(45, 103, 160, 0.32);
}

.login-card {
  position: relative;
  z-index: 2;
  width: 420px;
  max-width: 100%;
  box-sizing: border-box;
  padding: 32px 34px 24px;
  border-radius: 18px;
  background: rgba(255, 255, 255, 0.97);
  box-shadow: 0 24px 70px rgba(0, 0, 0, 0.38), 0 0 0 1px rgba(255, 255, 255, 0.08);
}

.brand-row {
  display: flex;
  align-items: center;
  gap: 13px;
}
.brand-logo {
  width: 46px;
  height: 46px;
  border-radius: 12px;
  display: grid;
  place-items: center;
  background: linear-gradient(145deg, #227d64, #105544);
  color: #fff;
  font-size: 19px;
  font-weight: 700;
  box-shadow: 0 8px 20px rgba(22, 104, 83, 0.26);
}
.brand-row h1 {
  margin: 0;
  font-size: 20px;
  line-height: 1.3;
  color: #14221d;
  letter-spacing: 1px;
}
.brand-row p {
  margin: 4px 0 0;
  font-size: 12px;
  color: #77857f;
  letter-spacing: 0.4px;
}

.divider {
  height: 1px;
  margin: 22px 0 20px;
  background: linear-gradient(90deg, rgba(34, 125, 100, 0.38), rgba(34, 125, 100, 0.04));
}

h2 {
  margin: 0;
  font-size: 18px;
  color: #1a2b26;
  font-weight: 600;
}
.sub {
  margin: 7px 0 22px;
  font-size: 12.5px;
  line-height: 1.7;
  color: #7b8882;
}

.login-form :deep(.el-form-item) {
  margin-bottom: 14px;
}
.login-form :deep(.el-input__wrapper) {
  height: 44px;
  border-radius: 9px;
  box-shadow: 0 0 0 1px #e2e8e5 inset;
  background: #fafcfb;
}
.login-form :deep(.el-input__wrapper.is-focus) {
  box-shadow: 0 0 0 1px #25826a inset, 0 0 0 3px rgba(37, 130, 106, 0.09);
}
.login-form :deep(.el-input__inner) {
  font-size: 13.5px;
}
.login-form :deep(.el-input__prefix) {
  color: #8b9a94;
}

.error-text {
  margin: -2px 0 12px;
  padding: 8px 11px;
  border-radius: 7px;
  background: #fff2f0;
  border: 1px solid #ffd4cc;
  color: #c34232;
  font-size: 12.5px;
}

.login-btn {
  width: 100%;
  height: 45px;
  margin-top: 4px;
  border: none;
  border-radius: 9px;
  background: linear-gradient(135deg, #227d64, #11604d);
  color: #fff;
  font-size: 14px;
  font-weight: 600;
  letter-spacing: 1px;
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  transition: transform 0.15s, box-shadow 0.15s, filter 0.15s;
  box-shadow: 0 9px 22px rgba(21, 101, 80, 0.24);
}
.login-btn:hover:not(:disabled) {
  transform: translateY(-1px);
  filter: brightness(1.04);
  box-shadow: 0 12px 26px rgba(21, 101, 80, 0.3);
}
.login-btn:disabled {
  opacity: 0.65;
  cursor: default;
}

.spinner {
  width: 14px;
  height: 14px;
  border-radius: 50%;
  border: 2px solid rgba(255, 255, 255, 0.4);
  border-top-color: #fff;
  animation: spin 0.8s linear infinite;
}
@keyframes spin { to { transform: rotate(360deg); } }

.login-foot {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  margin-top: 24px;
  color: #9aa6a1;
  font-size: 11.5px;
}
.dot {
  width: 3px;
  height: 3px;
  border-radius: 50%;
  background: #b7c2bd;
}
</style>
