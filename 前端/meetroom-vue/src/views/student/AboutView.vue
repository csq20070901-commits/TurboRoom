<template>
  <div>
    <div class="eyebrow">CAMPUS STUDY / TURBOROOM</div>
    <h1>关于我们</h1>
    <article class="panel">
      <p v-if="loading" role="status">正在加载内容…</p>
      <div v-else-if="error" role="alert"><p>{{ error }}</p><button @click="loadContent">重新加载内容</button></div>
      <div v-else-if="content && content.length">
        <div v-for="(node, i) in content" :key="i">
          <img v-if="node.type === 'img'" class="rich" :src="node.val" alt="配图">
          <p v-else class="rich">{{ node.val }}</p>
        </div>
      </div>
      <div v-else class="empty">暂未配置内容</div>
    </article>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { api } from '../../api/request'
import { getRichContent } from '../../composables/useHelpers'

const content = ref(null)
const loading = ref(true), error = ref('')

async function loadContent() {
  loading.value = true; error.value = ''
  try {
    const r = await api('/setup/get', { key: 'SETUP_CONTENT_ABOUT' })
    content.value = r ? getRichContent(r) : null
  } catch (e) { error.value = e.message }
  finally { loading.value = false }
}
onMounted(loadContent)
</script>
