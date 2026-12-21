<template>
  <p v-if="loading" class="panel" role="status">正在加载用户资料…</p>
  <section v-else-if="error" class="panel" role="alert"><p>{{ error }}</p><button @click="loadDetail">重新加载资料</button></section>
  <div v-else-if="data">
    <div class="eyebrow">CAMPUS STUDY / TURBOROOM</div>
    <h1>用户资料</h1>
    <p class="muted">{{ data.userName }}</p>

    <div class="panel">
      <dl class="row-data">
        <dt>账号</dt>
        <dd>{{ data.userAccount }}</dd>
        <template v-for="f in forms" :key="f.mark">
          <dt>{{ f.title }}</dt>
          <dd>{{ f.val }}</dd>
        </template>
      </dl>
    </div>
  </div>
  <div v-else class="empty">用户不存在</div>
</template>

<script setup>
import { ref, onMounted, watch } from 'vue'
import { useRoute } from 'vue-router'
import { api } from '../../api/request'
import { parseJson } from '../../composables/useHelpers'

const route = useRoute()
const data = ref(null)
const loading = ref(true), error = ref('')
let version = 0
const forms = ref([])

async function loadDetail() {
  const current = ++version
  loading.value = true; error.value = ''; data.value = null; forms.value = []
  try {
    const r = await api('/admin/user/detail', { id: route.query.id })
    if (current !== version) return
    data.value = r
    forms.value = parseJson(r?.userForms, [])
  } catch (e) { if (current === version) error.value = e.message }
  finally { if (current === version) loading.value = false }
}
onMounted(loadDetail)
watch(() => route.query.id, loadDetail)
</script>
