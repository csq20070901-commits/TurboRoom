import { test, expect } from '@playwright/test'

const ok = data => ({ json: { code: 200, data } })

test.beforeEach(async ({ page }) => {
  await page.addInitScript(() => {
    sessionStorage.setItem('turboroom.cust', JSON.stringify({ id: 1, token: 'cust-test' }))
    sessionStorage.setItem('turboroom.admin', JSON.stringify({ id: 1, token: 'admin-test' }))
  })
  // Block every business request from reaching a developer's live database.
  await page.route('**/meetroom/**', r => r.fulfill(ok({})))
  await page.route('**/meetroom/study/state', r => r.fulfill(ok({ room: null, session: null, members: [], today: {} })))
})

test('内容设置加载失败禁止覆盖，重试只保存当前栏目', async ({ page }) => {
  let fail = true, saved
  await page.route('**/meetroom/setup/get', r => {
    const key = r.request().postDataJSON().key
    return key === 'SETUP_YS' && fail ? r.abort() : r.fulfill(ok(JSON.stringify([{ type: 'text', val: key === 'SETUP_YS' ? '协议原文' : '关于我们原文' }])))
  })
  await page.route('**/meetroom/admin/setup/set', r => { saved = r.request().postDataJSON(); return r.fulfill(ok()) })
  await page.goto('/#/admin/setup')
  await expect(page.locator('form textarea').first()).toHaveValue('关于我们原文')
  await page.getByRole('button', { name: '用户使用协议', exact: true }).click()
  await expect(page.locator('[role="alert"]')).toContainText('无法连接服务')
  await expect(page.getByRole('button', { name: '保存', exact: true })).toBeDisabled()
  expect(saved).toBeUndefined()
  fail = false
  await page.getByRole('button', { name: '重新加载内容' }).click()
  await expect(page.locator('form textarea').first()).toHaveValue('协议原文')
  await page.locator('form textarea').first().fill('新的使用协议')
  await page.getByRole('button', { name: '保存', exact: true }).click()
  await expect.poll(() => saved?.key).toBe('SETUP_YS')
  expect(JSON.parse(saved.content)[0].val).toBe('新的使用协议')
})

test('栏目快速切换后迟到的旧响应不能覆盖当前草稿', async ({ page }) => {
  let pending
  await page.route('**/meetroom/setup/get', r => {
    if (r.request().postDataJSON().key === 'SETUP_CONTENT_ABOUT') { pending = r; return }
    return r.fulfill(ok(JSON.stringify([{ type: 'text', val: '当前协议' }])))
  })
  await page.goto('/#/admin/setup')
  await expect.poll(() => Boolean(pending)).toBe(true)
  await page.getByRole('button', { name: '用户使用协议', exact: true }).click()
  const editor = page.locator('form textarea').first()
  await expect(editor).toHaveValue('当前协议')
  await editor.fill('协议编辑草稿')
  await Promise.all([
    page.waitForResponse(r => r.url().endsWith('/setup/get') && r.request().postDataJSON().key === 'SETUP_CONTENT_ABOUT'),
    pending.fulfill(ok(JSON.stringify([{ type: 'text', val: '迟到的关于我们' }])))
  ])
  await expect(editor).toHaveValue('协议编辑草稿')
})

test('管理员编辑加载失败禁止保存，重试后重复提交只发送一次', async ({ page }) => {
  let fail = true, writes = 0, pending
  await page.route('**/meetroom/admin/mgr/detail', r => fail ? r.abort() : r.fulfill(ok({ adminName: 'test-admin', adminDesc: '测试管理员', adminType: 1 })))
  await page.route('**/meetroom/admin/mgr/edit', r => { writes++; pending = r })
  await page.goto('/#/admin/edit?type=mgr&id=1')
  await expect(page.locator('[role="alert"]')).toContainText('无法连接服务')
  await expect(page.getByRole('button', { name: '保存', exact: true })).toBeDisabled()
  fail = false
  await page.getByRole('button', { name: '重新加载记录' }).click()
  await expect(page.locator('.panel.form form input').first()).toHaveValue('test-admin')
  await page.evaluate(() => {
    const form = document.querySelector('.panel.form form')
    form.dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }))
    form.dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }))
  })
  await expect.poll(() => writes).toBe(1)
  await expect(page.getByRole('button', { name: '保存中...' })).toBeDisabled()
  await pending.fulfill(ok())
  await expect(page).toHaveURL(/#\/admin\/managers$/)
  expect(writes).toBe(1)
})

