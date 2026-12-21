<template>
  <div>
    <router-link :to="`/meet?id=${$route.query.id}`">&larr; 返回场地</router-link>
    <div class="panel form">
      <div class="eyebrow">CAMPUS STUDY / TURBOROOM</div>
      <h1>确认预约</h1>
      <p class="muted">{{ info?.meetTitle }}</p>
      <div class="notice">{{ $route.query.day }} / {{ $route.query.time }}</div>

      <div v-if="error" class="notice error" role="alert" tabindex="-1" ref="errorRef">{{ error }}</div>
      <p v-if="loadingInfo" role="status">正在核对场地和预约时段…</p>
      <div v-if="loadError" class="notice error" role="alert">
        <p>{{ loadError }}</p>
        <button type="button" :disabled="loadingInfo" @click="loadInfo">重新核对预约信息</button>
      </div>

      <p class="muted">每个账号每次预约占用一个名额；团体人数仅用于场地容量咨询。</p>
      <button v-if="error.includes('约满') || error.includes('候补')" type="button" :disabled="submitting" @click="joinWaitlist">加入本时段候补</button>
      <SeatPicker v-if="info" v-model="seatNo" :meet-id="route.query.id" :day="route.query.day" :time="route.query.time" />
      <form @submit.prevent="handleSubmit">
        <div v-for="f in joinFields" :key="f[0]" class="field">
          <label :for="'f-' + f[0]">{{ f[1] }} *</label>
          <input
            :id="'f-' + f[0]"
            :type="f[2] === 'tel' ? 'tel' : 'text'"
            v-model="form[f[0]]"
            required
            :pattern="f[2] === 'tel' ? '1[0-9]{10}' : undefined"
          >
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
          :disabled="submitting || loadingInfo || !info || !!loadError"
        >
          {{ submitting ? '提交中...' : '提交预约' }}
        </SpecularButton>
      </form>
    </div>
  </div>
</template>

<script setup>
import SeatPicker from '../../components/SeatPicker.vue'
import { ref, reactive, onMounted, nextTick } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { api } from '../../api/request'
import { useToast } from '../../composables/useToast'
import { joinFields, parseJson, buildPayload } from '../../composables/useHelpers'

const route = useRoute()
const router = useRouter()
const { toast } = useToast()

const seatNo=ref(0)
const info = ref(null)
const loadingInfo = ref(true)
const loadError = ref('')
const form = reactive({ name: '', phone: '' })
const error = ref('')
const submitting = ref(false)
const errorRef = ref(null)
const requestId = ref(crypto.randomUUID())

async function loadInfo() {
  if (!route.query.id || !route.query.day || !route.query.time) {
    loadingInfo.value = false
    loadError.value = '预约链接不完整，请返回场地页面重新选择日期和时段。'
    return
  }
  loadingInfo.value = true
  loadError.value = ''
  try {
    info.value = await api('/meet/detail/for/join', {
      meetId: route.query.id,
      day: route.query.day,
      time: route.query.time
    })
    if (!info.value) throw new Error('未找到可预约的场地，请返回场地页面重新选择。')
    if (info.value) {
      const myForms = parseJson(info.value.myForms, [])
      for (const f of myForms) {
        if (form[f.mark] !== undefined && !form[f.mark]) form[f.mark] = f.val
      }
    }
  } catch (e) { loadError.value = e.message }
  finally { loadingInfo.value = false }
}
onMounted(loadInfo)

async function joinWaitlist() {
  if (submitting.value || loadingInfo.value || loadError.value || !info.value) return
  submitting.value = true
  try {
    await api('/meet/waitlist', { meetId: route.query.id, day: route.query.day, time: route.query.time })
    toast('已加入候补，可在我的预约查看进度'); router.push('/bookings')
  } catch (e) { error.value = e.message } finally { submitting.value = false }
}

async function handleSubmit() {
  if (submitting.value || loadingInfo.value || loadError.value || !info.value) return
  error.value = ''
  submitting.value = true
  try {
    const input = {
      meetId: route.query.id,
      day: route.query.day,
      time: route.query.time,
      requestId: requestId.value,
      seatNo: seatNo.value,
      ...buildPayload(joinFields, form)
    }

    const result = await api('/meet/join', input)
    if (!result?.bookingId) throw new Error('未收到预约凭证，请保留当前页面重试。')
    toast('预约已保存')
    router.push('/booking?id=' + result.bookingId)
  } catch (e) {
    error.value = e.message
    await nextTick()
    errorRef.value?.focus()
  } finally {
    submitting.value = false
  }
}
</script>
