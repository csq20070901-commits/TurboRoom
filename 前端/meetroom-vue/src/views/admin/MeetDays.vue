<template>
  <div>
    <div class="eyebrow">CAMPUS STUDY / TURBOROOM</div>
    <h1>设置开放日期</h1>
    <p class="muted">{{ title }}</p>

    <AdminSeats :meet-id="route.query.id" />
    <section class="panel form" style="margin-bottom:20px">
      <h2>自动开放规则</h2>
      <p class="muted">按星期滚动开放未来日期；已有预约日期会保留。手动保存下方日期后暂停自动规则。</p>
      <p v-if="ruleError" class="notice error" role="alert">{{ ruleError }}</p>
      <form @submit.prevent="saveRule">
        <fieldset :disabled="ruleBusy || !ruleLoaded"><legend>每周开放日</legend>
          <label v-for="(name,i) in ['一','二','三','四','五','六','日']" :key="i" style="display:inline-flex;align-items:center;margin:8px"><input type="checkbox" v-model="rule.weekdays" :value="i+1">周{{ name }}</label>
          <label class="field">滚动天数<input type="number" v-model.number="rule.horizon" min="1" max="60" required></label>
          <label class="field">临时关闭日期（每行一个）<textarea v-model="rule.exclusions" placeholder="YYYY-MM-DD"></textarea></label>
          <label><input type="checkbox" v-model="rule.enabled">启用自动规则</label>
          <button class="primary">{{ ruleBusy ? '保存中…' : '保存规则并生成日期' }}</button>
        </fieldset>
      </form>
    </section>
    <div class="panel form manual-days">
      <div v-if="error" class="notice error" role="alert">{{ error }}</div>
      <p v-if="loading" role="status">正在加载开放日期…</p>
      <button v-if="loadError" type="button" :disabled="loading || submitting" @click="loadDays">重新加载日期</button>
      <form @submit.prevent="handleSave">
        <fieldset class="form-fields" :disabled="loading || !loaded || submitting">
        <div class="field">
          <label>日期（每行一条）*</label>
          <textarea v-model="days"></textarea>
          <small>使用 YYYY-MM-DD 格式，如 2026-10-15。</small>
        </div>
        <button class="primary" type="submit" :disabled="submitting || loading || !loaded">
          {{ submitting ? '保存中...' : '保存' }}
        </button>
        </fieldset>
      </form>
    </div>
  </div>
</template>

<script setup>
import AdminSeats from '../../components/AdminSeats.vue'
import { ref, watch, onBeforeUnmount } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { api } from '../../api/request'
import { useToast } from '../../composables/useToast'
import { parseJson } from '../../composables/useHelpers'

const route = useRoute()
const router = useRouter()
const { toast } = useToast()

const rule = ref({ weekdays:[1,2,3,4,5], horizon:14, exclusions:'', enabled:false })
const ruleError=ref(''),ruleBusy=ref(false),ruleLoaded=ref(false)
let ruleVersion=0
watch(()=>route.query.id,async id=>{
  const current=++ruleVersion;ruleLoaded.value=false;ruleError.value=''
  try { const r=await api('/admin/meet/open-rule',{meetId:id});if(current!==ruleVersion)return
    rule.value={weekdays:r.weekdays?JSON.parse(r.weekdays):[1,2,3,4,5],horizon:r.horizon||14,exclusions:r.exclusions?JSON.parse(r.exclusions).join('\n'):'',enabled:!!r.enabled};ruleLoaded.value=true
  } catch(e){if(current===ruleVersion)ruleError.value=e.message}
},{immediate:true})
async function saveRule(){
 if(ruleBusy.value || !ruleLoaded.value)return
 ruleBusy.value=true;ruleError.value=''
 try {await api('/admin/meet/open-rule/save',{meetId:route.query.id,...rule.value,exclusions:rule.value.exclusions.split(/\s+/).filter(Boolean)});toast('开放规则已保存');await loadDays()}
 catch(e){ruleError.value=e.message}finally{ruleBusy.value=false}
}
const title = ref('')
const days = ref('')
const error = ref('')
const submitting = ref(false)
const loading = ref(false), loaded = ref(false), loadError = ref(false)
let version = 0

async function loadDays() {
  const request = ++version
  const meetId = route.query.id
  loading.value = true
  loaded.value = false
  loadError.value = false
  error.value = title.value = days.value = ''
  try {
    if (!meetId) throw new Error('缺少场地编号，请返回场地列表重新选择。')
    const r = await api('/admin/meet/detail', { id: meetId })
    if (request !== version) return
    if (!r) throw new Error('场地不存在，请返回场地列表。')
    title.value = r?.meetTitle || ''
    const dates = parseJson(r.meetDays, [])
    if (!Array.isArray(dates) || dates.some(d => typeof d !== 'string')) throw new Error('开放日期格式异常，请联系管理员核对。')
    days.value = dates.join('\n')
    loaded.value = true
  } catch (e) {
    if (request === version) { error.value = e.message; loadError.value = true }
  } finally {
    if (request === version) loading.value = false
  }
}
watch(() => route.query.id, loadDays, { immediate: true })
onBeforeUnmount(() => { version++ })

async function handleSave() {
  if (submitting.value || loading.value || !loaded.value) return
  const request = version
  const meetId = route.query.id
  error.value = ''
  submitting.value = true
  try {
    const list = [...new Set(days.value.split(/\s+/).filter(Boolean))].sort()
    if (list.some(d => !/^\d{4}-\d{2}-\d{2}$/.test(d) || Number.isNaN(Date.parse(d)) || new Date(d).toISOString().slice(0, 10) !== d)) {
      throw new Error('请填写有效的 YYYY-MM-DD 日期')
    }
    await api('/admin/meet/set/days', { meetId, days: JSON.stringify(list) })
    if (request !== version) return
    toast('开放日期已保存')
    router.push('/admin/meets')
  } catch (e) {
    if (request === version) error.value = e.message
  } finally {
    submitting.value = false
  }
}
</script>
<style scoped>
.form-fields { border: 0; margin: 0; padding: 0; min-width: 0; }
</style>
