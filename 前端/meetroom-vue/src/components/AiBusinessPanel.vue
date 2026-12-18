<template>
  <section class="ai-business" aria-label="AI 业务辅助">
    <div class="business-actions" role="group" aria-label="业务辅助功能">
      <button v-for="item in tools" :key="item.id" :id="'business-toggle-' + item.id" type="button" class="business-action" :class="{ active: activeTool === item.id }" :aria-expanded="activeTool === item.id" :aria-controls="'business-panel-' + item.id" @click="selectTool(item.id)">
        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path :d="item.icon" /></svg><span>{{ item.label }}</span>
      </button>
    </div>
    <div v-show="activeTool" class="business-body">
      <section v-show="activeTool === 'search'" id="business-panel-search" aria-labelledby="business-toggle-search">
      <p>用自然语言填写条件，例如“明天 14:00-16:00，60人，需要电脑”。查询不会创建预约。</p>
      <form @submit.prevent="search"><label>场地需求<input v-model="query" maxlength="2000" placeholder="日期、时段、人数和场地类型"></label><div class="business-fields"><label>日期<input v-model="conditions.day" type="date"></label><label>时段<select v-model="conditions.time"><option value="">请选择</option><option v-for="slot in slots" :key="slot">{{ slot }}</option></select></label><label>人数<input v-model.number="conditions.people" type="number" min="1" max="10000"></label></div><button :disabled="busy" type="submit">查询实时场地</button></form>
      <article v-for="item in candidates" :key="item.meetId" class="business-card"><strong>{{ item.meetTitle }}</strong><p>{{ item.reason }}</p><router-link v-if="item.available && role === 'cust'" :to="{ path:'/join', query:{id:item.meetId,day:conditions.day,time:conditions.time} }">核对并确认预约一个名额</router-link><span v-else>请联系场地管理员确认团体使用安排。</span></article>
      </section>
      <section v-show="activeTool === 'knowledge'" id="business-panel-knowledge" aria-labelledby="business-toggle-knowledge">
      <p>查询预约制度与签到规则，核对资料来源和更新时间。</p>
      <form @submit.prevent="lookup"><label>制度问题<input v-model="query" maxlength="2000" placeholder="例如：预约后如何签到？"></label><button :disabled="busy || !query.trim()" type="submit">检索制度来源</button></form>
      <article v-for="source in sources" :key="source.id" class="business-card"><strong>[资料{{ source.id }}] {{ source.title }}</strong><p>{{ source.content }}</p><small>来源：{{ source.source }} · 版本 {{ source.version }} · 更新于 {{ new Date(Number(source.updated_at)).toLocaleDateString() }}</small></article>
      </section>
      <section v-show="activeTool === 'tasks'" id="business-panel-tasks" aria-labelledby="business-toggle-tasks">
      <h3>云端生成记录</h3><p>刷新或换设备后可在此查看当前账号的任务与结果；中断任务会明确标为失败，可手动重新提问。</p><button type="button" :disabled="busy" @click="loadTasks">刷新任务</button>
      <p v-if="taskLoading" role="status">正在加载云端任务…</p>
      <p v-if="taskError" role="alert">{{ taskError }} 请点击“刷新任务”重试。</p>
      <p v-if="!taskLoading && !taskError && !tasks.length">暂无云端任务。</p>
      <details v-for="task in tasks" :key="task.id" class="business-card"><summary>{{ task.question }} · {{ states[task.state] || task.state }}</summary><AiMarkdown :content="task.answer || task.error || '正在等待生成…'"/><button v-if="['QUEUED','RUNNING'].includes(task.state)" type="button" :disabled="busy" @click="cancel(task.id)">取消任务</button></details>
      </section>
      <p v-if="notice" role="status">{{ notice }}</p>
    </div>
  </section>
