import { useUserStore } from '../stores/user'

function httpMessage(status) {
  if (status === 401) return '登录已失效，请重新登录后继续。'
  if (status === 403) return '当前账号无权执行此操作，请确认登录身份。'
  if (status === 404) return '暂时找不到此服务或内容，请返回上一页或联系管理员。'
  if (status === 413) return '上传内容过大，请压缩图片后重试。'
  if (status === 429) return '操作过于频繁，请稍等片刻后重试。'
  if (status >= 500) return '服务暂时不可用，请稍后重试；持续失败可联系管理员。'
  return '请求未能完成，请检查填写内容后重试。'
}

async function readResult(response, userStore, role) {
  // 网关可能返回 HTML，先按状态处理，避免把代理故障误报为 JSON 错误。
  if (response.status === 401) userStore.logout(role)
  if (!response.ok) throw new Error(httpMessage(response.status))
  let result
  try { result = await response.json() } catch (e) {
    if (e.name === 'AbortError' || e.name === 'TimeoutError') throw e
    throw new Error('暂时无法读取服务响应，请稍后重试；持续失败可联系管理员。')
  }
  if (!result || typeof result !== 'object' || !Number.isFinite(Number(result.code))) {
    throw new Error('暂时无法读取服务响应，请稍后重试；持续失败可联系管理员。')
  }
  if (Number(result.code) === 2401) {
    userStore.logout(role)
    throw new Error(httpMessage(401))
  }
  if (Number(result.code) !== 200) {
    // 保留可操作的业务提示，服务器故障及技术细节使用统一文案。
    const message = typeof result.msg === 'string' ? result.msg.trim() : ''
    const technical = /exception|java\.|jdbc|sqlstate|stacktrace|select .+ from|insert into|<html/i.test(message)
    throw new Error(Number(result.code) >= 500 && Number(result.code) < 600 || technical
      ? httpMessage(500) : message || '操作未完成，请检查填写内容后重试。')
  }
  return result.data
}

function transportError(error) {
  if (error.name === 'AbortError' || error.name === 'TimeoutError') {
    return new Error('请求超时，暂未确认操作结果。请先查看相关记录，再决定是否重试。')
  }
  if (error instanceof TypeError) return new Error('无法连接服务，请检查网络连接；若网络正常，请稍后重试或联系管理员。')
  return error
}

export async function api(route, body = {}, role, options = {}) {
  const userStore = useUserStore()
  if (!role) role = route.startsWith('/admin/') ? 'admin' : 'cust'
  const token = userStore.getToken(role)

  const controller = new AbortController()
  const abort = () => controller.abort()
  if (options.signal?.aborted) abort()
  options.signal?.addEventListener('abort', abort, { once: true })
  // AI 后端最多等待 45 秒，浏览器预留连接和响应时间。
  const timer = setTimeout(() => controller.abort(), route === '/ai/chat' ? 55000 : 18000)

  try {
    const response = await fetch('/meetroom' + route, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        sub: role,
        token: token || ''
      },
      body: JSON.stringify(body),
      signal: controller.signal
    })

    return await readResult(response, userStore, role)
  } catch (e) {
    if (e.name === 'AbortError') {
      if (options.signal?.aborted) throw e
      throw transportError(e)
    }
    throw transportError(e)
  } finally {
    clearTimeout(timer)
    options.signal?.removeEventListener('abort', abort)
  }
}

export async function uploadFile(file) {
  const userStore = useUserStore()
  if (!file) return ''
  if (!['image/jpeg', 'image/png'].includes(file.type)) {
    throw new Error('请选择 PNG 或 JPEG 图片')
  }
  if (file.size > 5 * 1024 * 1024) {
    throw new Error('图片不能超过 5 MB')
  }

  const fd = new FormData()
  fd.append('file', file)

  try {
    const response = await fetch('/meetroom/comm/upload', {
      method: 'POST',
      headers: {
        sub: 'admin',
        token: userStore.getToken('admin') || ''
      },
      body: fd,
      signal: AbortSignal.timeout(18000)
    })

    const data = await readResult(response, userStore, 'admin')
    if (!data?.fileID) throw new Error('未收到上传结果，请重新选择图片后重试。')
    return data.fileID
  } catch (e) {
    throw transportError(e)
  }
}
