import { test, expect } from '@playwright/test'

// These browser regressions use mocked services; do not depend on a running local backend.
test.beforeEach(async ({ page }) => {
  await page.route('**/meetroom/ai/capabilities', route => route.fulfill({ json: { code: 200, data: { persistentTasks: false } } }))
  await page.route('**/meetroom/study/state', route => route.fulfill({ json: { code: 200, data: { serverNow: Date.now(), room: null, session: null, members: [], today: { focusMs: 0, completedCount: 0 }, history: [] } } }))
})


test('悬浮消息头像、快捷追问和回答操作可用且同步历史', async ({ page, context }) => {
  await context.grantPermissions(['clipboard-read', 'clipboard-write'])
  await page.addInitScript(() => {
    sessionStorage.setItem('turboroom.cust', JSON.stringify({ id: 1 }))
    window.speechSynthesis.speak = () => {}
  })
  const requests = []
  await page.route('**/meetroom/ai/chat', route => {
    requests.push(route.request().postDataJSON())
    return route.fulfill({ json: { code: 200, data: { answer: '预约前请确认日期和人数。' } } })
  })
  await page.goto('/#/login')
  await page.locator('.robot-fab').click()
  const dialog = page.getByRole('dialog')
  await dialog.getByRole('textbox').fill('预约前有哪些注意事项？')
  await dialog.getByRole('button', { name: '发送', exact: true }).click()
  const answer = dialog.locator('.from-ai').last()
  await expect(answer.locator('.ai-markdown')).toBeVisible()
  await expect(dialog.locator('.floating-user-avatar')).toHaveText('我')
  const bubble = await dialog.locator('.floating-question').boundingBox()
  const avatar = await dialog.locator('.floating-user-avatar').boundingBox()
  expect(bubble.x + bubble.width).toBeLessThan(avatar.x)
  await answer.getByRole('button', { name: '复制回答' }).click()
  expect(await page.evaluate(() => navigator.clipboard.readText())).toBe('预约前请确认日期和人数。')
  const up = answer.getByRole('button', { name: '回答有帮助' }), down = answer.getByRole('button', { name: '回答需改进' })
  await up.click()
  await expect(up).toHaveAttribute('aria-pressed', 'true')
  await down.click()
  await expect(up).toHaveAttribute('aria-pressed', 'false')
  await expect(down).toHaveAttribute('aria-pressed', 'true')
  expect(await page.evaluate(() => localStorage.getItem('turboroom.ai.conversations.v2.1'))).toContain('"feedback":"down"')
  await down.click()
  await expect(down).toHaveAttribute('aria-pressed', 'false')
  await answer.getByRole('button', { name: '朗读回答', exact: true }).click()
  await expect(answer.getByRole('button', { name: '停止朗读' })).toHaveAttribute('aria-pressed', 'true')
  await answer.getByRole('button', { name: '停止朗读' }).click()
  await answer.getByRole('button', { name: '更多操作' }).click()
  await page.keyboard.press('Escape')
  await expect(dialog).toBeVisible()
  await expect(answer.getByRole('button', { name: '更多操作' })).toBeFocused()
  await answer.getByRole('button', { name: '更多操作' }).click()
  await answer.getByRole('button', { name: '引用到输入框' }).click()
  await expect(dialog.getByRole('textbox')).toHaveValue(/请基于以下回答继续补充/)
  await expect(dialog.getByRole('textbox')).toBeFocused()
  await answer.getByRole('button', { name: '请简要总结', exact: true }).click()
  await expect(dialog.locator('.ai-markdown')).toHaveCount(2)
  expect(requests[1].history.map(item => item.role)).toEqual(['user', 'assistant'])
  expect(requests[1].question).toBe('请简要总结')
  const last = dialog.locator('.from-ai').last()
  await last.getByRole('button', { name: '重新生成' }).click()
  await expect.poll(() => requests.length).toBe(3)
  await expect(dialog.getByRole('button', { name: '停止等待' })).toHaveCount(0)
  await page.screenshot({ path: 'test-results/ai-floating-message-actions.png' })
  await last.getByRole('button', { name: '更多操作' }).click()
  await last.getByRole('button', { name: '删除本轮对话' }).click()
  await expect(dialog.locator('.ai-markdown')).toHaveCount(1)
  await expect(dialog.locator('.floating-question')).toHaveText('预约前有哪些注意事项？')
})

