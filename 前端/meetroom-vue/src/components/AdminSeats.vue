<template><section class="panel" style="margin:20px 0"><h2>座位管理</h2><p class="muted">按编号生成座位，学生端以网格展示。已有预约的座位不能移除或封锁。</p><p v-if="error" class="notice error" role="alert">{{ error }}</p><form @submit.prevent="save"><fieldset :disabled="busy || !loaded"><label><input type="checkbox" v-model="enabled">启用选座</label><label class="field">座位数量<input type="number" v-model.number="count" min="1" max="200" required></label><label class="field">维护封锁座位编号（用逗号分隔）<input v-model="blocked" placeholder="例如：3,8"></label><button>{{ busy?'保存中…':'保存座位设置' }}</button></fieldset></form></section></template>
<script setup>
import { ref,watch } from 'vue'
import { api } from '../api/request'
const props=defineProps({meetId:[String,Number]});const enabled=ref(false),count=ref(20),blocked=ref(''),busy=ref(false),loaded=ref(false),error=ref('');let version=0
watch(()=>props.meetId,async id=>{const current=++version;loaded.value=false;try{const r=await api('/admin/meet/seats',{meetId:id});if(current!==version)return;enabled.value=!!r.enabled;const seats=Array.isArray(r.seats)?r.seats:[];count.value=seats.length||20;blocked.value=seats.filter(s=>!s.enabled).map(s=>s.number).join(',');loaded.value=true}catch(e){if(current===version)error.value=e.message}},{immediate:true})
async function save(){if(busy.value)return;busy.value=true;error.value='';try{await api('/admin/meet/seats/save',{meetId:props.meetId,count:count.value,enabled:enabled.value,blocked:blocked.value.split(/[,，\s]+/).filter(Boolean).map(Number)})}catch(e){error.value=e.message}finally{busy.value=false}}
</script>
