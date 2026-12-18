<template>
  <div class="operations"><h1>资源运营与知识库</h1><p>统计来源于真实预约、候补和 AI 任务记录。</p><p v-if="error" role="alert">{{ error }}</p><button :disabled="busy" @click="load">刷新统计</button>
    <section class="panel" v-for="(rows, key) in summary" :key="key"><h2>{{ labels[key] || key }}</h2><div class="table-wrap"><table><thead><tr><th v-for="column in Object.keys(rows[0] || {})" :key="column">{{ columns[column] || column }}</th></tr></thead><tbody><tr v-for="(row,index) in rows" :key="index"><td v-for="(value,column) in row" :key="column">{{ column === 'state' ? (states[value] || value) : value }}</td></tr></tbody></table><p v-if="!rows.length">暂无数据</p></div></section>
    <section class="panel"><h2>场地设施与位置</h2><p>填写已核实的设施，用于推荐中的硬条件筛选；未知设施不会被视为满足。</p><form @submit.prevent="saveFeature"><label>场地<select @change="selectFeature" :value="feature.meetId"><option :value="0">请选择</option><option v-for="venue in venues" :key="venue.meetId" :value="venue.meetId">{{ venue.title }}</option></select></label><label>位置<input v-model="feature.location" maxlength="200"></label><label>设备（如投影、插座、空调）<input v-model="feature.equipment" maxlength="500"></label><label class="check"><input v-model="feature.accessible" type="checkbox">已确认有无障碍设施</label><button :disabled="busy || !feature.meetId">保存场地设施</button></form></section>
    <section class="panel"><h2>知识库资料</h2><p>资料保存后会自动按片段建立中文全文索引，请明确来源与版本；检索返回匹配条款。</p><form @submit.prevent="save"><label>标题<input v-model="form.title" required maxlength="200"></label><label>来源<input v-model="form.source" required maxlength="500"></label><label>版本<input v-model="form.version" required maxlength="80"></label><label>正文<textarea v-model="form.content" required maxlength="10000"></textarea></label><label class="check"><input v-model="form.enabled" type="checkbox">启用资料</label><button :disabled="busy">保存资料</button><button type="button" @click="reset">新建资料</button></form><article v-for="doc in docs" :key="doc.id" class="record"><span>{{ doc.title }} · {{ doc.version }} · {{ doc.enabled ? '已启用' : '已停用' }}</span><button type="button" @click="Object.assign(form,doc)">编辑</button></article></section>
  </div>
</template>
<script setup>
import { onMounted, reactive, ref } from 'vue'
import { api } from '../../api/request'
const summary=ref({}),docs=ref([]),error=ref(''),busy=ref(false),form=reactive({id:0,title:'',source:'',version:'',content:'',enabled:true})
const venues=ref([]),feature=reactive({meetId:0,location:'',equipment:'',accessible:false})
function selectFeature(event){const row=venues.value.find(x=>String(x.meetId)===event.target.value);if(row)Object.assign(feature,row,{accessible:Boolean(row.accessible)})}
async function saveFeature(){busy.value=true;try{await api('/admin/venue/features/save',{...feature})}catch(e){error.value=e.message;busy.value=false;return}await load()}
const labels={dailyBookings:'每日预约与到场',conversion:'候补转化数量',bookingStates:'预约状态与签到',popularSlots:'热门时段',waitlistStates:'候补分配',aiStates:'AI 任务状态'}
const columns={day:'日期',cancelled:'已取消',noShow:'未签到释放',waitlistTotal:'候补总数',confirmed:'已确认',expired:'已过期',state:'状态',total:'数量',checkedIn:'已签到数量',slot:'时段',averageElapsedMs:'平均任务耗时（毫秒）'}
const states={0:'已取消',1:'有效预约',2:'已完成',3:'未签到释放',WAITING:'排队中',OFFERED:'待确认',CONFIRMED:'已确认',EXPIRED:'已过期',CANCELLED:'已取消',CONFLICT:'冲突退出',QUEUED:'排队中',RUNNING:'生成中',COMPLETED:'已完成',FAILED:'失败'}
function reset(){Object.assign(form,{id:0,title:'',source:'',version:'',content:'',enabled:true})}
async function load(){busy.value=true;try{[summary.value,docs.value,venues.value]=await Promise.all([api('/admin/operations/summary'),api('/admin/knowledge/list'),api('/admin/venue/features')]);error.value=''}catch(e){error.value=e.message}finally{busy.value=false}}
async function save(){busy.value=true;try{await api('/admin/knowledge/save',{...form});reset()}catch(e){error.value=e.message;busy.value=false;return}await load()}
onMounted(load)
</script>
<style scoped>
.operations{max-width:1100px}.operations h1{font-size:28px}.operations h2{font-size:20px;margin-bottom:14px}.operations form{display:grid;gap:12px}.operations label{display:block}.operations textarea{min-height:160px}.operations th,.operations td{padding:12px}.operations .table-wrap{max-width:100%}
</style>
