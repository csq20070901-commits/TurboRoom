<template>
  <aside v-if="study.room && route.name !== 'StudyRoom'" class="study-mini" aria-label="当前自习任务">
    <span class="study-mini-dot" :class="{ paused: study.session?.state === 'PAUSED' }"></span>
    <div><strong>{{ study.session ? (study.session.state === 'PAUSED' ? '专注已暂停' : '专注进行中') : study.resting ? '休息倒计时' : '已加入自习室' }}</strong><small>{{ study.room.title }}<span v-if="study.session || study.resting"> · {{ focusClock(study.resting ? study.restRemaining : study.remaining) }}</span></small></div>
    <router-link to="/study">返回自习室</router-link>
  </aside>
</template>
<script setup>
import { onUnmounted, watch } from 'vue'
import { useRoute } from 'vue-router'
import { useUserStore } from '../stores/user'
import { useStudyStore, focusClock } from '../stores/study'
const route = useRoute(), user = useUserStore(), study = useStudyStore()
let heartbeat, clock
watch(() => user.getToken('cust'), token => {
  clearInterval(heartbeat); clearInterval(clock); study.reset()
  if (!token) return
  study.refresh().then(() => study.heartbeat()).catch(() => {})
  heartbeat = setInterval(() => study.heartbeat().catch(() => {}), 15000)
  clock = setInterval(() => {
    study.tick()
    if (study.session?.state === 'RUNNING' && study.remaining === 0) study.heartbeat().catch(() => {})
  }, 1000)
}, { immediate: true })
function reconnect(){ if(user.getToken('cust'))study.refresh().then(()=>study.heartbeat()).catch(()=>{}) }
function onVisibility(){if(!document.hidden)reconnect()}
window.addEventListener('online',reconnect)
document.addEventListener('visibilitychange',onVisibility)
onUnmounted(() => { clearInterval(heartbeat); clearInterval(clock); window.removeEventListener('online',reconnect);document.removeEventListener('visibilitychange',onVisibility);study.reset() })
</script>
<style scoped>
.study-mini{position:fixed;z-index:35;bottom:22px;left:276px;display:flex;align-items:center;gap:12px;max-width:calc(100vw - 390px);padding:12px 16px;border:1px solid #cfe3d6;border-radius:14px;background:#fcfefc;box-shadow:0 6px 24px #183e3214;color:#214a3b}.study-mini strong{display:block;font-size:13px}.study-mini small{display:block;font-size:12px;max-width:250px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}.study-mini a{flex:none;font-size:13px;padding:10px 4px}.study-mini-dot{width:8px;height:8px;flex:none;border-radius:50%;background:#247b5f}.study-mini-dot.paused{background:#9a7b36}@media(max-width:900px){.study-mini{left:16px;bottom:16px;max-width:calc(100vw - 112px);gap:8px;padding:8px 12px}.study-mini small{max-width:125px}.study-mini a{font-size:12px}}
</style>
