import { test, expect } from '@playwright/test'

// These browser regressions use mocked services; do not depend on a running local backend.
test.beforeEach(async ({ page }) => {
  await page.route('**/meetroom/**', route => route.fulfill({ json: { code: 200, data: {} } }))
  await page.route('**/meetroom/ai/capabilities', route => route.fulfill({ json: { code: 200, data: { persistentTasks: false } } }))
  await page.route('**/meetroom/study/state', route => route.fulfill({ json: { code: 200, data: { serverNow: Date.now(), room: null, session: null, members: [], today: { focusMs: 0, completedCount: 0 }, history: [] } } }))
})


test('流式任务显示增量回答，完成后写入同一对话', async ({ page }) => {
  await page.addInitScript(() => sessionStorage.setItem('turboroom.cust', JSON.stringify({ id: 1, token: 'test' })))
  await page.route('**/meetroom/ai/capabilities', r => r.fulfill({ json: { code: 200, data: { persistentTasks: true } } }))
  await page.route('**/meetroom/ai/tasks/create', r => r.fulfill({ json: { code: 200, data: { id: 'stream-ui', state: 'RUNNING', answer: '' } } }))
  await page.route('**/meetroom/ai/tasks/events?*', r => r.fulfill({ contentType: 'text/event-stream', body: 'event: task\ndata: {"state":"RUNNING","answer":"正在确认规则"}\n\nevent: task\ndata: {"state":"COMPLETED","answer":"请在规定时间签到。"}\n\n' }))
  await page.goto('/#/ai')
  await page.getByRole('textbox', { name: '向 AI 助手提问' }).fill('请解释签到规则')
  await page.getByRole('button', { name: '发送消息', exact: true }).click()
  await expect(page.locator('.chat-scroll .ai-markdown')).toHaveText('请在规定时间签到。')
  await expect(page.getByRole('button', { name: '发送消息', exact: true })).toBeVisible()
})

test('管理员维护设施与知识来源，学生运营数据仅显示汇总', async ({ page }) => {
  await page.addInitScript(() => sessionStorage.setItem('turboroom.admin', JSON.stringify({ id: 1, token: 'admin' })))
  await page.route('**/meetroom/admin/operations/summary', r => r.fulfill({ json: { code: 200, data: { bookingStates: [{ state: 1, total: 10, checkedIn: 3 }] } } }))
  await page.route('**/meetroom/admin/knowledge/list', r => r.fulfill({ json: { code: 200, data: [] } }))
  await page.route('**/meetroom/admin/venue/features', r => r.fulfill({ json: { code: 200, data: [{ meetId: 1, title: '测试机房', location: '一楼', equipment: '投影', accessible: true }] } }))
  let feature, doc
  await page.route('**/meetroom/admin/venue/features/save', r => { feature = r.request().postDataJSON(); return r.fulfill({ json: { code: 200 } }) })
  await page.route('**/meetroom/admin/knowledge/save', r => { doc = r.request().postDataJSON(); return r.fulfill({ json: { code: 200 } }) })
  await page.goto('/#/admin/operations')
  await expect(page.getByRole('heading', { name: '资源运营与知识库', exact: true })).toBeVisible()
  await page.getByRole('combobox', { name: '场地', exact: true }).selectOption('1')
  await page.getByRole('textbox', { name: '位置', exact: true }).fill('二楼')
  await page.getByRole('button', { name: '保存场地设施' }).click()
  await expect.poll(() => feature?.location).toBe('二楼')
  await page.getByRole('textbox', { name: '标题', exact: true }).fill('签到规则')
  await page.getByRole('textbox', { name: '来源', exact: true }).fill('系统规则')
  await page.getByRole('textbox', { name: '版本', exact: true }).fill('v1')
  await page.getByRole('textbox', { name: '正文', exact: true }).fill('请按时到场。')
  await page.getByRole('button', { name: '保存资料', exact: true }).click()
  await expect.poll(() => doc?.content).toBe('请按时到场。')
  await page.screenshot({ path: 'test-results/operations-page.png', fullPage: true })
})