</template>
<script setup>
import { computed, onUnmounted, reactive, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { api } from '../api/request'
import AiMarkdown from './AiMarkdown.vue'
const route = useRoute(), role = computed(() => route.path.startsWith('/admin') ? 'admin' : 'cust')
const props = defineProps({ modelValue: { type: String, default: '' } })
const emit = defineEmits(['update:modelValue'])
const activeTool = computed(() => props.modelValue)
const tools = [
  { id:'search', label:'业务查询', icon:'m21 21-4.4-4.4 M19 11a8 8 0 1 1-16 0 8 8 0 0 1 16 0Z' },
  { id:'knowledge', label:'知识来源', icon:'M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8Z M14 2v6h6 M8 12h8 M8 16h6' },
  { id:'tasks', label:'云端任务', icon:'M7 17H6a4 4 0 0 1-.8-7.9 7 7 0 0 1 13.6 0A4 4 0 0 1 18 17h-1 M9 17l2 2 4-4' }
]
const query = ref(''), candidates = ref([]), sources = ref([]), tasks = ref([]), notice = ref(''), busy = ref(false)
const taskLoading = ref(false), taskError = ref('')
const conditions = reactive({ day: '', time: '', people: '' }), slots = ['08:00-10:00','10:00-12:00','14:00-16:00','16:00-18:00','19:00-21:00']
const states = { QUEUED:'排队中',RUNNING:'生成中',COMPLETED:'已完成',FAILED:'失败',CANCELLED:'已取消' }
let timer
async function search(){ busy.value=true; try { const result=await api('/ai/business/search',{ question:query.value,...conditions },role.value);Object.assign(conditions,result.conditions);candidates.value=result.candidates;notice.value=result.message }catch(e){notice.value=e.message}finally{busy.value=false} }
async function lookup(){busy.value=true;try{sources.value=await api('/ai/knowledge/search',{question:query.value},role.value);notice.value=sources.value.length?'已检索到制度片段，请核对来源和版本。':'未找到相关制度，不会补造来源。'}catch(e){notice.value=e.message}finally{busy.value=false}}
async function loadTasks(){if(taskLoading.value)return;taskLoading.value=true;try{tasks.value=await api('/ai/tasks/list',{},role.value);taskError.value=''}catch(e){taskError.value=e.message}finally{taskLoading.value=false}}
async function cancel(id){busy.value=true;try{await api('/ai/tasks/cancel',{id},role.value);await loadTasks()}catch(e){notice.value=e.message}finally{busy.value=false}}
function selectTool(id){emit('update:modelValue',activeTool.value===id?'':id)}
watch(activeTool,(tool)=>{notice.value='';clearInterval(timer);if(tool==='tasks'){loadTasks();timer=setInterval(()=>{if(!document.hidden)loadTasks()},4000)}})
onUnmounted(()=>clearInterval(timer))
</script>
<style scoped>
.ai-business{flex:none;margin:0 20px;border-bottom:1px solid #dce7df;font-size:13px}.business-actions{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:12px;padding:12px 0}.ai-business .business-action{display:flex;align-items:center;justify-content:center;gap:10px;min-width:0;min-height:54px;padding:10px 14px;border:1px solid #dfe7e2;border-radius:13px;background:#fff;color:#52645b;font-size:16px;font-weight:500;cursor:pointer;transition:background .16s,border-color .16s,color .16s}.ai-business .business-action svg{flex:none;width:23px;height:23px}.ai-business .business-action:hover{background:#f5f9f6;border-color:#bdd8c8}.ai-business .business-action.active{background:#edf5ee;border-color:#c7e5d2;color:#1c604d;font-weight:700}.ai-business .business-action:focus-visible{outline:2px solid #24725a;outline-offset:3px}@media(prefers-reduced-motion:reduce){.ai-business .business-action{transition:none}}.business-body{max-height:42dvh;overflow:auto;padding:8px 4px 16px}.business-body p{margin:8px 0;line-height:1.7}.business-fields{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:8px}.business-body label{display:block;margin-bottom:8px}.business-body input,.business-body select{font-size:13px}.business-body button{font-size:13px;margin:4px 8px 4px 0}.business-card{border:1px solid #dce7df;padding:12px;border-radius:10px;margin:10px 0;background:#f6faf5}.business-card summary{cursor:pointer}.business-body h3{font-size:16px;margin:18px 0 8px}@media(max-width:600px){.business-fields{grid-template-columns:1fr}.ai-business{margin:0 12px}.business-actions{gap:8px;padding:10px 0}.ai-business .business-action{gap:6px;min-height:46px;padding:8px 4px;font-size:13px;border-radius:10px}.ai-business .business-action svg{width:18px;height:18px}}
</style>
