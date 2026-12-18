<template>
  <p v-if="loading" class="panel" role="status">正在加载预约凭证…</p>
  <section v-else-if="loadError" class="panel" role="alert"><h1>预约凭证加载失败</h1><p>{{ loadError }}</p><button type="button" @click="loadDetail">重新加载凭证</button> <router-link to="/bookings">返回我的预约</router-link></section>
  <div v-else-if="data">
    <div class="eyebrow">CAMPUS STUDY / TURBOROOM</div>
    <h1>预约凭证</h1>
    <p class="muted">{{ title }}</p>

    <div class="panel form center">
      <h2>{{ title }}</h2>
      <p>{{ data.meetJoinDay }} / {{ data.meetJoinTime }}</p>
      <span class="chip">{{ statusText(data) }}</span>
      <p v-if="data.seatNo">座位：{{ data.seatNo }} 号</p>

      <template v-if="active && data.meetJoinCode">
        <canvas ref="qrCanvas" class="qr" width="280" height="280"></canvas>
        <p>动态签到码有效期 60 秒，仅向现场管理员出示。</p>
        <button type="button" @click="refreshQr">刷新签到码</button>
        <p v-if="qrError" role="status">{{ qrError }}</p>
      </template>
      <p v-else class="notice">此预约当前状态不可签到。</p>

      <p v-for="f in forms" :key="f.mark">
        {{ f.title }}：<strong>{{ f.val }}</strong>
      </p>

      <div class="actions" style="justify-content:center">
        <button v-if="active && Number(data.meetJoinIsCheck) !== 1" class="danger" @click="handleCancel" :disabled="cancelling">
          {{ cancelling ? '取消中...' : '取消预约' }}
        </button>
        <button @click="handlePrint">打印凭证</button>
      </div>
    </div>
  </div>
  <div v-else class="empty">预约不存在</div>
</template>

<script setup>
import { ref, computed, onMounted, onUnmounted, nextTick } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { api } from '../../api/request'
import { useToast } from '../../composables/useToast'
import { statusText, parseJson } from '../../composables/useHelpers'

const route = useRoute()
const router = useRouter()
const { toast } = useToast()

const data = ref(null)
const loading = ref(true), loadError = ref('')
const cancelling = ref(false)
const qrCanvas = ref(null), qrError = ref('')
let refreshTimer
async function refreshQr() {
  if (!active.value) return
  try {
    const qr = await api('/meet/checkin/token', { id: route.query.id })
    const { drawQrCode } = await import('../../composables/useQrCode.js')
    if (qrCanvas.value) drawQrCode(qrCanvas.value, 'meet=' + qr.token, { size: 280 })
    qrError.value = ''
  } catch(e) { qrError.value = e.message }
}
onUnmounted(() => clearInterval(refreshTimer))

const active = computed(() => data.value && Number(data.value.meetJoinStatus) === 1 && Number(data.value.meetJoinIsCheck) !== 1)
const title = computed(() => data.value?.meetTitle || data.value?.meetJoinMeetTitle || data.value?.meet?.meetTitle || '自习预约')
const forms = computed(() => data.value ? parseJson(data.value.meetJoinForms, []) : [])

async function handleCancel() {
  if (!confirm('确定取消此预约？')) return
  cancelling.value = true
  try {
    await api('/meet/my/join/cancel', { meetJoinId: route.query.id })
    toast('已取消预约')
    router.push('/bookings')
  } catch (e) {
    toast(e.message)
    cancelling.value = false
  }
}

function handlePrint() { window.print() }

async function loadDetail() {
  clearInterval(refreshTimer)
  loading.value = true
  loadError.value = ''
  try {
    data.value = await api('/meet/my/join/detail', { meetJoinId: route.query.id })
    loading.value = false
    await nextTick()
    if (active.value) {
      await refreshQr()
      refreshTimer = setInterval(refreshQr, 45000)
    }
  } catch (e) { loadError.value = e.message }
  finally { loading.value = false }
}
onMounted(loadDetail)
</script>
