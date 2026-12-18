<template>
  <section class="study-records" aria-labelledby="study-records-title">
    <div class="records-heading"><div><small>YOUR LEARNING JOURNEY</small><h2 id="study-records-title">我的学习记录</h2></div><button :disabled="loading" @click="load">刷新记录</button></div>
    <p v-if="error" class="record-error" role="alert">{{ error }}</p>
    <div class="week-summary"><div><strong>{{ Math.floor(Number(stats.focusMs || 0)/60000) }}</strong><span>近七天专注分钟</span></div><div><strong>{{ stats.completedCount || 0 }}</strong><span>完成番茄</span></div></div>
    <div class="week-bars" role="group" aria-label="近七天专注时长">
      <div v-for="day in stats.days || []" :key="day.day" class="week-day" role="img" :aria-label="`${day.day}：${Math.floor(Number(day.focusMs)/60000)} 分钟`"><span>{{ Math.ceil(Number(day.focusMs)/60000) }}</span><div class="bar-track"><i :style="{ height: Math.max(Number(day.focusMs)>0?4:0,Number(day.focusMs)/maxDay*100) + '%' }"></i></div><small>{{ day.day.slice(5).replace('-','/') }}</small></div>
    </div>
    <form class="record-filters" @submit.prevent="applyFilters"><label>学习状态<select v-model="filters.state"><option value="">全部状态</option><option value="COMPLETED">已完成</option><option value="ENDED">提前结束</option><option value="RUNNING">进行中</option><option value="PAUSED">已暂停</option></select></label><label>开始日期<input v-model="filters.date" type="date"></label><button :disabled="loading">筛选记录</button></form>
    <p v-if="loading && !records.items?.length" role="status">正在读取学习记录…</p>
    <p v-else-if="!records.items?.length" class="records-empty">{{ filters.state || filters.date ? '没有符合条件的记录，试试其他筛选条件。' : '从第一轮专注开始，留下自己的学习足迹。' }}</p>
    <ol class="records-list"><li v-for="item in records.items || []" :key="item.id"><div><strong>{{ item.goal }}</strong><small>{{ formatDate(item.createdAt) }} · 计划 {{ Math.floor(Number(item.targetMs)/60000) }} 分钟</small></div><span>{{ Math.floor(Number(item.focusMs)/60000) }} 分钟</span><span class="record-state">{{ labels[item.state] || item.state }}</span></li></ol>
    <nav v-if="Number(records.total)>10" class="record-pagination" aria-label="学习记录分页"><button :disabled="loading || page<=1" @click="go(page-1)">上一页</button><span>{{ page }} / {{ Math.ceil(Number(records.total)/10) }} 页 · {{ records.total }} 条</span><button :disabled="loading || page*10>=Number(records.total)" @click="go(page+1)">下一页</button></nav>
  </section>
</template>
<script setup>
import { computed, onUnmounted, reactive, ref, watch } from 'vue'
import { api } from '../api/request'
const props=defineProps({ refreshKey:{type:String,default:''} })
const stats=ref({days:[]}),records=ref({items:[],total:0}),filters=reactive({state:'',date:''}),page=ref(1),loading=ref(false),error=ref('')
const labels={RUNNING:'进行中',PAUSED:'已暂停',COMPLETED:'已完成',ENDED:'提前结束'}
const maxDay=computed(()=>Math.max(60000,...(stats.value.days || []).map(d=>Number(d.focusMs))))
let version=0,disposed=false
function formatDate(value){return new Date(Number(value)).toLocaleString('zh-CN',{month:'2-digit',day:'2-digit',hour:'2-digit',minute:'2-digit'})}
async function load(){const current=++version;loading.value=true;try{const [history,summary]=await Promise.all([api('/study/records',{page:page.value,...filters}),api('/study/stats')]);if(!disposed && current===version){records.value=history;stats.value=summary;error.value=''}}catch(e){if(!disposed && current===version)error.value=e.message}finally{if(current===version)loading.value=false}}
function applyFilters(){page.value=1;load()}
function go(value){page.value=value;load()}
watch(()=>props.refreshKey,load,{immediate:true})
onUnmounted(()=>{disposed=true;version++})
</script>
<style scoped>
.study-records{min-width:0;padding:24px;border:1px solid #e0e8e1;border-radius:18px;background:#fff;color:#21483b}.records-heading{display:flex;justify-content:space-between;align-items:center;gap:12px}.records-heading small{font-size:10px;letter-spacing:1.5px;color:#789080}.records-heading h2{font-size:18px;margin:4px 0 0}.records-heading button{font-size:12px;padding:8px 10px}.week-summary{display:flex;gap:36px;margin:22px 0 10px}.week-summary>div{display:flex;align-items:baseline;gap:8px}.week-summary strong{font-size:26px;font-weight:500}.week-summary span{font-size:11px;color:#728270}.week-bars{display:grid;grid-template-columns:repeat(7,minmax(0,1fr));gap:12px;padding:12px 0 22px}.week-day{text-align:center;min-width:0}.week-day>span,.week-day>small{font-size:10px;color:#73826f}.bar-track{display:flex;align-items:flex-end;justify-content:center;height:76px;margin:6px auto;border-bottom:1px solid #e7eee4}.bar-track i{width:50%;max-width:24px;min-height:2px;border-radius:4px 4px 0 0;background:#87af91}.record-filters{display:grid;grid-template-columns:1fr 1fr auto;gap:10px;align-items:end;border-top:1px solid #eef2ec;padding-top:18px}.record-filters label{display:block;font-size:12px;color:#6c7e68}.record-filters select,.record-filters input{width:100%;min-width:0;margin-top:6px;font-size:12px}.record-filters button{font-size:12px;white-space:nowrap}.records-list{list-style:none;padding:0;margin:18px 0 0}.records-list li{display:flex;align-items:center;gap:14px;padding:14px 0;border-top:1px solid #eef2ec;font-size:12px}.records-list li>div{flex:1;min-width:0}.records-list strong{display:block;font-size:13px;font-weight:500;overflow-wrap:anywhere}.records-list small{display:block;color:#83917f;font-size:11px;margin-top:4px}.records-list li>span{flex:none}.record-state{color:#63805e}.record-pagination{display:flex;flex-wrap:wrap;align-items:center;justify-content:center;gap:10px;margin-top:16px}.record-pagination button{font-size:12px}.record-pagination span{font-size:11px;color:#73856d}.records-empty{font-size:13px;line-height:1.8;color:#798a73;padding:16px 0;margin:0}.record-error{color:#925e37;font-size:13px}button:focus-visible{outline:2px solid #367958;outline-offset:3px}@media(max-width:520px){.study-records{padding:20px}.record-filters{grid-template-columns:1fr 1fr}.record-filters button{grid-column:1/-1}.week-summary{gap:20px;flex-wrap:wrap}.week-summary>div{gap:5px}.records-list li{gap:8px}.week-bars{gap:6px}}
</style>