test('同一编辑页切换记录会重载并忽略前一记录的迟到响应', async ({ page }) => {
  let pending
  await page.route('**/meetroom/admin/mgr/detail', r => {
    if (String(r.request().postDataJSON().id) === '1') { pending = r; return }
    return r.fulfill(ok({ adminName: 'second-admin', adminDesc: '第二位管理员', adminType: 0 }))
  })
  await page.goto('/#/admin/edit?type=mgr&id=1')
  await expect.poll(() => Boolean(pending)).toBe(true)
  await page.evaluate(() => { location.hash = '/admin/edit?type=mgr&id=2' })
  await expect(page.locator('.panel.form form input').first()).toHaveValue('second-admin')
  await Promise.all([
    page.waitForResponse(r => r.url().endsWith('/mgr/detail') && String(r.request().postDataJSON().id) === '1'),
    pending.fulfill(ok({ adminName: 'first-admin', adminType: 1 }))
  ])
  await expect(page.locator('.panel.form form input').first()).toHaveValue('second-admin')
})

for (const type of ['meet', 'news']) {
  test(`${type} 编辑正常保存时保留图文顺序和记录编号`, async ({ page }) => {
    const rich = [{ type: 'text', val: '原有正文内容' }, { type: 'img', val: 'https://example.com/body.jpg' }, { type: 'text', val: '后续说明' }]
    const obj = { cover: ['https://example.com/cover.jpg'], desc: type === 'meet' ? rich : '公告简介', content: rich, time: [{ title: '08:00-10:00' }], tag: ['安静'] }
    let saved
    await page.route(`**/meetroom/admin/${type}/detail`, r => r.fulfill(ok({ [type + 'Title']: '测试原有记录', [type + 'CateId']: 1, [type + 'Obj']: JSON.stringify(obj), meetMaxCnt: 20 })))
    await page.route(`**/meetroom/admin/${type}/edit`, r => { saved = r.request().postDataJSON(); return r.fulfill(ok()) })
    await page.goto(`/#/admin/edit?type=${type}&id=12`)
    await expect(page.locator('.panel.form form input').first()).toHaveValue('测试原有记录')
    await page.locator('.panel.form form input').first().fill('更新后的标题')
    await page.getByRole('button', { name: '保存', exact: true }).click()
    await expect.poll(() => saved?.id).toBe('12')
    expect(saved.title).toBe('更新后的标题')
    expect(JSON.parse(saved.obj)[type === 'meet' ? 'desc' : 'content']).toEqual(rich)
    await expect(page).toHaveURL(type === 'meet' ? /#\/admin\/meets$/ : /#\/admin\/news$/)
  })
}

test('保存前补读详情时切换记录，不会把前一份草稿写入新记录', async ({ page }) => {
  let reads = 0, pending, writes = 0
  const record = id => ({ newsTitle: `测试公告${id}`, newsObj: JSON.stringify({ cover: ['https://example.com/cover.jpg'], desc: '公告简介', content: [{ type: 'text', val: '原有公告正文' }] }) })
  await page.route('**/meetroom/admin/news/detail', r => {
    const id = String(r.request().postDataJSON().id)
    if (id === '1' && ++reads > 1) { pending = r; return }
    return r.fulfill(ok(record(id)))
  })
  await page.route('**/meetroom/admin/news/edit', r => { writes++; return r.fulfill(ok()) })
  await page.goto('/#/admin/edit?type=news&id=1')
  await expect(page.locator('.panel.form form input').first()).toHaveValue('测试公告1')
  await page.getByRole('button', { name: '保存', exact: true }).click()
  await expect.poll(() => Boolean(pending)).toBe(true)
  await page.evaluate(() => { location.hash = '/admin/edit?type=news&id=2' })
  await expect(page.locator('.panel.form form input').first()).toHaveValue('测试公告2')
  await pending.fulfill(ok(record('1')))
  await expect(page.getByRole('button', { name: '保存', exact: true })).toBeEnabled()
  expect(writes).toBe(0)
  await expect(page).toHaveURL(/id=2$/)
})

test('编辑已不存在的记录不能以默认数据保存', async ({ page }) => {
  await page.route('**/meetroom/admin/mgr/detail', r => r.fulfill(ok(null)))
  await page.goto('/#/admin/edit?type=mgr&id=404')
  await expect(page.locator('[role="alert"]')).toContainText('记录不存在')
  await expect(page.getByRole('button', { name: '保存', exact: true })).toBeDisabled()
})

test('后台只高亮当前栏目，管理员编辑的归属和面包屑正确', async ({ page }) => {
  await page.goto('/#/admin/setup')
  const menu = page.locator('.admin-menu')
  await expect(menu.locator('.is-active')).toHaveText('系统设置')
  expect(await menu.locator('a').evaluateAll(links => links.filter(e => getComputedStyle(e).fontWeight === '700').length)).toBe(1)
  await page.evaluate(() => { location.hash = '/admin/edit?type=mgr&id=12' })
  await expect(menu.locator('.is-active')).toHaveText('系统设置')
  await expect(page.locator('.admin-crumbs')).toContainText('编辑管理员')
  await page.evaluate(() => { location.hash = '/admin/edit?type=news' })
  await expect(menu.locator('.is-active')).toHaveText('校园公告管理')
  await expect(page.locator('.admin-crumbs')).toContainText('新增公告')
  expect(await menu.locator('a').evaluateAll(links => links.filter(e => getComputedStyle(e).fontWeight === '700').length)).toBe(1)
})

test('开放日期加载失败禁止保存，恢复后校验并去重排序', async ({ page }) => {
  let fail = true, saved
  await page.route('**/meetroom/admin/meet/detail', r => fail ? r.abort() : r.fulfill(ok({ meetTitle: '测试场地', meetDays: '["2026-12-02","2026-12-01"]' })))
  await page.route('**/meetroom/admin/meet/set/days', r => { saved = r.request().postDataJSON(); return r.fulfill(ok()) })
  await page.goto('/#/admin/days?id=8')
  await expect(page.locator('.manual-days [role="alert"]')).toContainText('无法连接服务')
  await expect(page.getByRole('button', { name: '保存', exact: true })).toBeDisabled()
  fail = false
  await page.getByRole('button', { name: '重新加载日期' }).click()
  await expect(page.locator('.manual-days textarea')).toHaveValue('2026-12-02\n2026-12-01')
  await page.locator('.manual-days textarea').fill('2026-02-30')
  await page.getByRole('button', { name: '保存', exact: true }).click()
  await expect(page.locator('.manual-days [role="alert"]')).toContainText('有效的 YYYY-MM-DD 日期')
  expect(saved).toBeUndefined()
  await page.locator('.manual-days textarea').fill('2026-12-02\n2026-12-01\n2026-12-02')
  await page.getByRole('button', { name: '保存', exact: true }).click()
  await expect.poll(() => saved?.meetId).toBe('8')
  expect(JSON.parse(saved.days)).toEqual(['2026-12-01', '2026-12-02'])
})

test('个人资料加载失败时禁止覆盖，重试恢复已有资料', async ({ page }) => {
  let fail = true
  await page.route('**/meetroom/passport/my/detail', r => fail ? r.abort() : r.fulfill(ok({ userAccount: 'student001', userName: '原有昵称', userObj: '{"college":"计算机学院"}' })))
  await page.goto('/#/profile')
  await expect(page.locator('[role="alert"]')).toContainText('无法连接服务')
  await expect(page.getByRole('button', { name: '保存', exact: true })).toBeDisabled()
  fail = false
  await page.getByRole('button', { name: '重新加载资料' }).click()
  await expect(page.getByLabel('昵称')).toHaveValue('原有昵称')
  await expect(page.getByLabel('学院系所')).toHaveValue('计算机学院')
  await expect(page.getByRole('button', { name: '保存', exact: true })).toBeEnabled()
})

test('候补通知加载失败不会误显示暂无记录，刷新成功后再显示空状态', async ({ page }) => {
  let fail = true
  await page.route('**/meetroom/meet/my/join/list', r => r.fulfill(ok({ list: [], total: 0 })))
  await page.route('**/meetroom/meet/waitlist/list', r => fail ? r.abort() : r.fulfill(ok([])))
  await page.route('**/meetroom/notifications/list', r => r.fulfill(ok([])))
  await page.goto('/#/bookings')
  const inbox = page.locator('.reservation-inbox')
  await expect(inbox.locator('[role="alert"]')).toContainText('无法连接服务')
  await expect(inbox.getByText('暂无通知。', { exact: true })).toBeHidden()
  await expect(inbox.getByText('暂无候补记录。', { exact: false })).toBeHidden()
  fail = false
  await inbox.getByRole('button', { name: '刷新', exact: true }).click()
  await expect(inbox.getByText('暂无通知。', { exact: true })).toBeVisible()
})

for (const scenario of [
  { remove: 'cust', path: '/#/profile', login: /#\/login$/, name: '仅管理员身份不能进入学生页面' },
  { remove: 'admin', path: '/#/admin/setup', login: /#\/admin\/login$/, name: '仅学生身份不能进入管理页面' }
]) {
  test(scenario.name, async ({ page }) => {
    await page.addInitScript(role => sessionStorage.removeItem('turboroom.' + role), scenario.remove)
    await page.goto(scenario.path)
    await expect(page).toHaveURL(scenario.login)
    expect(await page.evaluate(role => sessionStorage.getItem('turboroom.' + (role === 'cust' ? 'admin' : 'cust')), scenario.remove)).not.toBeNull()
  })
}


for (const type of ['meet','news']) {
 test(`${type} 编辑保留站内封面路径可通过正常表单提交`,async({page})=>{
  const obj={cover:['/pic/campus/venues-v1/gym.jpg'],time:[{title:'08:00-10:00'}],desc:type==='meet'?[{type:'text',val:'场地使用说明'}]:'公告简介',content:[{type:'text',val:'公告正文'}]}
  let saved
  await page.route(`**/meetroom/admin/${type}/detail`,r=>r.fulfill(ok({[type+'Title']:'原有记录名称',[type+'CateId']:1,[type+'Obj']:obj,meetMaxCnt:20})))
  await page.route(`**/meetroom/admin/${type}/edit`,r=>{saved=r.request().postDataJSON();return r.fulfill(ok())})
  await page.goto(`/#/admin/edit?type=${type}&id=12`)
  await expect(page.getByRole('textbox',{name:'封面图片地址',exact:true})).toHaveValue(obj.cover[0])
  await page.locator('.panel.form form input').first().fill('修改后的记录名称')
  await page.getByRole('button',{name:'保存',exact:true}).click()
  await expect.poll(()=>saved?.title).toBe('修改后的记录名称')
  expect(JSON.parse(saved.obj).cover).toEqual(obj.cover)
 })
}

test('座位设置加载失败可重试，保存成功有反馈，非法封锁编号不提交',async({page})=>{
 let fail=true,saved
 await page.route('**/meetroom/admin/meet/detail',r=>r.fulfill(ok({meetTitle:'测试场地',meetDays:'[]'})))
 await page.route('**/meetroom/admin/meet/open-rule',r=>r.fulfill(ok({})))
 await page.route('**/meetroom/admin/meet/seats',r=>fail?r.abort():r.fulfill(ok({enabled:true,seats:[{number:1,enabled:true},{number:2,enabled:true}]})))
 await page.route('**/meetroom/admin/meet/seats/save',r=>{saved=r.request().postDataJSON();return r.fulfill(ok())})
 await page.goto('/#/admin/days?id=1')
 await expect(page.getByRole('button',{name:'保存座位设置',exact:true})).toBeDisabled()
 fail=false;await page.getByRole('button',{name:'重新加载座位设置',exact:true}).click()
 await page.getByLabel('维护封锁座位编号（用逗号分隔）').fill('1.5')
 await page.getByRole('button',{name:'保存座位设置',exact:true}).click()
 await expect(page.getByRole('alert')).toContainText('封锁编号须为范围内的整数')
 expect(saved).toBeUndefined()
 await page.getByLabel('维护封锁座位编号（用逗号分隔）').fill('2,2')
 await page.getByRole('button',{name:'保存座位设置',exact:true}).click()
 await expect(page.getByText('座位设置已保存',{exact:true})).toBeVisible()
 expect(saved.blocked).toEqual([2])
})

test('首页公告请求失败显示重试，成功后恢复真实公告',async({page})=>{
 let fail=true
 await page.route('**/meetroom/home/list',r=>r.fulfill(ok({meetList:[]})))
 await page.route('**/meetroom/news/list',r=>fail?r.abort():r.fulfill(ok({list:[{newsId:1,newsTitle:'恢复后的校园公告',newsObj:{desc:'公告摘要'}}]})))
 await page.goto('/#/home')
 await expect(page.getByRole('button',{name:'重新加载首页公告',exact:true})).toBeVisible()
 await expect(page.getByText('暂无公告',{exact:true})).toHaveCount(0)
 fail=false;await page.getByRole('button',{name:'重新加载首页公告',exact:true}).click()
 await expect(page.getByRole('heading',{name:'恢复后的校园公告',exact:true})).toBeVisible()
})
