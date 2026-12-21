import { test, expect } from '@playwright/test'

test('切换预约链接重新核对场地并清除旧座位，刷新占用座位自动重置', async ({ page }) => {
 await login(page)
 let occupied=false, submitted
 await page.route('**/meetroom/meet/detail/for/join', r=>r.fulfill({json:{code:200,data:{meetTitle:`预约场地${r.request().postDataJSON().meetId}`,myForms:'[]'}}}))
 await page.route('**/meetroom/meet/seats',r=>r.fulfill({json:{code:200,data:{enabled:true,seats:[{number:1,enabled:true,occupied}]}}}))
 await page.route('**/meetroom/meet/join',r=>{submitted=r.request().postDataJSON();return r.fulfill({json:{code:500,msg:'测试中断提交'}})})
 await page.goto('/#/join?id=1&day=2027-01-01&time=08:00-10:00')
 await expect(page.getByText('预约场地1',{exact:true})).toBeVisible()
 await page.getByRole('button',{name:'1号',exact:true}).click()
 await expect(page.getByRole('button',{name:'1号',exact:true})).toHaveAttribute('aria-pressed','true')
 await page.goto('/#/join?id=2&day=2027-01-02&time=10:00-12:00')
 await expect(page.getByText('预约场地2',{exact:true})).toBeVisible()
 await expect(page.getByRole('button',{name:'自动分配',exact:true})).toHaveAttribute('aria-pressed','true')
 await page.getByRole('button',{name:'1号',exact:true}).click()
 occupied=true
 await page.getByRole('button',{name:'刷新座位',exact:true}).click()
 await expect(page.getByRole('button',{name:'1号·已占',exact:true})).toBeDisabled()
 await expect(page.getByRole('button',{name:'自动分配',exact:true})).toHaveAttribute('aria-pressed','true')
 await page.locator('#f-name').fill('测试学生');await page.locator('#f-phone').fill('13800138000')
 await page.getByRole('button',{name:'提交预约',exact:true}).click()
 await expect.poll(()=>submitted?.meetId).toBe('2')
 expect(submitted).toMatchObject({day:'2027-01-02',time:'10:00-12:00',seatNo:0})
})

test('同页面切换凭证编号显示对应预约', async ({ page }) => {
 await login(page)
 await page.route('**/meetroom/meet/my/join/detail',r=>r.fulfill({json:{code:200,data:{meetTitle:`凭证场地${r.request().postDataJSON().meetJoinId}`,meetJoinStatus:0}}}))
 await page.goto('/#/booking?id=1')
 await expect(page.getByRole('heading',{name:'凭证场地1',exact:true})).toBeVisible()
 await page.goto('/#/booking?id=2')
 await expect(page.getByRole('heading',{name:'凭证场地2',exact:true})).toBeVisible()
 await expect(page.getByRole('heading',{name:'凭证场地1',exact:true})).toHaveCount(0)
})
async function login(page) {
 await page.addInitScript(() => sessionStorage.setItem('turboroom.cust', JSON.stringify({id:1,token:'test'})))
 await page.route('**/meetroom/**', r => r.fulfill({json:{code:200,data:{}}}))
}
test('公告详情区分服务器故障与下架，支持重试和切换公告',async({page})=>{
 await login(page); let fail=true
 await page.route('**/meetroom/news/view',r=>r.fulfill({json:fail?{code:500,msg:'服务运行异常'}:{code:200,data:{newsId:r.request().postDataJSON().id,newsTitle:'可阅读的公告',newsContent:'[{"type":"text","val":"预约使用说明"}]',newsObj:{}}}}))
 await page.goto('/#/news?id=1');await expect(page.getByRole('heading',{name:'公告加载失败'})).toBeVisible()
 await expect(page.getByText('内容已下架或不存在')).toHaveCount(0)
 fail=false;await page.getByRole('button',{name:'重新加载公告'}).click();await expect(page.getByText('预约使用说明')).toBeVisible()
 await page.goto('/#/news?id=2');await expect(page.getByRole('heading',{name:'可阅读的公告'})).toBeVisible()
})
test('公告关键词实际传给接口',async({page})=>{
 await login(page)
 await page.route('**/meetroom/news/list',r=>r.fulfill({json:{code:200,data:{total:0,list:[]}}}))
 await page.goto('/#/news-list');await page.getByRole('textbox',{name:'搜索关键词'}).fill('预约')
 const req=page.waitForRequest(r=>r.url().endsWith('/news/list')&&r.postDataJSON()?.search==='预约')
 await page.getByRole('button',{name:'搜索',exact:true}).click();await req
})

