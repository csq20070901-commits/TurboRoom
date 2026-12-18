import { test, expect } from '@playwright/test'
import { studyServer } from './helpers/studyServer'
const ok=data=>({json:{code:200,data}})
test.beforeEach(async({page})=>{
 await page.addInitScript(()=>{sessionStorage.setItem('turboroom.cust',JSON.stringify({id:1,token:'test'}));sessionStorage.setItem('turboroom.admin',JSON.stringify({id:1,token:'test'}))})
 await page.route('**/meetroom/**',r=>r.fulfill(ok({})))
 await page.route('**/meetroom/study/state',r=>r.fulfill(ok({room:null,session:null,members:[]})))
})
test('选定座位提交，凭证展示座位编号',async({page})=>{
 let saved
 await page.route('**/meetroom/meet/detail/for/join',r=>r.fulfill(ok({meetTitle:'测试自习室',myForms:'[]'})))
 await page.route('**/meetroom/meet/seats',r=>r.fulfill(ok({enabled:true,seats:[{number:1,enabled:true,occupied:false},{number:2,enabled:true,occupied:true}]})))
 await page.route('**/meetroom/meet/join',r=>{saved=r.request().postDataJSON();return r.fulfill(ok({bookingId:21}))})
 await page.route('**/meetroom/meet/my/join/detail',r=>r.fulfill(ok({meetJoinDay:'2027-01-01',meetJoinTime:'08:00-10:00',meetJoinStatus:1,seatNo:1})))
 await page.goto('/#/join?id=1&day=2027-01-01&time=08:00-10:00')
 await expect(page.getByRole('button',{name:'2号·已占'})).toBeDisabled()
 await page.getByRole('button',{name:'1号',exact:true}).click()
 await page.locator('#f-name').fill('测试学生');await page.locator('#f-phone').fill('13800138000')
 await page.getByRole('button',{name:'提交预约',exact:true}).click()
 await expect.poll(()=>saved?.seatNo).toBe(1)
 await expect(page.getByText('座位：1 号')).toBeVisible()
})
test('后台保存滚动规则与封锁座位',async({page})=>{
 let rule,seats
 await page.route('**/meetroom/admin/meet/detail',r=>r.fulfill(ok({meetTitle:'测试场地',meetDays:'[]'})))
 await page.route('**/meetroom/admin/meet/seats',r=>r.fulfill(ok({enabled:false,seats:[]})))
 await page.route('**/meetroom/admin/meet/open-rule',r=>r.fulfill(ok({})))
 await page.route('**/meetroom/admin/meet/open-rule/save',r=>{rule=r.request().postDataJSON();return r.fulfill(ok())})
 await page.route('**/meetroom/admin/meet/seats/save',r=>{seats=r.request().postDataJSON();return r.fulfill(ok())})
 await page.goto('/#/admin/days?id=1')
 await page.getByLabel('启用选座').check();await page.getByLabel('座位数量').fill('10');await page.getByLabel('维护封锁座位编号（用逗号分隔）').fill('3,8')
 await page.getByRole('button',{name:'保存座位设置',exact:true}).click();await expect.poll(()=>seats?.blocked).toEqual([3,8])
 await page.getByLabel('启用自动规则').check();await page.getByLabel('滚动天数').fill('14')
 await page.getByRole('button',{name:'保存规则并生成日期'}).click();await expect.poll(()=>rule?.horizon).toBe(14);expect(rule.weekdays).toEqual([1,2,3,4,5])
})
test('学习计划选择后携带任务编号开始专注',async({page})=>{
 await studyServer(page);let started
 await page.route('**/meetroom/study/plans',r=>r.fulfill(ok([{id:7,title:'阅读算法',dueDate:'2027-01-01',targetMinutes:60,focusMs:60000,completed:false}])))
 await page.route('**/meetroom/study/focus/start',r=>{started=r.request().postDataJSON();return r.fulfill(ok({}))})
 await page.goto('/#/study');await page.getByRole('button',{name:'加入自习',exact:true}).first().click()
 await page.getByRole('tab',{name:'学习记录',exact:true}).click();await expect(page.getByText('实际 1 / 计划 60 分钟')).toBeVisible()
 await page.getByRole('button',{name:'用于下一轮'}).click();await expect(page.getByPlaceholder('例如：完成两道算法题，整理一页笔记')).toHaveValue('阅读算法')
 await page.getByRole('button',{name:'开始专注',exact:true}).click();await expect.poll(()=>started?.planId).toBe(7)
})
