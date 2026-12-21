export const categories = ['图书馆', '教学楼', '实验室', '院系楼', '考研自习室', '其他']
export const buildings = ['主图书馆', '文观楼', '明德楼', '理化楼', '计算机实验中心', '群观楼', '经管楼', '考研基地', '大学生活动中心', '体育馆']
export const newsCategories = ['公告通知', '校园动态']

export const userFields = [
  ['sex', '性别', 'select', ['男', '女']],
  ['birth', '出生年月', 'date'],
  ['college', '学院系所', 'text'],
  ['major', '所学专业', 'text'],
  ['item', '班级', 'text'],
  ['year', '入学年份', 'number'],
  ['no', '学号', 'text']
]

export const joinFields = [
  ['name', '姓名', 'text'],
  ['phone', '手机', 'tel']
]

export function parseJson(value, fallback = {}) {
  if (typeof value !== 'string') return value ?? fallback
  try { return JSON.parse(value) } catch { return fallback }
}

export function getImageUrl(value) {
  if (typeof value !== 'string') return ''
  try {
    const u = new URL(value, location.origin)
    if (!['http:', 'https:'].includes(u.protocol)) return ''
    if (u.pathname.startsWith('/pic/')) return u.pathname
    return u.href
  } catch { return '' }
}

export function getCover(obj, title, extra = '') {
  const value = parseJson(obj)
  const url = getImageUrl(Array.isArray(value.cover) ? value.cover[0] : value.cover)
  return url
    ? { url, title }
    : null
}

export function getRichContent(value) {
  const content = parseJson(value, value)
  if (!Array.isArray(content)) {
    return [{ type: 'text', val: typeof content === 'string' ? content : '' }]
  }
  return content
}

export function statusText(r) {
  return Number(r.meetJoinStatus) === 2 ? '已完成'
    : Number(r.meetJoinStatus) === 3 ? '未签到已释放'
    : Number(r.meetJoinStatus) === 0 ? '已取消'
    : Number(r.meetJoinIsCheck) === 1 ? '已签到'
    : '待签到'
}

export function historyAdd(type, id, title) {
  const raw = localStorage.getItem('turboroom.history')
  let old = []
  try { old = JSON.parse(raw) || [] } catch {}
  const list = [
    { type, id, title, time: new Date().toLocaleString() },
    ...old.filter(x => !(x.type === type && String(x.id) === String(id)))
  ].slice(0, 60)
  localStorage.setItem('turboroom.history', JSON.stringify(list))
}

export function getHistory() {
  try {
    return JSON.parse(localStorage.getItem('turboroom.history')) || []
  } catch { return [] }
}

export function clearHistory() {
  localStorage.removeItem('turboroom.history')
}

export function favouriteLink(record) {
  if (/^#\/(meet|news)\?id=\d+$/.test(record.favPath || '')) return record.favPath
  const type = /news|公告|文章/.test(record.favType + ' ' + record.favPath) ? 'news' : 'meet'
  return `#/${type}?id=${encodeURIComponent(record.favOid)}`
}

export function buildPayload(schema, values) {
  const forms = schema.map(([mark, title, type]) => ({
    mark,
    title,
    type: type === 'tel' ? 'mobile' : type === 'number' ? 'year' : type,
    val: values[mark]
  }))
  return {
    forms: JSON.stringify(forms),
    obj: JSON.stringify(Object.fromEntries(forms.map(f => [f.mark, f.val])))
  }
}

export function parseContent(text, images = '', original = []) {
  const old = parseJson(original, [])
  const urls = images.split('\n').map(s => s.trim()).filter(Boolean)
  if (
    Array.isArray(old) &&
    old.filter(n => n.type === 'text').map(n => n.val).join('\n\n') === text &&
    old.filter(n => n.type === 'img').map(n => n.val).join('\n') === images
  ) return old

  if (!text.trim()) throw new Error('请填写正文内容')
  for (const url of urls) {
    let parsed
    try { parsed = new URL(url, location.origin) } catch { throw new Error('404') }
    if (!['http:', 'https:'].includes(parsed.protocol)) throw new Error('正文配图必须使用 http 或 https 地址')
  }
  return [{ type: 'text', val: text }, ...urls.map(val => ({ type: 'img', val }))]
}

export function exportDownload(url) {
  const parsed = new URL(url, location.origin)
  if (!['https:', 'http:'].includes(parsed.protocol)) throw new Error('下载地址无效')
  const a = document.createElement('a')
  a.href = parsed.href
  a.rel = 'noopener'
  a.target = '_blank'
  a.click()
}

// Legacy seed categories and current navigation share one cover policy.
export function venueCover(item) {
  const name = item?.meetCateName || ''
  const obj = parseJson(item?.meetObj)
  const raw = Array.isArray(obj.cover) ? obj.cover[0] : obj.cover
  const url = getImageUrl(raw)
  const specific = url?.match(/^\/pic\/campus\/venues-v1\/([a-z-]+)\.jpg$/)
  if (specific) return `/images/campus/venues-v1/${specific[1]}.jpg`
  const sport = url?.match(/^\/pic\/sport-(badminton|basketball|football|volleyball|shuttlecock)\.png$/)
  if (sport) return `/images/campus/sports-v3/sport-${sport[1]}.jpg`
  if (url && !/^\/pic\/(?:cat-|teach-|meet-|lib-|lab-|dept-|ky-|other-)/.test(url)) return url
  const key = /图书/.test(name) ? 'library' : /考研|自习/.test(name) ? 'postgraduate'
    : /实验|机房|语音|计算机/.test(name) ? 'lab' : /院系|艺术|研讨/.test(name) ? 'department'
    : /教学|普通教室|阶梯/.test(name) ? 'teaching' : 'more'
  return `/images/campus/${key}.jpg`
}
