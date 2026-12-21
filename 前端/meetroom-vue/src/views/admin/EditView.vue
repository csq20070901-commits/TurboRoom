<template>
  <div>
    <div class="eyebrow">CAMPUS STUDY / TURBOROOM</div>
    <h1>{{ id ? '编辑' : '新增' }}{{ typeLabel }}</h1>

    <div class="panel form">
      <div v-if="error" class="notice error" role="alert">{{ error }}</div>
      <p v-if="loading" role="status">正在加载记录…</p>
      <button v-if="loadError" type="button" :disabled="loading || submitting" @click="loadRecord">重新加载记录</button>
      <form @submit.prevent="handleSave">
        <fieldset class="form-fields" :disabled="loading || !loaded || submitting">
        <div class="field">
          <label>{{ type === 'mgr' ? '管理账号' : type === 'meet' ? '场地名称' : '公告标题' }} *</label>
          <input v-model="form.title" required minlength="4" maxlength="50">
        </div>

        <template v-if="type !== 'mgr'">
          <div class="field">
            <label>分类 *</label>
            <select v-model="form.cateId" required>
              <option v-for="(c, i) in cats" :key="i" :value="i + 1">{{ c }}</option>
            </select>
          </div>
          <div class="field">
            <label>排序值</label>
            <input type="number" v-model="form.order" min="0" max="9999">
          </div>
        </template>

        <template v-if="type === 'meet'">
          <div class="field">
            <label>每时段人数上限 *</label>
            <input type="number" v-model="form.maxCnt" min="1" max="10000" required>
          </div>
        </template>

        <template v-if="type !== 'mgr'">
          <div class="field">
            <label>封面图片地址</label>
            <input type="text" v-model.trim="form.cover" aria-label="封面图片地址" placeholder="/pic/图片路径 或 https://图片网址">
            <small>支持站内图片路径或完整的 HTTP/HTTPS 网址，也可使用下方图片上传。</small>
          </div>
          <div class="field">
            <label>上传封面</label>
            <input type="file" ref="fileInput" accept="image/png,image/jpeg">
          </div>
        </template>

        <template v-if="type === 'meet'">
          <div class="field">
            <label>预约时段（每行一条）*</label>
            <textarea v-model="form.time" required></textarea>
            <small>例如 08:00-10:00；最多 15 个时段。</small>
          </div>
          <div class="field">
            <label>场地特色（用逗号分隔）</label>
            <input v-model="form.tag" maxlength="200">
          </div>
          <div class="field">
            <label>预约须知 *</label>
            <textarea v-model="form.desc" required></textarea>
          </div>
          <div class="field">
            <label>正文配图地址（每行一张）</label>
            <textarea v-model="form.descImages"></textarea>
            <small>可选，图片会展示在正文后。</small>
          </div>
        </template>

        <template v-if="type === 'news'">
          <div class="field">
            <label>公告简介 *</label>
            <textarea v-model="form.desc" required minlength="2" maxlength="200"></textarea>
          </div>
          <div class="field">
            <label>公告正文 *</label>
            <textarea v-model="form.content" required></textarea>
          </div>
          <div class="field">
            <label>正文配图地址（每行一张）</label>
            <textarea v-model="form.contentImages"></textarea>
          </div>
        </template>

        <template v-if="type === 'mgr'">
          <div class="field">
            <label>姓名</label>
            <input v-model="form.desc" maxlength="30">
          </div>
          <div class="field">
            <label>手机</label>
            <input type="tel" v-model="form.phone">
          </div>
          <div class="field">
            <label>{{ id ? '新密码（留空不修改）' : '密码' }} {{ id ? '' : '*' }}</label>
            <input type="password" v-model="form.password" :required="!id" minlength="6" maxlength="30">
          </div>
          <div class="field">
            <label>角色</label>
            <select v-model="form.mgrType">
              <option :value="0">普通管理员</option>
              <option :value="1">超级管理员</option>
              <option :value="9">其他管理人员</option>
            </select>
          </div>
        </template>

        <SpecularButton
          class="primary"
          size="lg"
          :radius="14"
          tint="#1a7a6b"
          :tintOpacity="0.2"
          textColor="#ffffff"
          lineColor="#ffffff"
          baseColor="#1a7a6b"
          :intensity="0.9"
          :idleIntensity="0.4"
          type="submit"
          :disabled="submitting || loading || !loaded"
        >
          {{ submitting ? '保存中...' : '保存' }}
        </SpecularButton>
        </fieldset>
      </form>
    </div>
  </div>
