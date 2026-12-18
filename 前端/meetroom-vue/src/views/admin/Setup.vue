<template>
  <div>
    <div class="eyebrow">CAMPUS STUDY / TURBOROOM</div>
    <h1>内容设置</h1>

    <div class="actions">
      <button :disabled="submitting" :class="{ primary: key === 'SETUP_CONTENT_ABOUT' }" @click="switchKey('SETUP_CONTENT_ABOUT')">关于我们</button>
      <button :disabled="submitting" :class="{ primary: key === 'SETUP_YS' }" @click="switchKey('SETUP_YS')">用户使用协议</button>
    </div>

    <div class="panel form">
      <div v-if="error" class="notice error" role="alert">{{ error }}</div>
      <p v-if="loading" role="status">正在加载内容…</p>
      <button v-if="loadError" type="button" :disabled="loading || submitting" @click="loadContent">重新加载内容</button>
      <form @submit.prevent="handleSave">
        <fieldset class="form-fields" :disabled="loading || !loaded || submitting">
        <div class="field">
          <label>{{ key === 'SETUP_YS' ? '用户使用协议' : '关于我们' }} *</label>
          <textarea v-model="content" required></textarea>
        </div>
        <div class="field">
          <label>正文配图地址（每行一张）</label>
          <textarea v-model="images"></textarea>
          <small>可选，图片会展示在正文后。</small>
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
import { ref, computed, watch, onBeforeUnmount } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { api } from '../../api/request'
import { useToast } from '../../composables/useToast'
import { parseJson, parseContent } from '../../composables/useHelpers'

const route = useRoute()
const router = useRouter()
const { toast } = useToast()

const key = computed(() => route.query.key === 'SETUP_YS' ? 'SETUP_YS' : 'SETUP_CONTENT_ABOUT')
const content = ref('')
const images = ref('')
const original = ref([])
const error = ref('')
const submitting = ref(false)
const loading = ref(false), loaded = ref(false), loadError = ref(false)
let version = 0

function switchKey(k) {
  router.push({ path: '/admin/setup', query: { key: k } })
}

async function loadContent() {
  const request = ++version
  const requestedKey = key.value
  loading.value = true
  loaded.value = false
  loadError.value = false
  error.value = ''
  content.value = images.value = ''
  original.value = []
  try {
    const r = await api('/setup/get', { key: requestedKey }, 'admin')
    if (request !== version) return
    const arr = parseJson(r, [])
    original.value = Array.isArray(arr) ? arr : []
    content.value = original.value.filter(n => n.type === 'text').map(n => n.val).join('\n\n')
    images.value = original.value.filter(n => n.type === 'img').map(n => n.val).join('\n')
    loaded.value = true
  } catch (e) {
    if (request === version) { error.value = e.message; loadError.value = true }
  } finally {
    if (request === version) loading.value = false
  }
}

async function handleSave() {
  if (submitting.value || loading.value || !loaded.value) return
  const request = version
  const savedKey = key.value
  error.value = ''
  submitting.value = true
  try {
    const result = parseContent(content.value, images.value, original.value)
    await api('/admin/setup/set', { key: savedKey, content: JSON.stringify(result) })
    if (request === version) { original.value = result; toast('内容已保存') }
  } catch (e) {
    if (request === version) error.value = e.message
  } finally {
    submitting.value = false
  }
}

watch(key, loadContent, { immediate: true })
onBeforeUnmount(() => { version++ })
</script>
<style scoped>
.form-fields { border: 0; margin: 0; padding: 0; min-width: 0; }
</style>
