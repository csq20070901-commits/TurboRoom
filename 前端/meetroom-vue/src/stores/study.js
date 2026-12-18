import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { api } from '../api/request'
import { useUserStore } from './user'

export const useStudyStore = defineStore('study', () => {
  const snapshot = ref(null), error = ref(''), busy = ref(false), now = ref(Date.now()), completion = ref('')
  const user = useUserStore()
  let revision = 0, queue = Promise.resolve(), heartbeatPending = false, restAnnounced = false, restDeadline = 0
  const room = computed(() => snapshot.value?.room)
  const session = computed(() => snapshot.value?.session)
  const restRemaining = computed(() => Math.max(0, Number(snapshot.value?.restUntil || 0) - now.value))
  const resting = computed(() => !session.value && restRemaining.value > 0)
  const elapsed = computed(() => {
    const s = session.value
    if (!s) return 0
    const extra = s.state === 'RUNNING' ? Math.min(Math.max(0, now.value - Number(snapshot.value.serverNow)), Number(snapshot.value.creditGraceMs || 45000)) : 0
    return Math.min(Number(s.target_ms), Number(s.accrued_ms) + extra)
  })
  const remaining = computed(() => Math.max(0, Number(session.value?.target_ms || 0) - elapsed.value))
  function reset() { revision++; heartbeatPending = false; restDeadline = 0; restAnnounced = false; snapshot.value = null; error.value = ''; completion.value = ''; busy.value = false; queue = Promise.resolve() }
  function request(path, body = {}, quiet = false) {
    const version = revision, token = user.getToken('cust')
    const work = async () => {
      if (!token || version !== revision || token !== user.getToken('cust')) return
      if (!quiet) busy.value = true
      try {
        const result = await api(path, body)
        if (version !== revision || token !== user.getToken('cust')) return
        const previous = session.value
        if (path === '/study/leave') snapshot.value = { ...snapshot.value, room: null, session: null, members: [] }
        else if (result?.serverNow) {
          // Use the response receipt time as the local baseline; never trust the browser's wall clock for credit.
          if (previous && !result.session && result.history?.some(s => Number(s.id) === Number(previous.id) && s.state === 'COMPLETED')) completion.value = '这一轮专注已完成，休息一下，再开始下一轮吧。'
          const restUntil = Number(result.restUntil || 0)
          if (restDeadline !== restUntil) { restDeadline = restUntil; restAnnounced = restUntil <= Number(result.serverNow) }
          snapshot.value = { ...result, restUntil: restUntil > 0 ? Date.now() + Math.max(0, restUntil - Number(result.serverNow)) : 0, serverNow: Date.now() }
          now.value = Date.now()
        }
        error.value = ''
        return result
      } catch (e) {
        if (version === revision && token === user.getToken('cust')) error.value = e.message
        throw e
      } finally { if (version === revision && !quiet) busy.value = false }
    }
    const result = queue.then(work)
    queue = result.catch(() => {})
    return result
  }
  async function refresh() { return request('/study/state', {}, true) }
  async function heartbeat() {
    if (!room.value || busy.value || heartbeatPending) return
    heartbeatPending = true
    const version = revision
    try { return await request('/study/heartbeat', {}, true) }
    finally { if (version === revision) heartbeatPending = false }
  }
  async function join(roomId) { completion.value = ''; return request('/study/join', { roomId }) }
  async function leave() { await request('/study/leave'); await refresh() }
  async function start(minutes, goal, planId = 0) { completion.value = ''; return request('/study/focus/start', { minutes, goal, planId }) }
  async function control(action) { if (session.value) return request('/study/focus/control', { id: session.value.id, action }) }
  function tick() {
    now.value = Date.now()
    if (restDeadline > 0 && !restAnnounced && !session.value && restRemaining.value === 0) {
      restAnnounced = true; completion.value = '休息结束了，准备好后再开启下一轮专注。'
    }
  }
  async function skipRest() { const result = await request('/study/rest/skip'); completion.value = ''; return result }
  async function savePreferences(values) { return request('/study/preferences', values) }
  async function checkin(goal) { return request('/study/checkin', { goal }) }
  async function attendance() { return request('/study/attendance') }
  async function dailyAttendance() { return request('/study/attendance/checkin') }
  return { snapshot, error, busy, now, room, session, elapsed, remaining, restRemaining, resting, completion, tick, skipRest, savePreferences, reset, refresh, heartbeat, join, leave, start, control, checkin, attendance, dailyAttendance }
})

export function focusClock(ms) {
  const seconds = Math.max(0, Math.ceil(Number(ms || 0) / 1000))
  return `${String(Math.floor(seconds / 60)).padStart(2, '0')}:${String(seconds % 60).padStart(2, '0')}`
}