</template>

<script setup>
import { ref, reactive, computed, watch, onBeforeUnmount } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { api, uploadFile } from '../../api/request'
import { useToast } from '../../composables/useToast'
import { categories, newsCategories, parseJson, parseContent } from '../../composables/useHelpers'

const route = useRoute()
const router = useRouter()
const { toast } = useToast()

const type = computed(() => route.query.type || 'meet')
const id = computed(() => route.query.id || '')
const typeLabel = computed(() => ({ meet: '场地', news: '公告', mgr: '管理员' }[type.value]))
const cats = computed(() => type.value === 'meet' ? categories : newsCategories)

const emptyForm = {
  title: '', cateId: 1, order: 0, maxCnt: 20,
  cover: '', time: '', tag: '', desc: '', content: '',
  descImages: '', contentImages: '',
  phone: '', password: '', mgrType: 0
}
const form = reactive({ ...emptyForm })
const fileInput = ref(null)
const error = ref('')
const submitting = ref(false)
const loading = ref(false), loaded = ref(false), loadError = ref(false)
let version = 0

async function loadRecord() {
  const request = ++version
  const recordType = type.value, recordId = id.value
  loading.value = true
  loaded.value = false
  loadError.value = false
  error.value = ''
  Object.assign(form, emptyForm)
  if (fileInput.value) fileInput.value.value = ''
  try {
    if (!['meet', 'news', 'mgr'].includes(recordType)) throw new Error('记录类型无效，请从管理列表重新进入。')
    if (recordId) {
      const prefix = recordType === 'mgr' ? 'admin' : recordType
      const r = await api(`/admin/${recordType}/detail`, { id: recordId })
      if (request !== version) return
      if (!r) throw new Error('记录不存在，请返回列表重新选择。')
      const obj = parseJson(r[prefix + 'Obj'], {})
      form.title = r[prefix + 'Title'] || r[prefix + 'Name'] || ''
      form.cateId = r[prefix + 'CateId'] || 1
      form.order = r[prefix + 'Order'] || 0
      if (type.value === 'meet') {
        form.maxCnt = r.meetMaxCnt || 20
        form.time = (obj.time || []).map(t => t.title).join('\n')
        form.tag = (obj.tag || []).join(',')
        form.cover = Array.isArray(obj.cover) ? obj.cover[0] : obj.cover || ''
        const descArr = parseJson(obj.desc, [])
        if (Array.isArray(descArr)) {
          form.desc = descArr.filter(n => n.type === 'text').map(n => n.val).join('\n\n')
          form.descImages = descArr.filter(n => n.type === 'img').map(n => n.val).join('\n')
        } else { form.desc = String(obj.desc || '') }
      } else if (type.value === 'news') {
        form.cover = Array.isArray(obj.cover) ? obj.cover[0] : obj.cover || ''
        form.desc = obj.desc || ''
        const contentArr = parseJson(obj.content, [])
        if (Array.isArray(contentArr)) {
          form.content = contentArr.filter(n => n.type === 'text').map(n => n.val).join('\n\n')
          form.contentImages = contentArr.filter(n => n.type === 'img').map(n => n.val).join('\n')
        } else { form.content = String(obj.content || '') }
      } else {
        form.desc = r.adminDesc || ''
        form.phone = r.adminPhone || ''
        form.mgrType = r.adminType ?? 0
      }
    }
    loaded.value = true
  } catch (e) {
    if (request === version) { error.value = e.message; loadError.value = true }
  } finally {
    if (request === version) loading.value = false
  }
}
watch([type, id], loadRecord, { immediate: true })
onBeforeUnmount(() => { version++ })

