<template>
  <Teleport to="body">
    <section id="turboroom-floating-chat" ref="panel" class="floating-chat" :class="{ 'is-expanded': expanded }" role="dialog" aria-label="Turbo 小助手悬浮对话" @keydown.esc.stop="handleEscape">
      <header class="floating-head">
        <div class="floating-title"><RobotFace /><div><h2>Turbo 小助手</h2><p>边浏览，边聊校园预约</p></div></div>
        <div class="floating-actions"><button class="expand-panel" type="button" :aria-pressed="expanded" @click="expanded = !expanded">{{ expanded ? '还原' : '展开' }}</button><button type="button" @click="openFullPage">完整页面</button><button type="button" aria-label="收起聊天面板" title="收起后回答仍会继续" @click="emit('close')">收起</button></div>
      </header>
      <div class="floating-options"><label>对话场景<select :value="activeMode" @change="changeMode"><option value="chat">预约问答</option><option value="notice">公告写作</option><option value="recommend">场地咨询</option></select></label><button type="button" @click="resetChat">新对话</button></div>
      <div class="floating-message-region">
      <div ref="scrollArea" class="floating-messages" tabindex="0" aria-label="悬浮对话记录" @scroll.passive="onScroll">
        <div v-if="!messages.length" class="floating-welcome"><h3>你好，有什么可以帮你？</h3><p>咨询预约规则、生成公告草稿，或到完整页面查询实时场地余量。</p><button type="button" @click="ask('如何预约场地？')">如何预约场地？</button><button type="button" @click="ask('预约前有哪些注意事项？')">预约注意事项</button></div>
        <article v-for="message in messages" :key="message.id" class="floating-message" :class="message.question ? 'from-user' : 'from-ai'">
          <template v-if="message.question"><p class="floating-question">{{ message.question }}</p><span class="floating-user-avatar" aria-label="我">我</span></template>
          <template v-else-if="message.type === 'answer'">
            <span class="speaker">Turbo 小助手</span>
            <AiMarkdown :content="message.content" />
            <div v-if="message === messages.at(-1)" class="floating-followups" aria-label="快捷追问"><button v-for="prompt in followups" :key="prompt" type="button" :disabled="busy" @click="ask(prompt)">{{ prompt }}</button></div>
            <div class="floating-answer-tools" role="group" aria-label="回答操作">
              <button type="button" title="复制回答" aria-label="复制回答" @click="copyAnswer(message.content)"><svg viewBox="0 0 24 24" aria-hidden="true"><rect x="9" y="8" width="10" height="12" rx="2"/><path d="M15 8V6a2 2 0 0 0-2-2H7a2 2 0 0 0-2 2v10a2 2 0 0 0 2 2h2"/></svg></button>
              <button type="button" :title="message.feedback === 'up' ? '取消点赞' : '回答有帮助'" aria-label="回答有帮助" :aria-pressed="message.feedback === 'up'" @click="feedback(message, 'up')"><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M7 10v10H4V10h3Zm0 0 4-7a2.5 2.5 0 0 1 3 2l-1 5h5a2 2 0 0 1 2 2.5l-1.3 6A2 2 0 0 1 17 20H7"/></svg></button>
              <button type="button" :title="message.feedback === 'down' ? '取消点踩' : '回答需改进'" aria-label="回答需改进" :aria-pressed="message.feedback === 'down'" @click="feedback(message, 'down')"><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M7 14V4H4v10h3Zm0 0 4 7a2.5 2.5 0 0 0 3-2l-1-5h5a2 2 0 0 0 2-2.5l-1.3-6A2 2 0 0 0 17 4H7"/></svg></button>
              <button type="button" :title="speakingContent === message.content ? '停止朗读' : '朗读回答'" :aria-label="speakingContent === message.content ? '停止朗读' : '朗读回答'" :aria-pressed="speakingContent === message.content" @click="speakAnswer(message.content)"><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 10v4h4l5 4V6L8 10H4ZM16 9a4 4 0 0 1 0 6M19 6a8 8 0 0 1 0 12"/></svg></button>
              <button type="button" title="重新生成" aria-label="重新生成" :disabled="busy" @click="regenerate(message)"><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M20 11a8 8 0 1 0 1 5M20 4v7h-7"/></svg></button>
              <button :id="'floating-more-' + message.id" type="button" title="更多操作" aria-label="更多操作" :aria-expanded="moreId === message.id" :aria-controls="'floating-extra-' + message.id" @click="moreId = moreId === message.id ? null : message.id"><svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="5" cy="12" r="1"/><circle cx="12" cy="12" r="1"/><circle cx="19" cy="12" r="1"/></svg></button>
            </div>
            <div v-if="moreId === message.id" :id="'floating-extra-' + message.id" class="floating-extra"><button type="button" @click="quote(message)">引用到输入框</button><button type="button" :disabled="busy" class="delete-turn" @click="removeTurn(message)">删除本轮对话</button></div>
          </template>
          <div v-else-if="message.type === 'error'" role="alert"><p>{{ message.content }}</p><button type="button" :disabled="busy" @click="retryMessage(message)">重试</button></div>
          <template v-else-if="message.type === 'recommend'"><p>{{ message.summary }}</p><ul><li v-for="item in message.items" :key="item.meetId"><router-link :to="{ path: '/meet', query: { id: item.meetId } }">{{ item.meetTitle }}</router-link><p>{{ item.reason }}</p></li></ul></template>
        </article>
        <article v-if="streamingAnswer" class="floating-message from-ai" aria-label="正在生成的回答"><AiMarkdown :content="streamingAnswer" /></article>
        <p v-if="busy" class="floating-progress" role="status">{{ recommendLoading ? '正在查询场地余量…' : '正在思考，你可以收起面板继续浏览…' }}</p>
      </div>
      <button v-if="!nearBottom && messages.length" type="button" class="floating-scroll-latest" @click="scrollLatest">{{ hasNewMessages ? '有新回答 · 查看最新' : '↓ 回到底部' }}</button>
      </div>
      <p v-if="notice || voiceError" class="floating-notice" role="status">{{ voiceError || notice }}</p>
      <form class="floating-composer" @submit.prevent="submit">
        <label class="input-label" for="floating-question">向 Turbo 小助手提问</label>
        <textarea id="floating-question" ref="input" v-model.trim="question" maxlength="2000" placeholder="输入问题，或继续追问…" @keydown.enter.exact="onEnter"></textarea>
        <div class="floating-compose-actions"><span>{{ question.length }}/2000</span><button v-if="SpeechRecognition" type="button" :aria-pressed="listening" @click="toggleVoice">{{ listening ? '结束录音' : '语音输入' }}</button><button v-if="busy" type="button" @click="stopAnswer">停止等待</button><button v-else type="submit" :disabled="!question">发送</button></div>
        <small>回答仅供参考，预约结果以系统确认为准。</small>
      </form>
    </section>
  </Teleport>