test('真实任务能力入口接管聊天，刷新后云端结果仍可读取', async ({ page }) => {
  await page.addInitScript(() => sessionStorage.setItem('turboroom.cust', JSON.stringify({ id: 1, token: 'test' })))
  const task = { id: 'cloud-1', conversation_id: 'c1', question: '预约怎么签到？', state: 'COMPLETED', answer: '请在签到窗口向管理员出示动态码。' }
  let created = 0
  await page.route('**/meetroom/ai/capabilities', r => r.fulfill({ json: { code: 200, data: { persistentTasks: true } } }))
  await page.route('**/meetroom/ai/tasks/create', r => { created++; return r.fulfill({ json: { code: 200, data: task } }) })
  await page.route('**/meetroom/ai/tasks/list', r => r.fulfill({ json: { code: 200, data: [task] } }))
  await page.goto('/#/ai')
  await page.getByRole('textbox', { name: '向 AI 助手提问' }).fill(task.question)
  await page.getByRole('button', { name: '发送消息', exact: true }).click()
  await expect(page.locator('.chat-scroll .ai-markdown')).toHaveText(task.answer)
  expect(created).toBe(1)
  await page.reload()
  await page.getByRole('button', { name: '云端任务', exact: true }).click()
  await page.getByText(task.question + ' · 已完成', { exact: true }).click()
  await expect(page.locator('.ai-business .ai-markdown')).toHaveText(task.answer)
})

test('业务查询保留条件并通过确认页面提交，不自动预约', async ({ page }) => {
  await page.addInitScript(() => sessionStorage.setItem('turboroom.cust', JSON.stringify({ id: 1 })))
  let calls = 0
  await page.route('**/meetroom/ai/tasks/list', r => r.fulfill({ json: { code: 200, data: [] } }))
  await page.route('**/meetroom/ai/business/search', r => r.fulfill({ json: { code: 200, data: { conditions: { day: '2027-01-01', time: '14:00-16:00', people: 60 }, missing: [], message: '查询完成，请核对后确认', candidates: [{ meetId: 1, meetTitle: '测试机房', available: true, reason: '满足容量条件' }] } } }))
  await page.route('**/meetroom/meet/join', r => { calls++; return r.fulfill({ json: { code: 200, data: { bookingId: 9 } } }) })
  await page.goto('/#/ai')
  await page.getByRole('button', { name: '公告写作', exact: true }).click()
  await expect(page.locator('.ai-tools-row button.active')).toHaveCount(1)
  await page.getByRole('button', { name: '云端任务', exact: true }).click()
  await expect(page.locator('.ai-tools-row button.active')).toHaveCount(1)
  await expect(page.getByRole('button', { name: '公告写作', exact: true })).toHaveAttribute('aria-pressed','false')
  await expect(page.getByRole('button', { name: '云端任务', exact: true })).toHaveAttribute('aria-expanded','true')
  await page.getByRole('button', { name: '公告写作', exact: true }).click()
  await expect(page.getByText('云端生成记录', { exact: true })).toBeHidden()
  await expect(page.getByRole('button', { name: '公告写作', exact: true })).toHaveAttribute('aria-pressed','true')
  await page.getByRole('button', { name: '业务查询', exact: true }).click()
  await expect(page.locator('.ai-tools-row button.active')).toHaveCount(1)
  await page.getByRole('textbox', { name: '场地需求' }).fill('明天下午60人需要电脑')
  await page.getByRole('button', { name: '知识来源', exact: true }).click()
  await expect(page.getByRole('textbox', { name: '制度问题' })).toHaveValue('明天下午60人需要电脑')
  await expect(page.getByRole('button', { name: '查询实时场地' })).toBeHidden()
  await page.getByRole('button', { name: '业务查询', exact: true }).click()
  await expect(page.getByRole('textbox', { name: '场地需求' })).toHaveValue('明天下午60人需要电脑')
  await page.locator('.ai-tools-row').scrollIntoViewIfNeeded()
  await page.waitForTimeout(200)
  await page.screenshot({ path: 'test-results/ai-business-buttons-desktop.png', fullPage: true })
  await page.setViewportSize({ width: 390, height: 844 })
  await page.reload()
  await page.getByRole('button', { name: '业务查询', exact: true }).click()
  await expect(page.getByRole('button', { name: '知识来源', exact: true })).toBeVisible()
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true)
  await page.locator('.ai-tools-row').scrollIntoViewIfNeeded()
  await page.waitForTimeout(200)
  await page.screenshot({ path: 'test-results/ai-business-buttons-mobile.png', fullPage: true })

  await page.getByRole('button', { name: '查询实时场地' }).click()
  await expect(page.locator('.business-card')).toContainText('测试机房')
  expect(calls).toBe(0)
  await page.getByRole('link', { name: '核对并确认预约一个名额' }).click()
  await expect(page).toHaveURL(/#\/join\?/)
  expect(calls).toBe(0)
})

