<template>
  <p v-if="loading" class="panel" role="status">正在加载公告…</p>
  <section v-else-if="error" class="panel" role="alert"><h1>公告加载失败</h1><p>{{ error }}</p><button @click="loadDetail">重新加载公告</button> <router-link to="/news-list">返回公告列表</router-link></section>
  <div v-else-if="data">
    <router-link to="/news-list">&larr; 返回列表</router-link>
    <div class="eyebrow">CAMPUS STUDY / TURBOROOM</div>
    <h1>{{ data.newsTitle }}</h1>
    <p class="muted">{{ data.newsCateName }}</p>

    <div class="layout">
      <section>
        <img
          v-if="coverUrl"
          class="cover detail-cover"
          loading="lazy"
          :src="coverUrl"
          :alt="data.newsTitle"
        >
        <div v-else class="cover-placeholder" aria-hidden="true">专注空间</div>
        <div class="panel">
          <h2>公告正文</h2>
          <div v-for="(node, i) in richContent" :key="i">
            <img v-if="node.type === 'img'" class="rich" :src="node.val" alt="公告配图">
            <p v-else class="rich">{{ node.val }}</p>
          </div>
          <button @click="toggleFav">{{ isFav ? '取消收藏' : '收藏' }}</button>
        </div>
      </section>
      <aside class="panel">
        <h2>校园公告</h2>
        <p>{{ obj.desc }}</p>
        <router-link to="/news-list">更多校园资讯 &rarr;</router-link>
      </aside>
    </div>
  </div>
  <div v-else class="empty">内容已下架或不存在</div>
</template>

<script setup>
import { ref, computed, onMounted, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { api } from '../../api/request'
import { useUserStore } from '../../stores/user'
import { useToast } from '../../composables/useToast'
import { parseJson, getImageUrl, getRichContent, historyAdd } from '../../composables/useHelpers'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const { toast } = useToast()

const loading = ref(true), error = ref('')
let version = 0
const data = ref(null)
const isFav = ref(false)

const obj = computed(() => data.value ? parseJson(data.value.newsObj) : {})
const coverUrl = computed(() => {
  const raw = Array.isArray(obj.value.cover) ? obj.value.cover[0] : obj.value.cover
  return getImageUrl(raw)
})
const richContent = computed(() => {
  if (!data.value) return []
  if (obj.value.content) return getRichContent(obj.value.content)
  const content = data.value.newsContent || ''
  if (!content) return getRichContent(obj.value.content)
  return getRichContent(content)
})

async function toggleFav() {
  if (!userStore.cust) { router.push('/login'); return }
  try {
    const r = await api('/fav/update', {
      oid: route.query.id,
      title: data.value.newsTitle,
      type: '公告',
      path: `#/news?id=${route.query.id}`
    })
    isFav.value = r.isFav
    toast(r.isFav ? '已收藏' : '已取消收藏')
  } catch (e) { toast(e.message) }
}

async function loadDetail() {
  const current = ++version, id = route.query.id
  loading.value = true; error.value = ''; data.value = null; isFav.value = false
  try {
    const result = await api('/news/view', { id })
    if (current !== version) return
    data.value = result
    if (result) {
      historyAdd('news', id, result.newsTitle)
      if (userStore.cust) {
        try { const fav = await api('/fav/is', { oid: id }); if (current === version) isFav.value = fav.isFav } catch {}
      }
    }
  } catch (e) { if (current === version) error.value = e.message }
  finally { if (current === version) loading.value = false }
}
onMounted(loadDetail)
watch(() => route.query.id, loadDetail)
</script>
