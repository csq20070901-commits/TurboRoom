<template>
  <details class="study-preferences" @toggle="openForm">
    <summary>专注与休息设置</summary>
    <form @submit.prevent="save"><label>每日专注目标（分钟）<input v-model.number="form.dailyGoalMinutes" type="number" min="15" max="720" required></label><label>每轮结束后休息<select v-model.number="form.breakMinutes"><option :value="0">不自动休息</option><option v-for="value in [5,10,15]" :key="value" :value="value">{{ value }} 分钟</option></select></label><label>当日每完成四轮后休息<select v-model.number="form.longBreakMinutes" :disabled="form.breakMinutes === 0"><option v-for="value in [15,20,30]" :key="value" :value="value">{{ value }} 分钟</option></select></label><p>休息时间不计入专注时长。设置会同步到当前账号的其他设备，正在进行的休息保持原时长。</p><button :disabled="study.busy">保存设置</button><span v-if="saved" role="status">已保存</span><p v-if="study.error" role="alert">{{ study.error }}</p></form>
  </details>
</template>
<script setup>
import { reactive, ref } from 'vue'
import { useStudyStore } from '../stores/study'
const study=useStudyStore(),saved=ref(false),form=reactive({dailyGoalMinutes:120,breakMinutes:5,longBreakMinutes:15})
function openForm(event){if(event.target.open){Object.assign(form,{dailyGoalMinutes:120,breakMinutes:5,longBreakMinutes:15},study.snapshot?.preferences || {});saved.value=false}}
async function save(){try{await study.savePreferences({...form});saved.value=true}catch{}}
</script>
<style scoped>
.study-preferences{margin-top:18px;border-top:1px solid #e6ede3;padding-top:14px;font-size:12px}.study-preferences summary{color:#57754f;cursor:pointer;min-height:32px;padding:4px 0}.study-preferences form{display:grid;gap:12px;margin-top:12px}.study-preferences label{font-size:12px;color:#61775b}.study-preferences input,.study-preferences select{width:100%;margin-top:6px;font-size:12px;min-width:0}.study-preferences p{font-size:11px;line-height:1.8;color:#7b8a73;margin:0}.study-preferences button{font-size:12px;color:#356342}.study-preferences span{color:#376c3e;font-size:12px}
</style>
