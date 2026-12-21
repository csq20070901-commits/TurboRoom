import { test, expect } from '@playwright/test'
import { readFileSync } from 'node:fs'

test('专业场地卡片使用对应场景图，列表和详情封面一致', async ({ page }) => {
  test.setTimeout(45000)
  const audit = JSON.parse(readFileSync(new URL('../../../deploy/场地封面核对清单.json', import.meta.url), 'utf8'))
  const rooms = audit.replacements.map(r => ({ meetId: r.id, meetTitle: r.title, meetCateName: r.category, meetObj: { cover: r.cover } }))
  await page.addInitScript(() => sessionStorage.setItem('turboroom.cust', JSON.stringify({ id: 1, token: 'test' })))
  const errors=[]
  page.on('pageerror',e=>errors.push(e.message))
  await page.route('**/meetroom/**', r => r.fulfill({json:{code:200,data:{}}}))
  await page.route('**/meetroom/meet/list', r => r.fulfill({json:{code:200,data:{total:rooms.length,list:rooms}}}))
  await page.route('**/meetroom/meet/view', r => r.fulfill({json:{code:200,data:{...rooms.find(room=>String(room.meetId)===String(r.request().postDataJSON().id)),meetDays:[]}}}))
  await page.goto('/#/meets')
  await expect(page.locator('.card')).toHaveCount(27)
  for (const room of rooms) {
    const card=page.locator('.card').filter({has:page.getByRole('heading',{name:room.meetTitle,exact:true})})
    await card.scrollIntoViewIfNeeded()
    await expect(card.locator('img.cover')).toHaveAttribute('src',room.meetObj.cover.replace('/pic/campus/venues-v1/', '/images/campus/venues-v1/'))
    await expect.poll(()=>card.locator('img.cover').evaluate(img=>img.complete&&img.naturalWidth>0)).toBe(true)
  }
  for (const key of ['健身房','形体室','智能语音室','康复医学','阶梯教室']) {
    const room=rooms.find(r=>r.meetTitle.includes(key)||r.meetCateName===key)
    await page.goto('/#/meet?id='+room.meetId)
    await expect(page.locator('.detail-cover')).toHaveAttribute('src',room.meetObj.cover.replace('/pic/campus/venues-v1/', '/images/campus/venues-v1/'))
    await expect.poll(()=>page.locator('.detail-cover').evaluate(img=>img.complete&&img.naturalWidth>0)).toBe(true)
  }
  await page.goto('/#/meets')
  await page.setViewportSize({width:390,height:844})
  expect(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth)).toBe(true)
  expect(errors).toEqual([])
})

test('新版分类图片真实加载，分类请求与封面对应，手机无溢出', async ({ page }) => {
  await page.addInitScript(() => sessionStorage.setItem('turboroom.cust', JSON.stringify({ id: 1, token: 'test' })))
  const errors = []
  page.on('pageerror', e => errors.push(e.message))
  await page.route('**/meetroom/**', route => route.fulfill({ json: { code: 200, data: {} } }))
  await page.route('**/meetroom/meet/list', route => route.fulfill({ json: { code: 200, data: {
    total: 1, list: [{ meetId: 1, meetTitle: '测试教室', meetCateName: '普通教室', meetObj: { cover: '/pic/cat-classroom.png' } }]
  } } }))
  await page.goto('/#/meets')
  await expect(page.locator('.cate-nav img')).toHaveCount(7)
  await expect.poll(() => page.locator('.cate-nav img').evaluateAll(imgs => imgs.every(i => i.complete && i.naturalWidth > 0))).toBe(true)
  await expect(page.locator('.card .cover')).toHaveAttribute('src', '/images/campus/teaching.jpg')
  const request = page.waitForRequest(r => r.url().endsWith('/meet/list') && r.postDataJSON()?.roomType === '实验室')
  await page.getByRole('button', { name: '实验室 LAB', exact: true }).click()
  await request
  await page.setViewportSize({ width: 390, height: 844 })
  await expect.poll(() => page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
  expect(errors).toEqual([])
})



test('旧体育场地油画封面映射到对应新图', async ({ page }) => {
  await page.addInitScript(() => sessionStorage.setItem('turboroom.cust', JSON.stringify({ id: 1, token: 'test' })))
  await page.route('**/meetroom/**', route => route.fulfill({ json: { code: 200, data: {} } }))
  const sports = ['badminton','basketball','football','volleyball','shuttlecock']
  await page.route('**/meetroom/meet/list', route => route.fulfill({ json: { code: 200, data: {
    total: 5, list: sports.map((sport,i) => ({meetId:i+1,meetTitle:sport,meetCateName:'体育场馆',meetObj:{cover:`/pic/sport-${sport}.png`}}))
  } } }))
  await page.goto('/#/meets')
  for (let i=0;i<sports.length;i++) await expect(page.locator('.card .cover').nth(i)).toHaveAttribute('src',`/images/campus/sports-v3/sport-${sports[i]}.jpg`)
  await expect.poll(() => page.locator('.card .cover').evaluateAll(imgs => imgs.every(i => i.complete && i.naturalWidth>0))).toBe(true)
})


test('楼宇选项取自完整启用目录，不受当前筛选和分页影响', async ({ page }) => {
  await page.addInitScript(() => sessionStorage.setItem('turboroom.cust', JSON.stringify({ id: 1, token: 'test' })))
  await page.route('**/meetroom/**',r=>r.fulfill({json:{code:200,data:{}}}))
  await page.route('**/meetroom/meet/list',r=>{
    const body=r.request().postDataJSON()
    const list=body.size===100 ? (body.page===1 ? [{meetId:1,meetTitle:'文观楼 201'}] : [{meetId:2,meetTitle:'群观楼 101'}]) : []
    return r.fulfill({json:{code:200,data:{total:body.size===100?2:0,list}}})
  })
  await page.goto('/#/meets?building=文观楼&roomType=教学楼')
  const select=page.getByRole('combobox',{name:'教学楼',exact:true})
  await expect(select).toBeEnabled()
  await expect(select.locator('option')).toHaveText(['全部楼宇','文观楼','群观楼'])
  await expect(select).toHaveValue('文观楼')
})