test('悬浮长回答从开头阅读，输入栏固定且可展开', async ({ page }) => {
  await page.setViewportSize({ width: 1280, height: 900 })
  await page.addInitScript(() => sessionStorage.setItem('turboroom.cust', JSON.stringify({ id: 1 })))
  const answer = '预约前请注意以下事项：\n\n' + Array.from({ length: 22 }, (_, i) => `${i + 1}. 请确认预约日期、使用时段与参与人数，提交前核实场地开放规则和剩余余量。`).join('\n\n')
  await page.route('**/meetroom/ai/chat', route => route.fulfill({ json: { code: 200, data: { answer } } }))
  await page.goto('/#/login')
  await page.locator('.robot-fab').click()
  const dialog = page.getByRole('dialog')
  await dialog.getByRole('textbox').fill('预约前有哪些注意事项？')
  await dialog.getByRole('button', { name: '发送', exact: true }).click()
  await expect(dialog.locator('.ai-markdown')).toContainText('预约前请注意以下事项')
  const inputBox = await dialog.getByRole('textbox').boundingBox()
  const answerBox = await dialog.locator('.ai-markdown').boundingBox()
  const regionBox = await dialog.locator('.floating-messages').boundingBox()
  expect(answerBox.y).toBeGreaterThanOrEqual(regionBox.y)
  expect(answerBox.y).toBeLessThan(regionBox.y + 80)
  expect(inputBox.y).toBeGreaterThanOrEqual(regionBox.y + regionBox.height)
  await expect(dialog.getByRole('button', { name: '↓ 回到底部' })).toBeVisible()
  const before = await dialog.boundingBox()
  await dialog.getByRole('button', { name: '展开', exact: true }).click()
  expect((await dialog.boundingBox()).width).toBeGreaterThan(before.width)
  await dialog.getByRole('button', { name: '↓ 回到底部' }).click()
  await expect(dialog.getByRole('button', { name: '↓ 回到底部' })).toHaveCount(0)
  await expect(dialog.getByRole('button', { name: '重新生成' })).toBeInViewport()
  await page.screenshot({ path: 'test-results/ai-floating-expanded.png' })
})

test('阅读历史时新回答保留滚动位置并提示查看', async ({ page }) => {
  await page.addInitScript(() => sessionStorage.setItem('turboroom.cust', JSON.stringify({ id: 1 })))
  let release, calls = 0
  const gate = new Promise(resolve => { release = resolve })
  await page.route('**/meetroom/ai/chat', async route => {
    if (++calls === 2) await gate
    await route.fulfill({ json: { code: 200, data: { answer: calls === 1 ? '历史回答内容。\n\n'.repeat(50) : '新的回答已完成' } } })
  })
  await page.goto('/#/login')
  await page.locator('.robot-fab').click()
  const dialog = page.getByRole('dialog'), input = dialog.getByRole('textbox')
  await input.fill('第一轮问题')
  await dialog.getByRole('button', { name: '发送', exact: true }).click()
  await expect(dialog.locator('.ai-markdown')).toHaveCount(1)
  await input.fill('继续追问')
  await dialog.getByRole('button', { name: '发送', exact: true }).click()
  await expect.poll(() => calls).toBe(2)
  await dialog.locator('.floating-messages').evaluate(el => { el.scrollTop = 100; el.dispatchEvent(new Event('scroll')) })
  release()
  await expect(dialog.locator('.ai-markdown')).toHaveCount(2)
  await expect(dialog.getByRole('button', { name: '有新回答 · 查看最新' })).toBeVisible()
  expect(await dialog.locator('.floating-messages').evaluate(el => el.scrollTop)).toBe(100)
  await dialog.getByRole('button', { name: '有新回答 · 查看最新' }).click()
  await expect(dialog.locator('.ai-markdown').last()).toBeInViewport()
})

