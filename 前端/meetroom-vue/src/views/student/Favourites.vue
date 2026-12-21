<template>
  <div>
    <div class="eyebrow">CAMPUS STUDY / TURBOROOM</div>
    <h1>我的收藏</h1>

    <div class="panel">
      <p v-if="loading" role="status">正在加载收藏…</p>
      <div v-else-if="error" role="alert"><p>{{ error }}</p><button @click="loadData">重新加载收藏</button></div>
      <div v-else-if="list.length">
        <article v-for="item in list" :key="item.favOid" class="record">
          <a :href="getLink(item)">{{ item.favTitle }}</a>
          <SpecularButton
            size="sm"
            :radius="10"
            tint="#ef4444"
            :tintOpacity="0.1"
            textColor="#dc2626"
            lineColor="#ef4444"
            baseColor="#ef4444"
            :intensity="0.7"
            :idleIntensity="0.3"
            :disabled="removing"
            @click="handleRemove(item.favOid)"
          >
            移除收藏
          </SpecularButton>
        </article>
      </div>
      <div v-else class="empty">暂无收藏</div>
    </div>

    <AppPagination
      v-if="total > 0"
      :total="total"
      :page="page"
      :size="size"
      @navigate="handlePage"
    />
  </div>
</template>

<script setup>
import { ref, onMounted, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { api } from '../../api/request'
import { useToast } from '../../composables/useToast'
import { favouriteLink } from '../../composables/useHelpers'
import AppPagination from '../../components/AppPagination.vue'

const route = useRoute()
const router = useRouter()
const { toast } = useToast()

const list = ref([])
const loading = ref(true), error = ref('')
const removing = ref(false)
let version = 0
const total = ref(0)
const page = ref(1)
const size = ref(12)

function getLink(record) { return favouriteLink(record) }

async function loadData() {
  const current = ++version
  loading.value = true; error.value = ''
  try {
    const r = await api('/fav/my/list', { page: page.value, size: size.value, isTotal: true })
    if (current !== version) return
    list.value = r.list || []
    total.value = Number(r.total) || 0
  } catch (e) { if (current === version) error.value = e.message }
  finally { if (current === version) loading.value = false }
}

async function handleRemove(oid) {
  if (removing.value) return
  removing.value = true
  try {
    await api('/fav/del', { oid })
    list.value = list.value.filter(x => String(x.favOid) !== String(oid))
    total.value = Math.max(0, total.value - 1)
    toast('已移除收藏')
    if (!list.value.length && page.value > 1) handlePage(page.value - 1, size.value)
    else await loadData()
  } catch (e) { toast(e.message) }
  finally { removing.value = false }
}

function handlePage(p, s) {
  router.push({ path: '/favourites', query: { page: p, size: s } })
}

onMounted(() => { page.value = Number(route.query.page) || 1; size.value = Number(route.query.size) || 12; loadData() })
watch(() => route.query, () => {
  page.value = Number(route.query.page) || 1
  size.value = Number(route.query.size) || 12
  loadData()
})
</script>
