import { test, expect } from '@playwright/test'

test.beforeEach(async ({ page }) => {
  await page.addInitScript(() => sessionStorage.setItem('turboroom.cust', JSON.stringify({ id: 1, token: 'test' })))
  await page.route('**/meetroom/**', r => r.fulfill({ json: { code: 200, data: {} } }))
  await page.route('**/meetroom/study/state', r => r.fulfill({ json: { code: 200, data: { room: null, session: null, members: [], today: {} } } }))
})

async function requestError(page) {
  return page.evaluate(async () => {
    const { api } = await import('/src/api/request.js')
    try { await api('/errors/test'); return '' } catch (e) { return e.message }
  })
}

test('网络故障、网关 HTML 和异常响应都有中文恢复提示', async ({ page }) => {
  await page.goto('/#/ai')
  await page.route('**/meetroom/errors/test', r => r.abort('failed'))
  expect(await requestError(page)).toContain('无法连接服务')
  await page.route('**/meetroom/errors/test', r => r.fulfill({ status: 502, contentType: 'text/html', body: '<html>Bad Gateway</html>' }))
  expect(await requestError(page)).toContain('服务暂时不可用')
  await page.route('**/meetroom/errors/test', r => r.fulfill({ json: null }))
  expect(await requestError(page)).toContain('无法读取服务响应')
  await page.route('**/meetroom/errors/test', r => r.fulfill({ json: { code: 1600, msg: 'java.sql.SQLException: secret_table' } }))
  expect(await requestError(page)).not.toContain('secret_table')
})

test('登录过期清理当前身份且保留另一个身份', async ({ page }) => {
  await page.addInitScript(() => sessionStorage.setItem('turboroom.admin', JSON.stringify({ token: 'admin' })))
  await page.goto('/#/ai')
  await page.route('**/meetroom/errors/test', r => r.fulfill({ status: 401, body: '' }))
  expect(await requestError(page)).toContain('重新登录')
  expect(await page.evaluate(() => sessionStorage.getItem('turboroom.cust'))).toBeNull()
  expect(await page.evaluate(() => sessionStorage.getItem('turboroom.admin'))).toContain('admin')
})

test('请求取消不误报网络失败，超时明确结果未确认', async ({ page }) => {
  await page.goto('/#/ai')
  const result = await page.evaluate(async () => {
    const { api } = await import('/src/api/request.js')
    const controller = new AbortController()
    controller.abort()
    let cancelled
    try { await api('/errors/test', {}, 'cust', { signal: controller.signal }) } catch (e) { cancelled = e.name }
    const originalFetch = window.fetch
    const readingController = new AbortController()
    window.fetch = async () => ({ ok: true, status: 200, json: async () => {
      readingController.abort()
      throw new DOMException('cancelled while reading', 'AbortError')
    } })
    let cancelledWhileReading
    try { await api('/errors/test', {}, 'cust', { signal: readingController.signal }) }
    catch (e) { cancelledWhileReading = e.name }
    window.fetch = async () => { throw new DOMException('timeout', 'TimeoutError') }
    try { await api('/errors/test') } catch (e) { return { cancelled, cancelledWhileReading, timeout: e.message } }
    finally { window.fetch = originalFetch }
  })
  expect(result.cancelled).toBe('AbortError')
  expect(result.cancelledWhileReading).toBe('AbortError')
  expect(result.timeout).toContain('暂未确认操作结果')
})

test('场地请求失败不会伪装成空列表，保留筛选并可重试', async ({ page }) => {
  let fail = true
  await page.route('**/meetroom/meet/list', r => fail ? r.abort() : r.fulfill({ json: { code: 200, data: { list: [], total: 0 } } }))
  await page.goto('/#/meets?search=安静')
  await expect(page.getByRole('heading', { name: '场地加载失败' })).toBeVisible()
  await expect(page.getByText('没有符合当前筛选条件的场地，请调整楼宇、分类或开放日期。')).toBeHidden()
  await expect(page.getByRole('textbox', { name: '搜索名称或关键词' })).toHaveValue('安静')
  await page.screenshot({ path: 'test-results/error-meet-list.png', fullPage: true })
  fail = false
  await page.getByRole('button', { name: '重新加载场地' }).click()
  await expect(page.getByText('没有符合当前筛选条件的场地，请调整楼宇、分类或开放日期。')).toBeVisible()
})