async function handleSave() {
  if (submitting.value || loading.value || !loaded.value) return
  // Snapshot both the record identity and draft before upload/detail requests.
  const request = version
  const recordType = type.value, recordId = id.value
  const draft = { ...form }
  const categoryNames = [...cats.value]
  const file = fileInput.value?.files?.[0]
  error.value = ''
  submitting.value = true
  try {
    let input = { ...draft }

    if (recordType === 'mgr') {
      input = {
        name: draft.title,
        desc: draft.desc,
        phone: draft.phone,
        type: Number(draft.mgrType),
        ...(recordId ? { id: recordId } : {})
      }
      if (draft.password) input.password = draft.password
      else delete input.password
    } else {
      let url = draft.cover
      if (file) url = await uploadFile(file)
      if (request !== version) return
      if (!url) throw new Error('请填写封面地址或上传图片')
      url = url.trim()
      if (!/^\/(?![\/])[^\s\\]*$/.test(url) && !/^https?:\/\/[^\s]+$/i.test(url)) throw new Error('封面地址须为站内路径或 HTTP/HTTPS 网址')

      const previous = recordId ? await api(`/admin/${recordType}/detail`, { id: recordId }) : null
      if (request !== version) return
      if (recordId && !previous) throw new Error('记录已不存在，请返回列表核对后再操作。')
      const oldObj = recordId ? parseJson(previous[recordType + 'Obj'], {}) : {}

      if (recordType === 'meet') {
        const times = draft.time.split('\n').map(s => s.trim()).filter(Boolean)
        if (!times.length || times.length > 15) throw new Error('请填写 1–15 个预约时段')
        const values = {
          ...oldObj,
          cover: [url],
          time: times.map(title => ({ title })),
          tag: draft.tag.split(/[,，]/).map(s => s.trim()).filter(Boolean),
          desc: parseContent(draft.desc, draft.descImages, oldObj.desc)
        }
        input = {
          title: draft.title,
          cateId: Number(draft.cateId),
          cateName: categoryNames[Number(draft.cateId) - 1],
          order: Number(draft.order),
          maxCnt: Number(draft.maxCnt),
          ...(recordId ? { id: recordId } : {}),
          forms: JSON.stringify([
            { mark: 'cover', title: '封面图', type: 'image', val: JSON.stringify(values.cover) },
            { mark: 'time', title: '预约时段设置', type: 'rows', val: JSON.stringify(values.time) },
            { mark: 'tag', title: '特色', type: 'checkbox', val: JSON.stringify(values.tag) },
            { mark: 'desc', title: '预约须知', type: 'content', val: JSON.stringify(values.desc) }
          ]),
          obj: JSON.stringify({ cover: values.cover, time: values.time, tag: values.tag, desc: values.desc })
        }
      } else {
        const values = {
          ...oldObj,
          cover: [url],
          desc: draft.desc,
          content: parseContent(draft.content, draft.contentImages, oldObj.content)
        }
        input = {
          title: draft.title,
          cateId: Number(draft.cateId),
          cateName: categoryNames[Number(draft.cateId) - 1],
          order: Number(draft.order),
          ...(recordId ? { id: recordId } : {}),
          forms: JSON.stringify([
            { mark: 'desc', title: '简介', type: 'textarea', val: values.desc },
            { mark: 'content', title: '详细内容', type: 'content', val: JSON.stringify(values.content) },
            { mark: 'cover', title: '封面图', type: 'image', val: JSON.stringify(values.cover) }
          ]),
          obj: JSON.stringify({ desc: values.desc, content: values.content, cover: values.cover })
        }
      }
    }

    if (request !== version) return
    await api(`/admin/${recordType}/${recordId ? 'edit' : 'insert'}`, input)
    if (request !== version) return
    toast('已保存')
    router.push(recordType === 'meet' ? '/admin/meets' : recordType === 'news' ? '/admin/news' : '/admin/managers')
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