test('订单管理可翻页访问第100条以后的场地', async ({page}) => {
 await page.addInitScript(() => sessionStorage.setItem('turboroom.admin',JSON.stringify({id:1,token:'test'})))
 await page.route('**/meetroom/**',r=>r.fulfill({json:{code:200,data:{}}}))
 await page.route('**/meetroom/admin/meet/list',r=>{
   const b=r.request().postDataJSON();return r.fulfill({json:{code:200,data:{total:121,list:[{meetId:b.page,meetTitle:`第${b.page}页场地`,meetStatus:1,meetMaxCnt:40}]}}})
 })
 await page.goto('/#/admin/orders');await expect(page.getByText('第1页场地')).toBeVisible()
 await page.getByRole('button',{name:'7',exact:true}).click();await expect(page.getByText('第7页场地')).toBeVisible()
})
test('协议请求失败显示重试，成功后显示真实内容',async({page})=>{
 await login(page);let fail=true
 await page.route('**/meetroom/setup/get',r=>fail?r.abort():r.fulfill({json:{code:200,data:[{type:'text',val:'请遵守场地使用规则'}]}}))
 await page.goto('/#/agreement');await expect(page.getByRole('button',{name:'重新加载内容'})).toBeVisible()
 await expect(page.getByText('暂未配置内容')).toHaveCount(0)
 fail=false;await page.getByRole('button',{name:'重新加载内容'}).click();await expect(page.getByText('请遵守场地使用规则')).toBeVisible()
})
test('用户详情网络失败不误报用户不存在',async({page})=>{
 await page.addInitScript(()=>sessionStorage.setItem('turboroom.admin',JSON.stringify({id:1,token:'test'})))
 await page.route('**/meetroom/**',r=>r.fulfill({json:{code:200,data:{}}}))
 await page.route('**/meetroom/admin/user/detail',r=>r.abort())
 await page.goto('/#/admin/user?id=1');await expect(page.getByRole('button',{name:'重新加载资料'})).toBeVisible()
 await expect(page.getByText('用户不存在')).toHaveCount(0)
})

test('切换预约场地重新加载对应名单，失败不伪装为空',async({page})=>{
 await page.addInitScript(()=>sessionStorage.setItem('turboroom.admin',JSON.stringify({id:1,token:'test'})))
 await page.route('**/meetroom/**',r=>r.fulfill({json:{code:200,data:{}}}))
 await page.route('**/meetroom/admin/meet/detail',r=>r.fulfill({json:{code:200,data:{meetTitle:`场地${r.request().postDataJSON().id}`}}}))
 let fail=false
 await page.route('**/meetroom/admin/meet/join/list',r=>fail?r.abort():r.fulfill({json:{code:200,data:{list:[],total:0}}}))
 await page.goto('/#/admin/joins?id=1');await expect(page.getByText('场地1',{exact:true})).toBeVisible()
 const req=page.waitForRequest(r=>r.url().endsWith('/admin/meet/join/list')&&r.postDataJSON()?.meetId==='2')
 await page.goto('/#/admin/joins?id=2');await req;await expect(page.getByText('场地2',{exact:true})).toBeVisible()
 fail=true;await page.getByRole('button',{name:'查询',exact:true}).click()
 await expect(page.getByRole('button',{name:'重新加载预约'})).toBeVisible();await expect(page.getByText('暂无记录',{exact:true})).toHaveCount(0)
})