test('预约信息失败阻止提交，重试后恢复且保留表单', async ({ page }) => {
  let fail = true
  await page.route('**/meetroom/meet/detail/for/join', r => fail ? r.abort() : r.fulfill({ json: { code: 200, data: { meetTitle: '测试教室' } } }))
  await page.goto('/#/join?id=1&day=2026-12-01&time=14:00-16:00')
  await expect(page.getByRole('button', { name: '提交预约' })).toBeDisabled()
  await page.getByLabel('姓名').fill('测试同学')
  fail = false
  await page.getByRole('button', { name: '重新核对预约信息' }).click()
  await expect(page.getByRole('button', { name: '提交预约' })).toBeEnabled()
  await expect(page.getByLabel('姓名')).toHaveValue('测试同学')
})

test('云端任务失败不会误提示无任务，刷新成功清除错误', async ({ page }) => {
  let fail = true
  await page.route('**/meetroom/ai/tasks/list', r => fail ? r.abort() : r.fulfill({ json: { code: 200, data: [] } }))
  await page.goto('/#/ai')
  await page.getByRole('button', { name: '云端任务', exact: true }).click()
  await expect(page.locator('#business-panel-tasks [role="alert"]')).toContainText('刷新任务')
  await expect(page.getByText('暂无云端任务。')).toBeHidden()
  fail = false
  await page.getByRole('button', { name: '刷新任务', exact: true }).click()
  await expect(page.getByText('暂无云端任务。')).toBeVisible()
  await expect(page.locator('#business-panel-tasks [role="alert"]')).toBeHidden()
})

for (const scenario of [
  { path: '/#/bookings', endpoint: '/meet/my/join/list', retry: '重新加载预约', empty: '暂无预约记录，先去挑选一个自习场地吧。', data: { list: [], total: 0 } },
  { path: '/#/meet?id=1', endpoint: '/meet/view', retry: '重新加载详情', empty: '内容已下架或不存在', data: null },
  { path: '/#/booking?id=1', endpoint: '/meet/my/join/detail', retry: '重新加载凭证', empty: '预约不存在', data: null }
]) {
  test(`${scenario.retry}区分网络失败和真正的空数据`, async ({ page }) => {
    let fail = true
    await page.route('**/meetroom' + scenario.endpoint, r => fail ? r.abort() : r.fulfill({ json: { code: 200, data: scenario.data } }))
    await page.goto(scenario.path)
    await expect(page.getByRole('button', { name: scenario.retry })).toBeVisible()
    await expect(page.getByText(scenario.empty, { exact: true })).toBeHidden()
    fail = false
    await page.getByRole('button', { name: scenario.retry }).click()
    await expect(page.getByText(scenario.empty, { exact: true })).toBeVisible()
  })
}

test('上传失败与限流都有恢复提示，明确业务错误保留原意', async ({ page }) => {
  await page.goto('/#/ai')
  await page.route('**/meetroom/comm/upload', r => r.abort())
  const message = await page.evaluate(async () => {
    const { uploadFile } = await import('/src/api/request.js')
    try { await uploadFile(new File(['image'], 'test.png', { type: 'image/png' })) } catch (e) { return e.message }
  })
  expect(message).toContain('无法连接服务')
  await page.route('**/meetroom/errors/test', r => r.fulfill({ status: 429, body: '' }))
  expect(await requestError(page)).toContain('操作过于频繁')
  await page.route('**/meetroom/errors/test', r => r.fulfill({ json: { code: 1600, msg: '该时段已约满，请加入候补。' } }))
  expect(await requestError(page)).toBe('该时段已约满，请加入候补。')
})

