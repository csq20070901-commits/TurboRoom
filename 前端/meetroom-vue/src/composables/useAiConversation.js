import { computed, effectScope, nextTick, ref, watch } from 'vue'
import { useUserStore } from '../stores/user'
import { api } from '../api/request'
import { useRouter } from 'vue-router'

// 页面切换只卸载视图，不取消网络请求；账号切换仍由 historyKey watcher 清理。
let session
export function useAiConversation() {
  if (!session) {
    const scope = effectScope(true)
    session = scope.run(createConversation)
  }
  return session
}

function createConversation() {

const userStore = useUserStore()
const router = useRouter()
const conversationRole = computed(() => router.currentRoute.value.path.startsWith('/admin') ? 'admin' : 'cust')
const pageActive = ref(false)
const activeSurfaces = new Set()
const completedConversation = ref(null)
function notifyCompleted(kind = 'answer') {
  if (!pageActive.value) completedConversation.value = { id: activeConversationId.value, kind }
}
function setPageActive(active, surface = 'page') {
  if (active) activeSurfaces.add(surface)
  else activeSurfaces.delete(surface)
  pageActive.value = activeSurfaces.size > 0
  if (active) completedConversation.value = null
}
function openCompletedConversation() {
  const target = completedConversation.value?.id
  if (target && target !== activeConversationId.value) openConversation(target)
}

let pendingRequest = null
function cancelRequest() { pendingRequest?.abort(); pendingRequest = null }
const streamingAnswer = ref('')
let capabilities
async function callAI(route, payload) {
  const request = new AbortController(), role = conversationRole.value
  pendingRequest = request
  let taskId
  try {
    if (route !== '/ai/chat') return await api(route, payload, role, { signal: request.signal })
    if (!capabilities) capabilities = api('/ai/capabilities', {}, role).catch(() => null)
    const features = await capabilities
    if (!features?.persistentTasks) return await api(route, payload, role, { signal: request.signal })
    if (request.signal.aborted) throw new DOMException('Aborted', 'AbortError')
    const task = await api('/ai/tasks/create', { ...payload, conversationId: activeConversationId.value, requestKey: crypto.randomUUID() }, role, { signal: request.signal })
    taskId = task.id
    request.signal.addEventListener('abort', () => { api('/ai/tasks/cancel', { id: taskId }, role).catch(() => {}) }, { once: true })
    let state = task
    if (state.state === 'QUEUED' || state.state === 'RUNNING') {
      try {
        const response = await fetch('/meetroom/ai/tasks/events?id=' + encodeURIComponent(taskId), { headers: { sub: role, token: userStore.getToken(role) || '' }, signal: request.signal })
        if (response.ok && response.headers.get('content-type')?.includes('text/event-stream')) {
          const reader = response.body.getReader(), decoder = new TextDecoder()
          let buffer = '', finished = false
          try {
            while (!finished) {
              const { value, done } = await reader.read()
              if (done) break
              buffer += decoder.decode(value, { stream: true }).replace(/\r/g, '')
              let boundary
              while ((boundary = buffer.indexOf('\n\n')) >= 0) {
                const frame = buffer.slice(0, boundary); buffer = buffer.slice(boundary + 2)
                const data = frame.split('\n').filter(line => line.startsWith('data:')).map(line => line.slice(5).trim()).join('\n')
                if (!data) continue
                state = JSON.parse(data); streamingAnswer.value = state.answer || ''
                if (!['QUEUED', 'RUNNING'].includes(state.state)) { finished = true; break }
              }
            }
          } finally { await reader.cancel().catch(() => {}) }
        }
      } catch (error) { if (request.signal.aborted) throw error }
    }
    // Reconnect by querying the persisted task when an SSE connection ends early.
    while (true) {
      if (request.signal.aborted) throw new DOMException('Aborted', 'AbortError')
      streamingAnswer.value = state.answer || ''
      if (state.state === 'COMPLETED') return { answer: state.answer }
      if (state.state === 'FAILED' || state.state === 'CANCELLED') throw new Error(state.error || '任务已取消')
      await new Promise((resolve, reject) => {
        const abort = () => { clearTimeout(timer); reject(new DOMException('Aborted', 'AbortError')) }
        const timer = setTimeout(() => { request.signal.removeEventListener('abort', abort); resolve() }, 500)
        request.signal.addEventListener('abort', abort, { once: true })
      })
      state = await api('/ai/tasks/get', { id: taskId }, role, { signal: request.signal })
    }
  } finally {
    if (pendingRequest === request) { pendingRequest = null; streamingAnswer.value = '' }
  }
}

function stopAnswer() { cancelRequest(); showNotice('已停止等待回答') }

const today = new Date().toLocaleDateString('sv-SE')
const times = ['08:00-10:00', '10:00-12:00', '14:00-16:00', '16:00-18:00', '19:00-21:00']
const modes = [{ key: 'chat', icon: '✦', name: '智能问答', scene: '预约问答', desc: '咨询预约规则、使用方式和场地信息' }, { key: 'recommend', icon: '⌁', name: '场地推荐', scene: '场地推荐', desc: '根据实时余量，推荐可预约场地与候补' }, { key: 'notice', icon: '▤', name: '公告写作', scene: '公告润色', desc: '将通知要点整理为清晰的校园公告草稿' }]
const examples = [{ label: '安静自习', scene: '场地推荐', question: '今晚两个人安静自习，推荐什么场地？' }, { label: '电脑机房', scene: '场地推荐', question: '明天上午需要 60 人电脑机房，有哪些选择？' }, { label: '公告润色', scene: '公告润色', question: '帮我把“请文明使用教室”润色成校园公告。' }]
const activeMode = ref('chat'), question = ref(''), messages = ref([]), loading = ref(false), recommendLoading = ref(false), filtersOpen = ref(false), chatScroll = ref(null), speakingContent = ref(null), notice = ref(''), sidebarCollapsed = ref(false), conversationVersion = ref(0)
const historyKey = computed(() => {
  const admin = conversationRole.value === 'admin'
  const account = admin ? userStore.admin : userStore.cust
  return `turboroom.ai.conversations.v2.${admin ? 'admin.' : ''}${account?.id || account?.account || 'guest'}`
}), historyQuery = ref(''), historySearchOpen = ref(false), historyManage = ref(false), selectedHistory = ref([]), activeConversationId = ref('')
const conversations = ref(loadConversations())
function loadConversations() { try { const saved = JSON.parse(localStorage.getItem(historyKey.value) || '[]'); return Array.isArray(saved) ? saved : [] } catch { return [] } }
function saveConversations() { try { localStorage.setItem(historyKey.value, JSON.stringify(conversations.value)) } catch { showNotice('本地存储空间不足，本次对话暂未保存。') } }
const filteredHistory = computed(() => conversations.value.filter(item => !historyQuery.value || item.title.toLowerCase().includes(historyQuery.value.toLowerCase())).sort((a, b) => Number(b.pinned) - Number(a.pinned) || b.updatedAt - a.updatedAt))
function formatHistoryDate(value) { const date = new Date(value); return Number.isNaN(date.getTime()) ? '历史' : date.toLocaleDateString('zh-CN', { month: '2-digit', day: '2-digit' }) }
function ensureConversation(title = '') { if (activeConversationId.value) return conversations.value.find(item => item.id === activeConversationId.value); const item = { id: String(Date.now()), title: title || '新对话', pinned: false, updatedAt: Date.now(), messages: [] }; conversations.value.unshift(item); activeConversationId.value = item.id; saveConversations(); return item }
function syncConversation(title = '') { const item = ensureConversation(title); if (!item) return; item.messages = messages.value.map(message => ({ ...message })); if (title && item.title === '新对话') item.title = title.slice(0, 28); item.updatedAt = Date.now(); saveConversations() }
function openConversation(id) { cancelRequest(); const item = conversations.value.find(entry => entry.id === id); if (!item) return; conversationVersion.value++; loading.value = false; recommendLoading.value = false; question.value = ''; window.speechSynthesis?.cancel(); speakingContent.value = null; activeConversationId.value = id; messages.value = item.messages.map(message => ({ ...message })); historyManage.value = false; scrollToLatest() }
function openHistoryMenu(item, event) {
  const trigger = event.currentTarget.getBoundingClientRect()
  const list = event.currentTarget.closest('.history-list').getBoundingClientRect()
  item.menuAbove = list.bottom - trigger.bottom < 132 && trigger.top - list.top > 132
  item.menu = true
}
function togglePin(id) { const item = conversations.value.find(entry => entry.id === id); if (!item) return; item.pinned = !item.pinned; item.menu = false; saveConversations() }
function renameConversation(item) { const title = window.prompt('请输入对话名称', item.title); if (title?.trim()) { item.title = title.trim().slice(0, 40); item.menu = false; saveConversations() } }
function deleteHistory(id) { const item = conversations.value.find(entry => entry.id === id); if (!item || !window.confirm('删除这段历史对话？')) return; conversations.value = conversations.value.filter(entry => entry.id !== id); selectedHistory.value = selectedHistory.value.filter(value => value !== id); if (activeConversationId.value === id) resetChat(); saveConversations() }
function toggleHistory(id) { selectedHistory.value = selectedHistory.value.includes(id) ? selectedHistory.value.filter(value => value !== id) : [...selectedHistory.value, id] }
function toggleAllHistory(event) { selectedHistory.value = event.target.checked ? filteredHistory.value.map(item => item.id) : [] }
function deleteSelectedHistory() { if (!selectedHistory.value.length || !window.confirm('删除选中的历史对话？')) return; const ids = new Set(selectedHistory.value); conversations.value = conversations.value.filter(item => !ids.has(item.id)); if (ids.has(activeConversationId.value)) resetChat(); selectedHistory.value = []; saveConversations() }
const booking = ref({ day: '', time: '', people: 2, category: '', requirement: '' })
const currentMode = computed(() => modes.find(item => item.key === activeMode.value) || modes[0])
function id() { return Date.now() + Math.random() }
function buildChatHistory(entries) {
  return entries.flatMap(item => {
    if (item.question) return [{ role: 'user', content: item.question }]
    if (item.type === 'answer') return [{ role: 'assistant', content: item.content }]
    if (item.type === 'recommend') {
      const venues = (item.items || []).map(venue => venue.meetTitle).filter(Boolean).join('、')
      return [{ role: 'assistant', content: `${item.summary || '已完成场地推荐'}${venues ? ` 推荐场地：${venues}。` : ''}` }]
    }
    return []
  }).slice(-12)
}
async function scrollToLatest() { await nextTick(); if (chatScroll.value) chatScroll.value.scrollTop = chatScroll.value.scrollHeight }
function chooseMode(mode) { activeMode.value = mode.key; filtersOpen.value = mode.key === 'recommend'; question.value = ''; if (mode.key === 'notice') question.value = '请帮我生成一则校园公告：' }
function resetChat() { completedConversation.value = null; cancelRequest(); conversationVersion.value++; window.speechSynthesis?.cancel(); speakingContent.value = null; messages.value = []; question.value = ''; activeMode.value = 'chat'; filtersOpen.value = false; activeConversationId.value = ''; booking.value = { day: '', time: '', people: 2, category: '', requirement: '' }; loading.value = false; recommendLoading.value = false; notice.value = ''; nextTick(() => { document.querySelector('.composer textarea')?.focus(); scrollToLatest() }) }
function askExample(item) { activeMode.value = item.scene === '公告润色' ? 'notice' : 'chat'; question.value = item.question; send() }
function showNotice(text) { notice.value = text; window.clearTimeout(showNotice.timer); showNotice.timer = window.setTimeout(() => { notice.value = '' }, 2200) }
async function copyAnswer(content) { try { await navigator.clipboard.writeText(content); showNotice('已复制回答') } catch { window.prompt('请复制以下内容：', content) } }
async function copyQuestion(content) { try { await navigator.clipboard.writeText(content); showNotice('已复制问题') } catch { window.prompt('请复制以下内容：', content) } }
function editQuestion(message) { question.value = message.question || ''; showNotice('已填入输入框，可修改后重新发送'); nextTick(() => document.querySelector('.composer textarea')?.focus()) }
function setFeedback(message, feedback) { const cancelled = message.feedback === feedback; message.feedback = cancelled ? '' : feedback; showNotice(cancelled ? '已取消反馈' : feedback === 'up' ? '感谢你的点赞反馈' : '已收到，我们会持续改进') }
function toggleMore(message) { message.more = true }
function insertQuote(content) { question.value = `请基于以下回答继续补充：\n${content}\n\n`; showNotice('已引用到输入框'); nextTick(() => document.querySelector('.composer textarea')?.focus()) }
function speakAnswer(content) {
  if (!('speechSynthesis' in window)) { showNotice('当前浏览器不支持朗读功能'); return }
  if (speakingContent.value === content) { window.speechSynthesis.cancel(); speakingContent.value = null; showNotice('已停止朗读'); return }
  window.speechSynthesis.cancel(); speakingContent.value = content; const utterance = new SpeechSynthesisUtterance(content); utterance.lang = 'zh-CN'; utterance.onend = utterance.onerror = () => { if (speakingContent.value === content) speakingContent.value = null }; window.speechSynthesis.speak(utterance); showNotice('正在朗读回答，再次点击可停止')
}
function deleteConversation(message) {
  if (loading.value || recommendLoading.value) { showNotice('请先停止当前回答再删除对话'); return }
  const index = messages.value.indexOf(message); if (index < 0) return
  let start = index
  if (!message.question) for (let i = index - 1; i >= 0; i--) { if (messages.value[i].question) { start = i; break } }
  let end = index + 1
  while (end < messages.value.length && !messages.value[end].question) end++
  messages.value.splice(start, end - start)
  syncConversation()
  if (speakingContent.value === message.content) { window.speechSynthesis?.cancel(); speakingContent.value = null }
  showNotice('已删除本轮对话'); scrollToLatest()
}
async function regenerate(message) {
  const index = messages.value.indexOf(message); const prior = messages.value.slice(0, index).reverse().find(item => item.question);
  if (!prior || loading.value || recommendLoading.value) return; const history = buildChatHistory(messages.value.slice(0, messages.value.indexOf(prior))); const version = conversationVersion.value; loading.value = true; await scrollToLatest();
  showNotice('正在重新生成回答')
  try { const data = await callAI('/ai/chat', { question: prior.question, scene: prior.scene || currentMode.value.scene, history }); if (version === conversationVersion.value) { messages.value.splice(index, 1, { id: id(), type: 'answer', content: data.answer }); syncConversation(); notifyCompleted() } }
  catch (e) { if (version === conversationVersion.value) showNotice(e.message || '重新生成失败，请稍后重试。') }
  finally { if (version === conversationVersion.value) loading.value = false; scrollToLatest() }
}
const followups = ['请简要总结', '请给出具体操作步骤', '还有哪些注意事项？']
function askFollowup(prompt) { question.value = prompt; send() }
function exportConversation() {
  const text = messages.value.map(message => {
    if (message.question) return `## 我\n\n${message.question}`
    if (message.type === 'answer') return `## TurboRoom AI\n\n${message.content}`
    if (message.type === 'recommend') return `## 场地推荐\n\n${message.summary}\n\n${(message.items || []).map(item => `- ${item.meetTitle}：${item.reason}`).join('\n')}`
    return ''
  }).filter(Boolean).join('\n\n---\n\n')
  const url = URL.createObjectURL(new Blob([text], { type: 'text/markdown;charset=utf-8' }))
  const anchor = document.createElement('a')
  anchor.href = url; anchor.download = `TurboRoom-对话-${today}.md`; anchor.click()
  window.setTimeout(() => URL.revokeObjectURL(url), 1000)
  showNotice('已导出对话')
}
function handleEnter(event) {
  if (event.isComposing || event.keyCode === 229) return
  event.preventDefault()
  send()
}
function retryMessage(message) {
  if (loading.value || recommendLoading.value) return
  const index = messages.value.indexOf(message)
  let start = index - 1
  while (start >= 0 && !messages.value[start].question) start--
  if (start < 0) return
  if (messages.value[start].question.startsWith('请为我推荐场地：')) {
    activeMode.value = 'recommend'; filtersOpen.value = true
    showNotice('请确认筛选条件后重新获取推荐。')
    return
  }
  const original = messages.value[start]
  const mode = modes.find(item => item.scene === original.scene)
  if (mode) { activeMode.value = mode.key; filtersOpen.value = false }
  question.value = original.question
  messages.value.splice(start, index - start + 1)
  send()
}
async function send() { if (!question.value || loading.value || recommendLoading.value) return; const version = conversationVersion.value; const text = question.value; const history = buildChatHistory(messages.value); question.value = ''; ensureConversation(text); messages.value.push({ id: id(), question: text, scene: currentMode.value.scene, type: 'user' }); syncConversation(text); loading.value = true; await scrollToLatest(); try { const data = await callAI('/ai/chat', { question: text, scene: currentMode.value.scene, history }); if (version === conversationVersion.value) { messages.value.push({ id: id(), type: 'answer', content: data.answer }); syncConversation(); notifyCompleted() } } catch (e) { if (version === conversationVersion.value) { messages.value.push({ id: id(), type: 'error', content: e.name === 'AbortError' ? '已停止等待回答，可点击重试。' : (e.message || '请求失败，请稍后重试。') }); syncConversation() } } finally { if (version === conversationVersion.value) loading.value = false; scrollToLatest() } }
async function recommend() { if (loading.value || recommendLoading.value) return; const version = conversationVersion.value; recommendLoading.value = true; const prompt = `${booking.value.day} ${booking.value.time}，${booking.value.people} 人${booking.value.category ? '，' + booking.value.category : ''}${booking.value.requirement ? '，需求：' + booking.value.requirement : ''}`; ensureConversation(`场地推荐：${prompt}`); messages.value.push({ id: id(), question: `请为我推荐场地：${prompt}`, type: 'user' }); syncConversation(); await scrollToLatest(); try { const response = await callAI('/ai/recommend', booking.value); const items = Array.isArray(response) ? response.slice(0, 3) : []; if (version === conversationVersion.value) { messages.value.push({ id: id(), type: 'recommend', items, summary: items.length ? '优先展示可预约场地；余量不足的场地已作为候补保留。' : '当前没有符合条件的场地，请调整条件后重试。' }); notifyCompleted('recommend') } } catch (e) { if (version === conversationVersion.value) messages.value.push({ id: id(), type: 'error', content: e.message || '获取推荐失败，请稍后重试。' }) } finally { if (version === conversationVersion.value) { recommendLoading.value = false; filtersOpen.value = false; syncConversation() }; scrollToLatest() } }
watch(historyKey, () => { resetChat(); conversations.value = loadConversations() })
watch([loading, recommendLoading], scrollToLatest)
return { streamingAnswer, completedConversation, setPageActive, openCompletedConversation, activeConversationId, activeMode, askExample, askFollowup, booking, buildChatHistory, callAI, cancelRequest, chatScroll, chooseMode, conversationVersion, conversations, copyAnswer, copyQuestion, currentMode, deleteConversation, deleteHistory, deleteSelectedHistory, editQuestion, ensureConversation, examples, exportConversation, filteredHistory, filtersOpen, followups, formatHistoryDate, handleEnter, historyKey, historyManage, historyQuery, historySearchOpen, id, insertQuote, loadConversations, loading, messages, modes, notice, openConversation, openHistoryMenu, question, recommend, recommendLoading, regenerate, renameConversation, resetChat, retryMessage, saveConversations, scrollToLatest, selectedHistory, send, setFeedback, showNotice, sidebarCollapsed, speakAnswer, speakingContent, stopAnswer, syncConversation, times, today, toggleAllHistory, toggleHistory, toggleMore, togglePin, userStore }
}