test('候补确认、通知已读及运营知识库入口可操作', async ({ page }) => {
  await page.addInitScript(() => sessionStorage.setItem('turboroom.cust', JSON.stringify({ id: 1 })))
  let confirmed = false, read = false
  await page.route('**/meetroom/meet/waitlist/list', r => r.fulfill({ json: { code: 200, data: [{ id: 1, meetTitle: '测试场地', day: '2027-01-01', slot: '14:00-16:00', state: confirmed ? 'CONFIRMED' : 'OFFERED', expires_at: Date.now() + 600000 }] } }))
  await page.route('**/meetroom/notifications/list', r => r.fulfill({ json: { code: 200, data: [{ id: 1, title: '候补有空位', body: '请限时确认', is_read: read }] } }))
  await page.route('**/meetroom/meet/waitlist/confirm', r => { confirmed = true; return r.fulfill({ json: { code: 200 } }) })
  await page.route('**/meetroom/notifications/read', r => { read = true; return r.fulfill({ json: { code: 200 } }) })
  await page.goto('/#/bookings')
  await page.getByRole('button', { name: '确认候补名额' }).click()
  await expect(page.locator('.reservation-inbox')).toContainText('已确认')
  await page.getByRole('button', { name: '标为已读' }).click()
  await expect(page.getByRole('button', { name: '标为已读' })).toHaveCount(0)
  expect(confirmed && read).toBe(true)
})


test('管理员取消使用预约 ID 并保留取消记录，已签到记录没有取消入口', async ({ page }) => {
  await page.addInitScript(() => sessionStorage.setItem('turboroom.admin', JSON.stringify({ id: 1, token: 'admin' })))
  await page.route('**/meetroom/admin/meet/detail', r => r.fulfill({ json: { code: 200, data: { meetTitle: '测试教室' } } }))
  let cancelled = false, submitted
  await page.route('**/meetroom/admin/meet/join/list', r => r.fulfill({ json: { code: 200, data: { total: 2, list: [
    { meetJoinId: 71, meetJoinCode: '预约71', meetJoinStatus: cancelled ? 0 : 1, meetJoinIsCheck: 0 },
    { meetJoinId: 72, meetJoinCode: '预约72', meetJoinStatus: 1, meetJoinIsCheck: 1 }
  ] } } }))
  await page.route('**/meetroom/admin/meet/join/cancel', r => { submitted = r.request().postDataJSON(); cancelled = true; return r.fulfill({ json: { code: 200 } }) })
  await page.goto('/#/admin/joins?id=1')
  await expect(page.getByRole('button', { name: '取消预约', exact: true })).toHaveCount(1)
  page.once('dialog', dialog => dialog.accept())
  await page.getByRole('button', { name: '取消预约', exact: true }).click()
  await expect.poll(() => submitted?.id).toBe(71)
  await expect(page.getByRole('button', { name: '取消预约', exact: true })).toHaveCount(0)
  await expect(page.getByText('预约71', { exact: true })).toBeVisible()
})
