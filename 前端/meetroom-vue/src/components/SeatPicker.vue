<template><section class="seat-picker"><p v-if="error" class="notice error" role="alert">{{ error }}</p><button type="button" @click="load" :disabled="loading">刷新座位</button><template v-if="data.enabled"><h2>选择座位</h2><p class="muted">可选具体座位，也可由系统分配。库存以提交结果为准。</p><div class="seat-grid"><button type="button" :class="{selected:modelValue===0}" :aria-pressed="modelValue===0" @click="$emit('update:modelValue',0)">自动分配</button><button v-for="s in data.seats" :key="s.number" type="button" :disabled="!s.enabled || s.occupied || loading" :class="{selected:modelValue===Number(s.number)}" :aria-pressed="modelValue===Number(s.number)" @click="$emit('update:modelValue',Number(s.number))">{{ s.number }}号{{ !s.enabled?'·维护':s.occupied?'·已占':'' }}</button></div></template></section></template>
<script setup>
import { ref,watch } from 'vue'
import { api } from '../api/request'
const props=defineProps({meetId:[String,Number],day:String,time:String,modelValue:{type:Number,default:0}})
const emit=defineEmits(['update:modelValue'])
const data=ref({enabled:false,seats:[]}),loading=ref(false),error=ref('');let version=0
async function load(){const current=++version;loading.value=true;try{const r=await api('/meet/seats',{meetId:props.meetId,day:props.day,time:props.time});if(current===version){data.value=r;error.value='';const chosen=(r.seats||[]).find(s=>Number(s.number)===props.modelValue);if(props.modelValue && (!r.enabled || !chosen || !chosen.enabled || chosen.occupied))emit('update:modelValue',0)}}catch(e){if(current===version)error.value=e.message}finally{if(current===version)loading.value=false}}
watch(()=>[props.meetId,props.day,props.time],()=>{data.value={enabled:false,seats:[]};emit('update:modelValue',0);load()},{immediate:true})
</script>
<style scoped>.seat-picker{margin:16px 0}.seat-grid{display:grid;grid-template-columns:repeat(auto-fill,minmax(85px,1fr));gap:8px;margin:12px 0}.seat-grid button{font-size:12px;min-height:42px}.seat-grid button.selected{background:#226b53;color:white}.seat-grid button:disabled{background:#ecefeb;color:#838b83}</style>
