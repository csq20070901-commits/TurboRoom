<template>
  <section class="panel" style="margin:20px 0">
    <h2>座位管理</h2>
    <p class="muted">按编号生成座位，学生端以网格展示。已有预约的座位不能移除或封锁。</p>
    <p v-if="error" class="notice error" role="alert">{{ error }}</p>
    <p v-if="loading" role="status">正在加载座位设置…</p>
    <button v-if="!loaded && !loading" type="button" @click="load">重新加载座位设置</button>
    <p v-if="saved" role="status">座位设置已保存</p>
    <form @submit.prevent="save"><fieldset :disabled="busy || loading || !loaded">
      <label><input type="checkbox" v-model="enabled">启用选座</label>
      <label class="field">座位数量<input type="number" v-model.number="count" min="1" max="200" required></label>
      <label class="field">维护封锁座位编号（用逗号分隔）<input v-model="blocked" placeholder="例如：3,8"></label>
      <button>{{ busy ? '保存中…' : '保存座位设置' }}</button>
    </fieldset></form>
  </section>
</template>
<script setup>
import { ref, watch, onBeforeUnmount } from 'vue'
import { api } from '../api/request'
const props = defineProps({ meetId: [String, Number] })
const enabled = ref(false), count = ref(20), blocked = ref('')
const busy = ref(false), loading = ref(false), loaded = ref(false), error = ref(''), saved = ref(false)
let version = 0
async function load() {
  const current = ++version, id = props.meetId
  loaded.value = false; loading.value = true; error.value = ''; saved.value = false
  try {
    const r = await api('/admin/meet/seats', { meetId: id })
    if (current !== version) return
    enabled.value = !!r.enabled
    const seats = Array.isArray(r.seats) ? r.seats : []
    count.value = seats.length || 20
    blocked.value = seats.filter(s => !s.enabled).map(s => s.number).join(',')
    loaded.value = true
  } catch (e) { if (current === version) error.value = e.message }
  finally { if (current === version) loading.value = false }
}
watch(() => props.meetId, load, { immediate: true })
onBeforeUnmount(() => { version++ })
watch([enabled, count, blocked], () => { saved.value = false })
async function save() {
  if (busy.value || loading.value || !loaded.value) return
  const current = version, id = props.meetId
  busy.value = true; error.value = ''; saved.value = false
  try {
    const numbers = blocked.value.split(/[,，\s]+/).filter(Boolean).map(Number)
    if (!Number.isInteger(count.value) || count.value < 1 || count.value > 200 || numbers.some(n => !Number.isInteger(n) || n < 1 || n > count.value)) {
      throw new Error('座位数量须为1至200的整数，封锁编号须为范围内的整数')
    }
    await api('/admin/meet/seats/save', { meetId: id, count: count.value, enabled: enabled.value, blocked: [...new Set(numbers)] })
    if (current === version) saved.value = true
  } catch (e) { if (current === version) error.value = e.message }
  finally { busy.value = false }
}
</script>