test('手机横屏长回答不挤出输入区且不横向溢出', async ({ page }) => {
  await page.setViewportSize({ width: 640, height: 390 })
  await page.addInitScript(() => sessionStorage.setItem('turboroom.cust', JSON.stringify({ id: 1 })))
  await page.route('**/meetroom/ai/chat', route => route.fulfill({ json: { code: 200, data: { answer: '预约须知\n\n'.repeat(40) + 'x'.repeat(300) } } }))
  await page.goto('/#/login')
  await page.locator('.robot-fab').click()
  const dialog = page.getByRole('dialog')
  await dialog.getByRole('textbox').fill('预约注意事项')
  await dialog.getByRole('button', { name: '发送', exact: true }).click()
  await expect(dialog.locator('.ai-markdown')).toHaveCount(1)
  await expect(dialog.getByRole('textbox')).toBeInViewport({ ratio: 1 })
  await expect(dialog.getByRole('button', { name: '发送', exact: true })).toBeInViewport({ ratio: 1 })
  const layout = await dialog.locator('.floating-messages').evaluate(el => ({ width: el.clientWidth, scrollWidth: el.scrollWidth, height: el.clientHeight }))
  expect(layout.height).toBeGreaterThan(60)
  expect(layout.scrollWidth).toBeLessThanOrEqual(layout.width)
  await page.screenshot({ path: 'test-results/ai-floating-landscape.png' })
})

