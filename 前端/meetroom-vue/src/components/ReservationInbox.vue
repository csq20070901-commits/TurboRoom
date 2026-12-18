<template>
  <section class="reservation-inbox panel" aria-label="候补与通知">
    <div class="actions"><h2>候补与通知</h2><button type="button" :disabled="busy" @click="load">刷新</button></div>
    <p v-if="error" role="alert">{{ error }}</p>
    <p v-if="busy && !loaded" class="muted" role="status">正在加载候补与通知…</p>
    <h3>我的候补</h3>
    <p v-if="loaded && !error && !waits.length" class="muted">暂无候补记录。场地满额时可在确认预约页加入候补。</p>
    <article v-for="item in waits" :key="item.id" class="inbox-record">
      <strong>{{ item.meetTitle }}</strong><p>{{ String(item.day).slice(0,10) }} / {{ item.slot }} · {{ states[item.state] || item.state }}</p>
      <div class="actions"><button v-if="item.state === 'OFFERED'" :disabled="busy" @click="act('/meet/waitlist/confirm', item.id)">确认候补名额</button><button v-if="['WAITING','OFFERED'].includes(item.state)" :disabled="busy" @click="act('/meet/waitlist/cancel', item.id)">退出候补</button><router-link v-if="item.booking_id" :to="'/booking?id=' + item.booking_id">查看预约</router-link></div>
      <small v-if="item.state === 'OFFERED'">请在 {{ new Date(Number(item.expires_at)).toLocaleString() }} 前确认，逾期释放。</small>
    </article>
    <h3>站内通知</h3><p v-if="loaded && !error && !notifications.length" class="muted">暂无通知。</p>
    <article v-for="item in notifications" :key="item.id" class="inbox-record" :class="{ unread: !item.is_read }"><strong>{{ item.title }}</strong><p>{{ item.body }}</p><div class="actions"><router-link v-if="item.booking_id" :to="'/booking?id=' + item.booking_id">查看预约</router-link><button v-if="!item.is_read" :disabled="busy" @click="act('/notifications/read', item.id)">标为已读</button></div></article>
  </section>
</template>
<script setup>
import { onMounted, onUnmounted, ref } from 'vue'
import { api } from '../api/request'
const waits = ref([]), notifications = ref([]), error = ref(''), busy = ref(false)
const loaded = ref(false)
const states = { WAITING: '排队中', OFFERED: '待限时确认', CONFIRMED: '已确认', EXPIRED: '已过期', CANCELLED: '已退出', CONFLICT: '时间冲突' }
let timer, disposed = false
async function load() {
  if (busy.value || disposed) return
  busy.value = true
  try { const [w, n] = await Promise.all([api('/meet/waitlist/list'), api('/notifications/list')]); if (!disposed) { waits.value = w; notifications.value = n; error.value = ''; loaded.value = true } }
  catch(e) { if (!disposed) error.value = e.message } finally { busy.value = false }
}
async function act(path, id) { if(busy.value)return; busy.value = true; try { await api(path, { id }) } catch(e) { error.value = e.message; busy.value = false; return } busy.value = false; await load() }
onMounted(() => { load(); timer = setInterval(() => { if (!document.hidden) load() }, 15000) })
onUnmounted(() => { disposed = true; clearInterval(timer) })
</script>
<style scoped>
.reservation-inbox h2{font-size:20px}.reservation-inbox h3{margin:20px 0 10px;font-size:16px}.inbox-record{border-top:1px solid var(--line);padding:14px 0}.inbox-record p{margin:6px 0;font-size:14px}.inbox-record.unread{border-left:3px solid var(--primary);padding-left:12px}.inbox-record button{font-size:13px}.inbox-record small{display:block;margin-top:8px}
</style>
