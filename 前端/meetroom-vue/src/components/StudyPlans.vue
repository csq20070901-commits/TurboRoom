<template>
<section class="panel study-plans">
 <h2>学习计划与复盘</h2><p class="muted">为任务安排时间，实际投入来自服务端专注记录。</p>
 <p v-if="error" class="notice error" role="alert">{{ error }}</p>
 <form @submit.prevent="create" class="plan-form"><label>任务<input v-model.trim="draft.title" maxlength="120" required></label><label>计划分钟<input v-model.number="draft.targetMinutes" type="number" min="15" max="43200" required></label><label>截止日期<input v-model="draft.dueDate" type="date" required></label><button :disabled="busy">添加任务</button></form>
 <button @click="load" :disabled="busy">刷新投入统计</button>
 <p v-if="!items.length && !busy">还没有任务，先安排一个可以完成的小目标。</p>
 <ul><li v-for="p in items" :key="p.id"><div><strong>{{ p.title }}</strong><small>{{ p.dueDate }} · 实际 {{ Math.floor(Number(p.focusMs)/60000) }} / 计划 {{ p.targetMinutes }} 分钟</small><progress :value="Number(p.focusMs)/60000" :max="p.targetMinutes" :aria-label="p.title+'投入进度'"></progress></div><button v-if="!p.completed" :disabled="busy || !!study.session" @click="$emit('select',p)">用于下一轮</button><button :disabled="busy" @click="complete(p)">{{ p.completed ? '重新开启' : '标记完成' }}</button></li></ul>
</section>
</template>
<script setup>
import { ref,reactive,onMounted } from 'vue'
import { api } from '../api/request'
import { useStudyStore } from '../stores/study'
defineEmits(['select'])
const study=useStudyStore(),items=ref([]),error=ref(''),busy=ref(false)
const draft=reactive({title:'',targetMinutes:60,dueDate:new Intl.DateTimeFormat('sv-SE',{timeZone:'Asia/Shanghai'}).format(new Date())})
async function load(){busy.value=true;try{items.value=await api('/study/plans');error.value=''}catch(e){error.value=e.message}finally{busy.value=false}}
async function create(){if(busy.value)return;busy.value=true;try{await api('/study/plans/create',draft);draft.title='';await load()}catch(e){error.value=e.message}finally{busy.value=false}}
async function complete(p){if(busy.value)return;busy.value=true;try{await api('/study/plans/complete',{id:p.id,completed:!p.completed});await load()}catch(e){error.value=e.message}finally{busy.value=false}}
onMounted(load)
</script>
<style scoped>
.study-plans{margin:20px 0}.plan-form{display:grid;grid-template-columns:2fr 1fr 1fr auto;align-items:end;gap:12px;margin:20px 0}.plan-form input{width:100%;min-width:0}ul{padding:0;list-style:none}li{display:flex;align-items:center;gap:10px;border-top:1px solid #e0e8e1;padding:14px 0}li>div{flex:1;min-width:0}small{display:block;margin:6px 0}progress{width:100%;max-width:300px;accent-color:#226b53}@media(max-width:650px){.plan-form{grid-template-columns:1fr 1fr}.plan-form label:first-child{grid-column:1/-1}li{flex-wrap:wrap}li>div{flex-basis:100%}}
</style>