test('管理员点击 AI 菜单保留后台布局和身份', async ({ page }) => {
  await page.addInitScript(() => sessionStorage.setItem('turboroom.admin', JSON.stringify({ id: 1, name: 'admin', token: 'admin-test' })))
  await page.goto('/#/admin/edit?type=meet')
  await page.locator('.admin-menu').getByRole('link', { name: 'AI 助手' }).click()
  await expect(page).toHaveURL(/#\/admin\/ai$/)
  await expect(page.locator('.admin-sidebar')).toBeVisible()
  await expect(page.locator('.admin-account')).toContainText('admin')
  await expect(page.locator('.stu-sidebar')).toHaveCount(0)
  await expect(page.locator('.admin-menu').getByRole('link', { name: 'AI 助手' })).toHaveAttribute('aria-current', 'page')
  await expect(page.getByRole('textbox', { name: '向 AI 助手提问' })).toBeVisible()
  await page.screenshot({ path: 'test-results/admin-ai-page.png', fullPage: true })
})

test('管理员悬浮面板进入完整页面仍在后台，历史与学生隔离', async ({ page }) => {
  await page.addInitScript(() => {
    sessionStorage.setItem('turboroom.admin', JSON.stringify({ id: 1, name: 'admin', token: 'admin-test' }))
    sessionStorage.setItem('turboroom.cust', JSON.stringify({ id: 1, name: '学生同学', token: 'student-test' }))
    localStorage.setItem('turboroom.ai.conversations.v2.1', JSON.stringify([{ id: 'student-chat', title: '学生私人对话', messages: [], updatedAt: Date.now() }]))
  })
  let headers
  await page.route('**/meetroom/ai/chat', route => {
    headers = route.request().headers()
    return route.fulfill({ json: { code: 200, data: { answer: '管理员的回答' } } })
  })
  await page.goto('/#/admin/edit?type=meet')
  await page.locator('.robot-fab').click()
  await page.getByRole('dialog').getByRole('textbox').fill('公告怎么写？')
  await page.getByRole('dialog').getByRole('button', { name: '发送', exact: true }).click()
  await expect(page.getByRole('dialog').locator('.ai-markdown')).toHaveText('管理员的回答')
  await page.getByRole('button', { name: '完整页面', exact: true }).click()
  await expect(page).toHaveURL(/#\/admin\/ai$/)
  await expect(page.locator('.ai-markdown')).toHaveText('管理员的回答')
  await expect(page.locator('.history-list')).not.toContainText('学生私人对话')
  expect(headers.sub).toBe('admin')
  expect(headers.token).toBe('admin-test')
  expect(await page.evaluate(() => localStorage.getItem('turboroom.ai.conversations.v2.admin.1'))).toContain('管理员的回答')
  await page.evaluate(() => { window.location.hash = '/ai' })
  await expect(page.locator('.stu-sidebar')).toBeVisible()
  await expect(page.locator('.history-list')).toContainText('学生私人对话')
  await expect(page.locator('.ai-markdown')).toHaveCount(0)
})

test('未登录管理员不能直接访问管理端 AI 页面', async ({ page }) => {
  await page.goto('/#/admin/ai')
  await expect(page).toHaveURL(/#\/admin\/login$/)
  await expect(page.getByRole('textbox', { name: '向 AI 助手提问' })).toHaveCount(0)
})

test('机器人在原页面打开面板，共享完整页面上下文', async ({ page }) => {
  await page.addInitScript(() => sessionStorage.setItem('turboroom.cust', JSON.stringify({ id: 1, account: 'student1' })))
  const requests = []
  await page.route('**/meetroom/ai/chat', route => {
    requests.push(route.request().postDataJSON())
    return route.fulfill({ json: { code: 200, data: { answer: '共享对话回答' } } })
  })
  await page.goto('/#/login')
  await page.getByRole('button', { name: '打开 TurboRoom AI 助手', exact: true }).click()
  const dialog = page.getByRole('dialog', { name: 'Turbo 小助手悬浮对话' })
  await expect(dialog).toBeVisible()
  await expect(page).toHaveURL(/#\/login/)
  await dialog.getByRole('textbox', { name: '向 Turbo 小助手提问' }).fill('如何预约？')
  await dialog.getByRole('button', { name: '发送', exact: true }).click()
  await expect(dialog.locator('.ai-markdown')).toHaveText('共享对话回答')
  await page.screenshot({ path: 'test-results/ai-floating-panel.png', fullPage: true })
  await dialog.getByRole('button', { name: '完整页面', exact: true }).click()
  await expect(page.getByRole('textbox', { name: '向 AI 助手提问' })).toBeVisible()
  await expect(page.locator('.ai-markdown')).toHaveText('共享对话回答')
  await page.getByRole('button', { name: '请简要总结', exact: true }).click()
  await expect(page.locator('.ai-markdown')).toHaveCount(2)
  expect(requests[1].history.map(item => item.role)).toEqual(['user', 'assistant'])
})

test('收起悬浮面板继续回答，完成后气泡提醒并恢复同一对话', async ({ page }) => {
  await page.addInitScript(() => sessionStorage.setItem('turboroom.cust', JSON.stringify({ id: 1, account: 'student1' })))
  let release
  const gate = new Promise(resolve => { release = resolve })
  let calls = 0
  await page.route('**/meetroom/ai/chat', async route => {
    calls++; await gate
    await route.fulfill({ json: { code: 200, data: { answer: '悬浮面板后台回答' } } })
  })
  await page.goto('/#/login')
  await page.getByRole('button', { name: '打开 TurboRoom AI 助手', exact: true }).click()
  const dialog = page.getByRole('dialog')
  await dialog.getByRole('textbox').fill('收起后继续回答')
  await dialog.getByRole('button', { name: '发送', exact: true }).click()
  await expect.poll(() => calls).toBe(1)
  await dialog.getByRole('button', { name: '收起聊天面板', exact: true }).click()
  await expect(dialog).toHaveCount(0)
  release()
  await expect(page.locator('.robot-fab')).toHaveClass(/has-reply/)
  await page.locator('.robot-fab').click()
  await expect(page.getByRole('dialog').locator('.ai-markdown')).toHaveText('悬浮面板后台回答')
  await expect(page.locator('.robot-fab')).not.toHaveClass(/has-reply/)
  expect(calls).toBe(1)
})

test('手机悬浮面板不溢出，Esc 收起并恢复焦点', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 })
  await page.addInitScript(() => sessionStorage.setItem('turboroom.cust', JSON.stringify({ id: 1 })))
  await page.goto('/#/login')
  const trigger = page.locator('.robot-fab')
  await trigger.click()
  const dialog = page.getByRole('dialog')
  await expect(dialog).toBeVisible()
  const box = await dialog.boundingBox()
  expect(box.x).toBeGreaterThanOrEqual(0)
  expect(box.x + box.width).toBeLessThanOrEqual(390)
  await expect(dialog.getByRole('textbox')).toBeFocused()
  await page.screenshot({ path: 'test-results/ai-floating-mobile.png', fullPage: true })
  await page.keyboard.press('Escape')
  await expect(dialog).toHaveCount(0)
  await expect(trigger).toBeFocused()
})

test('语音输入只填写草稿，不自动发送', async ({ page }) => {
  await page.addInitScript(() => {
    sessionStorage.setItem('turboroom.cust', JSON.stringify({ id: 1 }))
    window.SpeechRecognition = class {
      start() { this.onresult({ results: [[{ transcript: '请帮我解释预约流程' }]] }); this.onend?.() }
      stop() { this.onend?.() }
      abort() {}
    }
  })
  let calls = 0
  await page.route('**/meetroom/ai/chat', route => { calls++; return route.fulfill({ json: { code: 200, data: { answer: '收到' } } }) })
  await page.goto('/#/login')
  await page.locator('.robot-fab').click()
  const dialog = page.getByRole('dialog')
  await dialog.getByRole('button', { name: '语音输入', exact: true }).click()
  await expect(dialog.getByRole('textbox')).toHaveValue('请帮我解释预约流程')
  expect(calls).toBe(0)
})

test('后台回答完成后机器人持续提示，点击查看后清除', async ({ page }) => {
  await page.addInitScript(() => sessionStorage.setItem('turboroom.cust', JSON.stringify({ id: 1, account: 'student1' })))
  let release
  const gate = new Promise(resolve => { release = resolve })
  let started = false
  await page.route('**/meetroom/ai/chat', async route => {
    started = true
    await gate
    await route.fulfill({ json: { code: 200, data: { answer: '完成提醒测试的回答' } } })
  })
  await page.goto('/#/ai')
  await page.getByRole('textbox', { name: '向 AI 助手提问' }).fill('请稍后回答')
  await page.getByRole('button', { name: '发送消息', exact: true }).click()
  await expect.poll(() => started).toBe(true)
  await page.evaluate(() => { window.location.hash = '/login' })
  await expect(page.locator('.robot-fab')).toBeVisible()
  await expect(page.locator('.robot-fab')).not.toHaveClass(/has-reply/)
  release()
  await expect(page.locator('.robot-fab')).toHaveClass(/has-reply/)
  await expect(page.locator('.robot-bubble')).toHaveText('你的回答已准备好，点我查看吧～')
  await expect(page.locator('.robot-bubble')).toHaveCSS('opacity', '1')
  await expect(page.locator('.robot-fab')).toHaveCSS('opacity', '1')
  await page.screenshot({ path: 'test-results/ai-reply-notification.png', fullPage: true })
  await page.getByRole('button', { name: '你的回答已准备好，点我查看吧～', exact: true }).click()
  await expect(page.locator('.ai-markdown')).toHaveText('完成提醒测试的回答')
  await page.evaluate(() => { window.location.hash = '/login' })
  await expect(page.locator('.robot-fab')).not.toHaveClass(/has-reply/)
})

test('后台等待时退出账号会取消旧对话，不写入新账号历史', async ({ page }) => {
  await page.addInitScript(() => sessionStorage.setItem('turboroom.cust', JSON.stringify({ id: 1, account: 'student1' })))
  let release
  const gate = new Promise(resolve => { release = resolve })
  let calls = 0
  await page.route('**/meetroom/ai/chat', async route => {
    calls++
    await gate
    await route.fulfill({ json: { code: 200, data: { answer: '旧账号的回答' } } }).catch(() => {})
  })
  await page.goto('/#/ai')
  await page.getByRole('textbox', { name: '向 AI 助手提问' }).fill('旧账号的问题')
  await page.getByRole('button', { name: '发送消息', exact: true }).click()
  await expect.poll(() => calls).toBe(1)
  await page.evaluate(() => { window.location.hash = '/login' })
  await expect(page.getByRole('textbox', { name: '向 AI 助手提问' })).toHaveCount(0)
  await page.evaluate(async () => {
    const { useUserStore } = await import('/src/stores/user.js')
    useUserStore().logout('cust')
  })
  release()
  await page.evaluate(() => { window.location.hash = '/ai' })
  await expect(page.locator('.message')).toHaveCount(0)
  expect(await page.evaluate(() => localStorage.getItem('turboroom.ai.conversations.v2.guest') || '')).not.toContain('旧账号')
})

test('切换到其他页面期间回答完成，返回后可继续追问', async ({ page }) => {
  let release
  const gate = new Promise(resolve => { release = resolve })
  const requests = []
  await page.route('**/meetroom/ai/chat', async route => {
    requests.push(route.request().postDataJSON())
    if (requests.length === 1) await gate
    await route.fulfill({ json: { code: 200, data: { answer: '后台完成的回答' } } })
  })
  await page.goto('/#/ai')
  await page.getByRole('textbox', { name: '向 AI 助手提问' }).fill('切换页面时继续回答')
  await page.getByRole('button', { name: '发送消息', exact: true }).click()
  await expect.poll(() => requests.length).toBe(1)
  await page.evaluate(() => { window.location.hash = '/login' })
  await expect(page.getByRole('textbox', { name: '向 AI 助手提问' })).toHaveCount(0)
  release()
  await expect.poll(() => page.evaluate(() => {
    const history = JSON.parse(localStorage.getItem('turboroom.ai.conversations.v2.guest') || '[]')
    return history[0]?.messages.some(message => message.content === '后台完成的回答')
  })).toBe(true)
  await page.evaluate(() => { window.location.hash = '/ai' })
  await expect(page.locator('.ai-markdown')).toHaveText('后台完成的回答')
  await page.getByRole('button', { name: '请简要总结', exact: true }).click()
  await expect(page.locator('.ai-markdown')).toHaveCount(2)
  expect(requests[1].history.map(item => item.role)).toEqual(['user', 'assistant'])
})

test('回答未完成时往返其他页面，保留等待状态且只发送一次请求', async ({ page }) => {
  let release
  const gate = new Promise(resolve => { release = resolve })
  let calls = 0
  await page.route('**/meetroom/ai/chat', async route => {
    calls++
    await gate
    await route.fulfill({ json: { code: 200, data: { answer: '返回后收到的回答' } } })
  })
  await page.goto('/#/ai')
  await page.getByRole('textbox', { name: '向 AI 助手提问' }).fill('继续运行')
  await page.getByRole('button', { name: '发送消息', exact: true }).click()
  await expect.poll(() => calls).toBe(1)
  await page.evaluate(() => { window.location.hash = '/login' })
  await expect(page.getByRole('textbox', { name: '向 AI 助手提问' })).toHaveCount(0)
  await page.evaluate(() => { window.location.hash = '/ai' })
  await expect(page.getByRole('button', { name: '停止等待回答' })).toBeVisible()
  release()
  await expect(page.locator('.ai-markdown')).toHaveText('返回后收到的回答')
  expect(calls).toBe(1)
})

test('离开页面后请求失败，返回时仍可重试', async ({ page }) => {
  let release
  const gate = new Promise(resolve => { release = resolve })
  let calls = 0
  await page.route('**/meetroom/ai/chat', async route => {
    calls++
    if (calls === 1) await gate
    await route.fulfill({ json: calls === 1 ? { code: 1600, msg: '模型暂时繁忙' } : { code: 200, data: { answer: '后台失败后重试成功' } } })
  })
  await page.goto('/#/ai')
  await page.getByRole('textbox', { name: '向 AI 助手提问' }).fill('后台错误测试')
  await page.getByRole('button', { name: '发送消息', exact: true }).click()
  await expect.poll(() => calls).toBe(1)
  await page.evaluate(() => { window.location.hash = '/login' })
  await expect(page.getByRole('textbox', { name: '向 AI 助手提问' })).toHaveCount(0)
  release()
  await page.evaluate(() => { window.location.hash = '/ai' })
  await expect(page.getByRole('alert')).toContainText('模型暂时繁忙')
  await page.getByRole('button', { name: '重试', exact: true }).click()
  await expect(page.locator('.ai-markdown')).toHaveText('后台失败后重试成功')
})

test('连续追问携带历史，Markdown 安全排版', async ({ page }) => {
  const requests = []
  await page.route('**/meetroom/ai/chat', async route => {
    requests.push(route.request().postDataJSON())
    await route.fulfill({ json: { code: 200, data: { answer: '## 预约步骤\n1. 选择场地\n2. 核对时段\n\n<script>window.injected=true</script><img src=x onerror="window.injected=true">' } } })
  })
  await page.goto('/#/ai')
  await page.getByRole('textbox', { name: '向 AI 助手提问' }).fill('如何预约？')
  await page.getByRole('button', { name: '发送消息', exact: true }).click()
  await expect(page.locator('.ai-markdown h2')).toHaveText('预约步骤')
  await expect(page.locator('.ai-markdown li')).toHaveCount(2)
  await expect(page.locator('.ai-markdown script, .ai-markdown img')).toHaveCount(0)
  expect(await page.evaluate(() => window.injected)).toBeUndefined()
  await page.getByRole('button', { name: '请简要总结', exact: true }).click()
  await expect(page.locator('.ai-markdown')).toHaveCount(2)
  expect(requests[1].history.map(item => item.role)).toEqual(['user', 'assistant'])
  await expect(page.locator('.message.assistant').last()).toHaveCSS('opacity', '1')
  await page.screenshot({ path: 'test-results/ai-desktop.png', fullPage: true })
})

test('停止等待后可重试，迟到回答不插入', async ({ page }) => {
  let calls = 0
  let release
  const gate = new Promise(resolve => { release = resolve })
  await page.route('**/meetroom/ai/chat', async route => {
    calls++
    if (calls === 1) await gate
    await route.fulfill({ json: { code: 200, data: { answer: calls === 1 ? '迟到的回答' : '重试成功' } } }).catch(() => {})
  })
  await page.goto('/#/ai')
  await page.getByRole('textbox', { name: '向 AI 助手提问' }).fill('推荐场地')
  await page.getByRole('button', { name: '发送消息', exact: true }).click()
  await expect.poll(() => calls).toBe(1)
  await page.getByRole('button', { name: '停止等待回答' }).click()
  await expect(page.getByRole('alert')).toContainText('已停止等待回答')
  release()
  await page.getByRole('button', { name: '重试', exact: true }).click()
  await expect(page.locator('.ai-markdown')).toHaveText('重试成功')
  await expect(page.locator('.message.user')).toHaveCount(1)
})

test('新对话不会接收上一对话的迟到回复', async ({ page }) => {
  let release
  const gate = new Promise(resolve => { release = resolve })
  await page.route('**/meetroom/ai/chat', async route => {
    await gate
    await route.fulfill({ json: { code: 200, data: { answer: '上一段的回答' } } }).catch(() => {})
  })
  await page.goto('/#/ai')
  await page.getByRole('textbox', { name: '向 AI 助手提问' }).fill('旧问题')
  await page.getByRole('button', { name: '发送消息', exact: true }).click()
  await expect(page.getByRole('button', { name: '停止等待回答' })).toBeVisible()
  await page.getByRole('button', { name: '新对话', exact: false }).click()
  release()
  await expect(page.locator('.message')).toHaveCount(0)
})

test('失败后可以重试且不重复问题', async ({ page }) => {
  let calls = 0
  await page.route('**/meetroom/ai/chat', route => route.fulfill({ json: ++calls === 1
    ? { code: 1600, msg: 'AI 服务请求较多，请稍后重试' }
    : { code: 200, data: { answer: '已恢复' } } }))
  await page.goto('/#/ai')
  await page.getByRole('textbox', { name: '向 AI 助手提问' }).fill('如何预约？')
  await page.getByRole('button', { name: '发送消息', exact: true }).click()
  await expect(page.getByRole('alert')).toContainText('请求较多')
  await page.getByRole('button', { name: '重试', exact: true }).click()
  await expect(page.locator('.ai-markdown')).toHaveText('已恢复')
  await expect(page.locator('.message.user')).toHaveCount(1)
})

test('中文输入法确认回车不会误发送', async ({ page }) => {
  let calls = 0
  await page.route('**/meetroom/ai/chat', route => { calls++; return route.fulfill({ json: { code: 200, data: { answer: '收到' } } }) })
  await page.goto('/#/ai')
  const input = page.getByRole('textbox', { name: '向 AI 助手提问' })
  await input.fill('自习室')
  await input.dispatchEvent('keydown', { key: 'Enter', code: 'Enter', isComposing: true })
  await expect(input).toHaveValue('自习室')
  expect(calls).toBe(0)
  await input.press('Enter')
  await expect(page.locator('.ai-markdown')).toHaveText('收到')
})

test('历史记录不会跨账号显示', async ({ page }) => {
  await page.addInitScript(() => {
    sessionStorage.setItem('turboroom.cust', JSON.stringify({ id: 2, account: 'student2' }))
    localStorage.setItem('turboroom.ai.conversations.v2.1', JSON.stringify([{ id: 'other', title: '其他账号的私人对话', messages: [], updatedAt: Date.now() }]))
  })
  await page.goto('/#/ai')
  await expect(page.locator('.history-list')).not.toContainText('其他账号的私人对话')
})

test('手机屏幕中的回答可阅读且无页面横向溢出', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 })
  await page.route('**/meetroom/ai/chat', route => route.fulfill({ json: { code: 200, data: { answer: '## 建议\n\n- 核对日期\n- 按时到场' } } }))
  await page.goto('/#/ai')
  await page.getByRole('textbox', { name: '向 AI 助手提问' }).fill('如何预约？')
  await page.getByRole('button', { name: '发送消息', exact: true }).click()
  await expect(page.locator('.ai-markdown h2')).toHaveText('建议')
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true)
  await expect(page.locator('.message.assistant').last()).toHaveCSS('opacity', '1')
  await page.screenshot({ path: 'test-results/ai-mobile.png', fullPage: true })
})