</template>

<script setup>
import { computed, nextTick, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAiConversation } from '../composables/useAiConversation'
import AiMarkdown from './AiMarkdown.vue'
import RobotFace from './RobotFace.vue'

const emit = defineEmits(['close'])
const router = useRouter()
const route = useRoute()
const { streamingAnswer, messages, question, loading, recommendLoading, notice, activeMode, modes, chooseMode, send, resetChat, stopAnswer, retryMessage, regenerate, copyAnswer, speakAnswer, speakingContent, setPageActive, followups, setFeedback, syncConversation, insertQuote, deleteConversation } = useAiConversation()
const input = ref(null), scrollArea = ref(null), panel = ref(null)
const expanded = ref(false), nearBottom = ref(true), hasNewMessages = ref(false)
const moreId = ref(null)
function feedback(message, value) { setFeedback(message, value); syncConversation() }
async function quote(message) { insertQuote(message.content.slice(0, 1850)); moreId.value = null; await nextTick(); input.value?.focus() }
async function removeTurn(message) { deleteConversation(message); moreId.value = null; await nextTick(); input.value?.focus() }
function handleEscape() {
  if (moreId.value) { const id = moreId.value; moreId.value = null; document.getElementById('floating-more-' + id)?.focus() }
  else emit('close')
}
const busy = computed(() => loading.value || recommendLoading.value)
const SpeechRecognition = window.SpeechRecognition || window.webkitSpeechRecognition
const listening = ref(false), voiceError = ref('')
let recognition
function onScroll() {
  const area = scrollArea.value
  if (!area) return
  nearBottom.value = area.scrollHeight - area.scrollTop - area.clientHeight < 48
  if (nearBottom.value) hasNewMessages.value = false
}
async function scrollLatest() {
  await nextTick()
  scrollArea.value?.scrollTo({ top: scrollArea.value.scrollHeight })
  nearBottom.value = true; hasNewMessages.value = false
}
function stopVoice() { recognition?.abort(); recognition = null; listening.value = false }
function submit() { stopVoice(); send() }
function onEnter(event) { if (event.isComposing || event.keyCode === 229) return; event.preventDefault(); submit() }
function ask(text) { question.value = text; submit() }
function changeMode(event) { stopVoice(); chooseMode(modes.find(mode => mode.key === event.target.value)) }
function openFullPage() { emit('close'); router.push(route.path.startsWith('/admin') ? '/admin/ai' : '/ai') }
function toggleVoice() {
  voiceError.value = ''
  if (listening.value) { recognition?.stop(); return }
  if (!SpeechRecognition) return
  recognition = new SpeechRecognition()
  recognition.lang = 'zh-CN'; recognition.interimResults = false; recognition.continuous = false
  recognition.onresult = event => {
    const text = event.results[0]?.[0]?.transcript || ''
    question.value = (question.value + text).slice(0, 2000)
    input.value?.focus()
  }
  recognition.onerror = event => { voiceError.value = event.error === 'not-allowed' ? '未获得麦克风权限，请允许访问或直接输入文字。' : '暂时无法识别语音，请重试或直接输入文字。' }
  recognition.onend = () => { listening.value = false }
  try { listening.value = true; recognition.start() }
  catch { voiceError.value = '当前环境无法使用语音输入，请直接输入文字。'; listening.value = false }
}
// 长回答从开头展示；用户翻阅历史时保留位置，由按钮提示新回答。
watch(() => messages.value.length, async (count, previous) => {
  if (!count || messages.value.at(-1)?.question) { scrollLatest(); return }
  if (count <= previous) { onScroll(); return }
  if (!nearBottom.value) { hasNewMessages.value = true; return }
  await nextTick()
  const area = scrollArea.value, latest = area?.querySelector('.floating-message:last-of-type')
  if (latest) area.scrollTop += latest.getBoundingClientRect().top - area.getBoundingClientRect().top - 12
  onScroll()
})
watch(busy, async value => { if (value && nearBottom.value) await scrollLatest() })
watch(expanded, async () => { await nextTick(); onScroll() })
onMounted(() => { setPageActive(true, 'floating'); input.value?.focus(); scrollLatest() })
onUnmounted(() => { setPageActive(false, 'floating'); stopVoice(); window.speechSynthesis?.cancel() })
</script>

