<template>
  <div>
    <div class="eyebrow">CAMPUS STUDY / TURBOROOM</div>
    <h1>个人中心</h1>
    <p class="muted">管理个人资料与学习记录。</p>

    <div class="actions">
        <SpecularButton
          size="md"
          :radius="12"
          tint="#1a7a6b"
          :tintOpacity="0.15"
          textColor="#1a7a6b"
          lineColor="#1a7a6b"
          baseColor="#1a7a6b"
          :intensity="0.8"
          :idleIntensity="0.4"
          @click="router.push('/bookings')"
        >
          我的预约
        </SpecularButton>
        <SpecularButton
          size="md"
          :radius="12"
          tint="#1a7a6b"
          :tintOpacity="0.15"
          textColor="#1a7a6b"
          lineColor="#1a7a6b"
          baseColor="#1a7a6b"
          :intensity="0.8"
          :idleIntensity="0.4"
          @click="router.push('/favourites')"
        >
          我的收藏
        </SpecularButton>
        <SpecularButton
          size="md"
          :radius="12"
          tint="#1a7a6b"
          :tintOpacity="0.15"
          textColor="#1a7a6b"
          lineColor="#1a7a6b"
          baseColor="#1a7a6b"
          :intensity="0.8"
          :idleIntensity="0.4"
          @click="router.push('/history')"
        >
          浏览足迹
        </SpecularButton>
        <SpecularButton
          size="md"
          :radius="12"
          tint="#1a7a6b"
          :tintOpacity="0.15"
          textColor="#1a7a6b"
          lineColor="#1a7a6b"
          baseColor="#1a7a6b"
          :intensity="0.8"
          :idleIntensity="0.4"
          @click="router.push('/password')"
        >
          修改密码
        </SpecularButton>
      </div>

      <div class="panel form">
        <h2>个人资料</h2>
        <div v-if="error" class="notice error" role="alert">{{ error }}</div>
        <p v-if="loading" role="status">正在加载个人资料…</p>
        <button v-if="loadError" type="button" :disabled="loading || submitting" @click="loadProfile">重新加载资料</button>
        <form @submit.prevent="handleSave">
          <fieldset class="form-fields" :disabled="loading || !loaded || submitting">
          <div class="field">
            <label for="account">用户名 *</label>
            <input id="account" v-model="form.account" required maxlength="30">
          </div>
          <div class="field">
            <label for="name">昵称 *</label>
            <input id="name" v-model="form.name" required maxlength="30">
          </div>
          <div class="fields">
            <div class="field" v-for="f in userFields" :key="f[0]">
              <label :for="'f-' + f[0]">{{ f[1] }} *</label>
              <select v-if="f[2] === 'select'" :id="'f-' + f[0]" v-model="form[f[0]]" required>
                <option v-for="opt in f[3]" :key="opt" :value="opt">{{ opt }}</option>
              </select>
              <input
                v-else
                :id="'f-' + f[0]"
                :type="f[2]"
                v-model="form[f[0]]"
                required
                :min="f[2] === 'number' ? 1900 : undefined"
                :max="f[2] === 'number' ? 2100 : undefined"
                :minlength="['college', 'major', 'item'].includes(f[0]) ? 2 : undefined"
                :maxlength="f[2] === 'number' ? undefined : 200"
              >
            </div>
          </div>
          <SpecularButton
            class="primary"
            size="lg"
            :radius="14"
            tint="#1a7a6b"
            :tintOpacity="0.2"
            textColor="#ffffff"
            lineColor="#ffffff"
            baseColor="#1a7a6b"
            :intensity="0.9"
            :idleIntensity="0.4"
            type="submit"
            :disabled="submitting || loading || !loaded"
          >
            {{ submitting ? '保存中...' : '保存' }}
          </SpecularButton>
          </fieldset>
        </form>
      </div>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted, onBeforeUnmount } from 'vue'
import { useRouter } from 'vue-router'
import { api } from '../../api/request'
import { useUserStore } from '../../stores/user'
import { useToast } from '../../composables/useToast'
import { userFields, parseJson, buildPayload } from '../../composables/useHelpers'

const router = useRouter()

const userStore = useUserStore()
const { toast } = useToast()

const form = reactive({
  account: '', name: '',
  sex: '', birth: '', college: '', major: '', item: '', year: '', no: ''
})
const error = ref('')
const submitting = ref(false)
const loading = ref(false), loaded = ref(false), loadError = ref(false)
let disposed = false

async function loadProfile() {
  if (loading.value || disposed) return
  loading.value = true
  loaded.value = false
  loadError.value = false
  error.value = ''
  try {
    const r = await api('/passport/my/detail')
    if (disposed) return
    if (!r) throw new Error('未能读取个人资料，请重新登录后重试。')
    form.account = r.userAccount || ''
    form.name = r.userName || ''
    const obj = parseJson(r.userObj, {})
    for (const f of userFields) {
      form[f[0]] = obj[f[0]] || ''
    }
    loaded.value = true
  } catch (e) {
    if (!disposed) { error.value = e.message; loadError.value = true }
  } finally { loading.value = false }
}
onMounted(loadProfile)
onBeforeUnmount(() => { disposed = true })

async function handleSave() {
  if (submitting.value || loading.value || !loaded.value || disposed) return
  error.value = ''
  submitting.value = true
  try {
    const payloadData = buildPayload(userFields, form)
    await api('/passport/my/edit', {
      account: form.account,
      name: form.name,
      ...payloadData
    })
    if (disposed) return
    userStore.updateCustName(form.name, form.account)
    toast('资料已更新')
  } catch (e) {
    if (!disposed) error.value = e.message
  } finally {
    submitting.value = false
  }
}
</script>
<style scoped>
.form-fields { border: 0; margin: 0; padding: 0; min-width: 0; }
</style>
