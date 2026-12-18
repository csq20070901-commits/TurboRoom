<template>
  <AuthShell>
    <h2 class="auth-title">管理员登录</h2>
    <p class="auth-desc">使用管理账户进入后台。</p>

    <div v-if="error" class="auth-notice" role="alert" tabindex="-1" ref="errorRef">{{ error }}</div>

    <form class="auth-form" @submit.prevent="handleLogin">
      <div class="auth-field">
        <label class="auth-label" for="admin-account">账号 <span class="req">*</span></label>
        <input
          id="admin-account"
          name="name"
          class="auth-input"
          type="text"
          v-model="form.name"
          required
          minlength="5"
          maxlength="30"
          autocomplete="username"
          placeholder="请输入管理员账号"
        >
      </div>

      <div class="auth-field">
        <label class="auth-label" for="admin-password">密码 <span class="req">*</span></label>
        <div class="auth-input-wrap">
          <input
            id="admin-password"
            name="password"
            class="auth-input auth-input--password"
            :type="showPassword ? 'text' : 'password'"
            v-model="form.password"
            required
            minlength="5"
            maxlength="30"
            autocomplete="current-password"
            placeholder="请输入密码"
          >
          <button type="button" class="auth-eye" :aria-label="showPassword ? '隐藏密码' : '显示密码'" @click="showPassword = !showPassword">
            <svg v-if="showPassword" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round">
              <path d="M3 3l18 18" />
              <path d="M10.6 10.7A3 3 0 0 0 13.3 13.4" />
              <path d="M9.9 5.2A9.8 9.8 0 0 1 12 5c5.5 0 9 7 9 7a15.7 15.7 0 0 1-2.3 3.2M6.6 6.7A15.9 15.9 0 0 0 3 12s3.5 7 9 7a9.6 9.6 0 0 0 4.2-.9" />
            </svg>
            <svg v-else viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round">
              <path d="M3 12s3.5-7 9-7 9 7 9 7-3.5 7-9 7-9-7-9-7z" />
              <circle cx="12" cy="12" r="3" />
            </svg>
          </button>
        </div>
      </div>

      <div class="auth-field">
        <label class="auth-label" for="admin-captcha">验证码 <span class="req">*</span></label>
        <div class="captcha-row">
          <input id="admin-captcha" v-model="form.captchaCode" name="captchaCode" class="auth-input captcha-input" required minlength="5" maxlength="5" autocomplete="off" autocapitalize="none" spellcheck="false" placeholder="请输入验证码" :disabled="submitting">
          <button type="button" class="captcha-refresh" :disabled="captchaLoading || submitting" aria-label="刷新验证码" @click="loadCaptcha">
            <img v-if="captchaImage" :src="captchaImage" alt="图形验证码" width="160" height="52">
            <span v-else>{{ captchaLoading ? '加载中…' : '点击重试' }}</span>
          </button>
        </div>
        <p class="captcha-hint" aria-live="polite">{{ captchaError || '大小写字母与数字混合，输入不区分大小写；2 分钟有效。' }}</p>
      </div>

      <button type="submit" class="auth-submit" :disabled="submitting || captchaLoading || !form.captchaId">
        {{ submitting ? '登录中...' : '登录管理端' }}
      </button>
    </form>

    <p class="auth-switch">学生用户？<router-link to="/login">前往学生登录</router-link></p>
  </AuthShell>
</template>

<script setup>
import { ref, reactive, nextTick, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { api } from '../../api/request'
import { useUserStore } from '../../stores/user'
import AuthShell from '../../components/AuthShell.vue'

const router = useRouter()
const userStore = useUserStore()

const form = reactive({ name: '', password: '', captchaId: '', captchaCode: '' })
const error = ref('')
const submitting = ref(false)
const showPassword = ref(false)
const errorRef = ref(null)

const captchaImage = ref('')
const captchaLoading = ref(false)
const captchaError = ref('')

async function loadCaptcha() {
  if (captchaLoading.value) return
  captchaLoading.value = true
  captchaError.value = ''
  captchaImage.value = ''
  form.captchaId = ''
  form.captchaCode = ''
  try {
    const r = await api('/admin/captcha', {})
    if (!r?.captchaId || !r?.image?.startsWith('data:image/png;base64,')) throw new Error('验证码加载失败，请点击重试')
    form.captchaId = r.captchaId
    captchaImage.value = r.image
  } catch (e) {
    captchaError.value = e.message || '验证码加载失败，请点击重试'
  } finally {
    captchaLoading.value = false
  }
}
onMounted(loadCaptcha)

async function handleLogin() {
  if (submitting.value || captchaLoading.value || !form.captchaId) return
  error.value = ''
  submitting.value = true
  try {
    const r = await api('/admin/login', form)
    userStore.login('admin', r)
    router.push('/admin')
  } catch (e) {
    error.value = e.message
    await loadCaptcha()
    await nextTick()
    errorRef.value?.focus()
  } finally {
    submitting.value = false
  }
}
</script>
<style scoped>
.captcha-row { display: flex; gap: 12px; align-items: center; }
.captcha-input { flex: 1; min-width: 0; text-transform: none; }
.captcha-refresh { width: 160px; height: 52px; flex-shrink: 0; padding: 0; overflow: hidden; border: 1px solid #cbd5e1; border-radius: 10px; background: #eff6ff; color: #2563eb; cursor: pointer; }
.captcha-refresh img { display: block; width: 100%; height: 100%; }
.captcha-refresh:focus-visible { outline: 3px solid #93c5fd; outline-offset: 2px; }
.captcha-refresh:disabled { cursor: wait; opacity: .65; }
.captcha-hint { margin: 8px 0 0; font-size: 12px; line-height: 1.6; color: #64748b; }
@media (max-width: 400px) { .captcha-row { gap: 8px; } .captcha-refresh { width: 120px; } }
</style>