<style scoped>
.floating-chat{position:fixed;right:24px;bottom:128px;z-index:10002;display:flex;flex-direction:column;width:clamp(360px,30vw,420px);max-width:calc(100vw - 32px);height:min(600px,72dvh,calc(100dvh - 152px));max-height:calc(100dvh - 32px);box-sizing:border-box;border:1px solid #dce5df;border-radius:20px;background:#fffdf8;box-shadow:0 18px 65px rgba(20,59,48,.2);color:#244c3f;overflow:hidden;font:14px/1.65 "Microsoft YaHei","PingFang SC",system-ui,sans-serif;text-align:left}
.floating-chat.is-expanded{width:min(760px,calc(100vw - 48px));height:min(800px,calc(100dvh - 64px));bottom:32px}
.floating-head,.floating-options,.floating-notice,.floating-composer{flex-shrink:0}
.floating-head{display:flex;flex-wrap:nowrap;align-items:center;justify-content:space-between;gap:8px;padding:8px 12px;border-bottom:1px solid #e5ece7;background:#f2f7f2}
.floating-title{display:flex;gap:8px;align-items:center;min-width:0}.floating-title>svg{width:32px;height:36px;flex:none}.floating-title h2{margin:0;font-size:15px;line-height:1.4;white-space:nowrap}.floating-title p{display:none;margin:3px 0 0;font-size:12px;line-height:1.5;color:#62796c}.is-expanded .floating-title p{display:block}.floating-actions{display:flex;gap:4px;flex:none}
.floating-chat button{min-height:36px;border:1px solid #dae5dc;border-radius:8px;padding:6px 10px;background:#fff;color:#1c5c48;cursor:pointer;font:inherit;line-height:1.4;white-space:nowrap}.floating-chat button:hover{background:#e9f3ec}.floating-chat button:disabled{opacity:.5;cursor:not-allowed}.floating-chat :focus-visible{outline:2px solid #1c5c48;outline-offset:2px}.floating-actions button{font-size:12px;padding:5px 7px}
.floating-options{display:flex;align-items:center;justify-content:space-between;gap:10px;padding:6px 12px;border-bottom:1px solid #e5ece7}.floating-options label{display:flex;flex:1;min-width:0;align-items:center;gap:8px;white-space:nowrap;font-size:12px}.floating-options>button{flex:none;font-size:12px}.floating-options select{width:auto;min-width:0;max-width:170px;min-height:36px;border:1px solid #dae5dc;border-radius:8px;color:inherit;background:#fff;padding:5px 8px;font:inherit}
.floating-message-region{position:relative;display:flex;flex:1;min-height:0;min-width:0}.floating-messages{flex:1;min-width:0;min-height:0;overflow-y:auto;overflow-x:hidden;padding:16px 14px;overscroll-behavior:contain;scrollbar-width:thin;scrollbar-color:#baccc0 transparent;scrollbar-gutter:stable}
.floating-welcome{padding:14px 4px}.floating-welcome h3{font-size:17px;line-height:1.5;margin:0 0 10px}.floating-welcome p{line-height:1.8;color:#62796c;margin:0 0 14px}.floating-welcome button{margin:6px 4px 6px 0;font-size:13px}
.floating-message{margin:0 0 18px;padding:12px 14px;border:1px solid #e6ede7;border-radius:14px;min-width:0;max-width:100%;overflow-wrap:anywhere;line-height:1.75;background:#f1f6f2}.floating-message.from-user{display:flex;align-items:flex-start;justify-content:flex-end;gap:10px;margin-left:0;padding:0;border:0;background:transparent}.from-user .floating-question{max-width:calc(100% - 54px);margin:0;padding:12px 16px;background:#e8f3ed;border-radius:16px 16px 4px 16px;min-width:0}.floating-user-avatar{display:grid;place-items:center;flex:none;width:34px;height:34px;background:#deeadf;border-radius:12px;color:#1c5c48;font-weight:700}.speaker{display:block;font-size:12px;line-height:1.5;color:#60766a;margin-bottom:8px}.floating-question{white-space:pre-wrap;margin:0}.floating-message p{margin:6px 0}.floating-message :deep(.ai-markdown){font-size:14px;line-height:1.8}.floating-message :deep(.ai-markdown p){margin:0 0 .65em}.floating-message :deep(.ai-markdown p:last-child){margin-bottom:0}.floating-message :deep(.ai-markdown li){margin:.35em 0}.floating-message :deep(.ai-markdown h4){font-size:1em;margin:.8em 0 .4em}
.floating-followups{display:flex;flex-wrap:wrap;gap:8px;margin-top:16px}.floating-followups button{font-size:12px;white-space:normal;text-align:left;padding:8px 10px;background:#f8fbf7;border-color:#dce7df;max-width:100%}
.floating-answer-tools{display:flex;flex-wrap:wrap;gap:4px;margin-top:12px}.floating-answer-tools button{display:inline-flex;align-items:center;justify-content:center;flex:none;width:36px;min-height:36px;padding:8px;background:transparent;border-color:transparent;color:#687d72}.floating-answer-tools svg{width:18px;height:18px;fill:none;stroke:currentColor;stroke-width:1.8;stroke-linecap:round;stroke-linejoin:round}.floating-answer-tools button:hover,.floating-answer-tools button[aria-pressed=true]{background:#e0ece3;border-color:#cddcd0;color:#1c5c48}.floating-extra{display:flex;flex-wrap:wrap;gap:8px;margin-top:8px;padding-top:8px;border-top:1px solid #dce7df}.floating-extra button{font-size:12px}.floating-extra .delete-turn{color:#ad3030}
.floating-progress{color:#62796c;line-height:1.8;font-size:13px;margin:8px 0}.floating-message a{color:#1c5c48;text-decoration:underline}.floating-notice{margin:0;padding:8px 14px;font-size:12px;background:#edf4ee;color:#244c3f;max-height:64px;overflow:auto}
.floating-chat .floating-scroll-latest{position:absolute;bottom:10px;left:50%;transform:translateX(-50%);background:#fff;box-shadow:0 3px 14px #244c3f20;border-radius:20px;font-size:12px;padding:8px 16px;max-width:calc(100% - 24px)}
.floating-composer{padding:10px 14px 12px;border-top:1px solid #e5ece7;background:white}.input-label{position:absolute;width:1px;height:1px;padding:0;margin:-1px;overflow:hidden;clip-path:inset(50%);white-space:nowrap}.floating-composer textarea{display:block;box-sizing:border-box;width:100%;height:52px;min-height:52px;max-height:min(100px,16dvh);resize:vertical;border:1px solid #cddcd0;border-radius:10px;padding:9px 11px;font:inherit;color:#244c3f;background:#fafcf9;line-height:1.6}.floating-composer textarea:focus{border-color:#1c5c48;background:white}.floating-compose-actions{display:flex;align-items:center;justify-content:flex-end;gap:8px;margin-top:8px}.floating-compose-actions span{margin-right:auto;color:#62796c;font-size:12px}.floating-compose-actions button{font-size:13px}.floating-compose-actions button:last-child{background:#1c5c48;color:white;border-color:#1c5c48}.floating-composer small{display:block;margin-top:7px;font-size:11px;line-height:1.5;color:#62796c}
@media(max-width:680px){.floating-chat,.floating-chat.is-expanded{right:12px;bottom:108px;width:calc(100vw - 24px);height:min(620px,calc(100dvh - 128px));border-radius:16px}.floating-chat button{min-height:44px}.floating-head{padding:10px}.floating-title>svg{display:none}.floating-title p{display:none}.floating-actions{gap:6px}.floating-actions .expand-panel{display:none}.floating-messages{padding:12px 10px}.floating-message{padding:10px 12px}.floating-options{padding:6px 12px}.floating-composer{padding:10px 12px}.floating-answer-tools button{width:44px;min-height:44px}.floating-followups{gap:6px}.floating-compose-actions{gap:6px}}
@media(max-height:600px){.floating-chat,.floating-chat.is-expanded{bottom:12px;height:calc(100dvh - 24px)}.floating-head{padding:6px 10px}.floating-title p,.floating-composer small,.input-label{display:none}.floating-options{padding:4px 10px}.floating-composer{padding:8px 10px}.floating-composer textarea{height:52px}.floating-compose-actions{margin-top:4px}}
</style>