test('导出包含问题和回答的 Markdown 对话', async ({ page }) => {
  await page.route('**/meetroom/ai/chat', route => route.fulfill({ json: { code: 200, data: { answer: '请核对场地日期。' } } }))
  await page.goto('/#/ai')
  await page.getByRole('textbox', { name: '向 AI 助手提问' }).fill('预约注意事项')
  await page.getByRole('button', { name: '发送消息', exact: true }).click()
  await expect(page.locator('.ai-markdown')).toHaveText('请核对场地日期。')
  const download = page.waitForEvent('download')
  await page.getByRole('button', { name: '导出对话', exact: true }).click()
  const file = await download
  expect(file.suggestedFilename()).toMatch(/TurboRoom-对话-.*\.md/)
  const stream = await file.createReadStream()
  const chunks = []
  for await (const chunk of stream) chunks.push(chunk)
  const content = Buffer.concat(chunks).toString('utf8')
  expect(content).toContain('预约注意事项')
  expect(content).toContain('请核对场地日期。')
})

test('模型超过18秒仍在等待，不会提前报超时', async ({ page }) => {
  await page.clock.install()
  let release
  const gate = new Promise(resolve => { release = resolve })
  await page.route('**/meetroom/ai/chat', async route => {
    await gate
    await route.fulfill({ json: { code: 200, data: { answer: '稍慢但成功的回答' } } })
  })
  await page.goto('/#/ai')
  await page.getByRole('textbox', { name: '向 AI 助手提问' }).fill('详细解释预约流程')
  await page.getByRole('button', { name: '发送消息', exact: true }).click()
  await page.clock.fastForward(19000)
  await expect(page.getByRole('button', { name: '停止等待回答' })).toBeVisible()
  await expect(page.getByRole('alert')).toHaveCount(0)
  release()
  await expect(page.locator('.ai-markdown')).toHaveText('稍慢但成功的回答')
})

test('删除第二轮问题时保留第一轮', async ({ page }) => {
  await page.route('**/meetroom/ai/chat', route => route.fulfill({ json: { code: 200, data: { answer: '回答：'+route.request().postDataJSON().question } } }))
  await page.goto('/#/ai')
  const input = page.getByRole('textbox', { name: '向 AI 助手提问' })
  for (const question of ['第一轮问题', '第二轮问题']) {
    await input.fill(question)
    await page.getByRole('button', { name: '发送消息', exact: true }).click()
    await expect(page.locator('.ai-markdown').last()).toContainText(question)
  }
  await page.locator('.message.user').last().hover()
  await page.locator('.message.user').last().getByRole('button', { name: '删除本轮对话' }).click()
  await expect(page.locator('.message.user')).toHaveCount(1)
  await expect(page.locator('.message.user')).toContainText('第一轮问题')
  await expect(page.locator('.ai-markdown')).toHaveText('回答：第一轮问题')
})
