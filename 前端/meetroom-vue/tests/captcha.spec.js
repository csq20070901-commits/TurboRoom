import { test, expect } from '@playwright/test'
const ok = data => ({json:{code:200,data}})
const image='data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jRZkAAAAASUVORK5CYII='
test.beforeEach(async({page})=>{ await page.route('**/meetroom/**',r=>r.fulfill(ok({}))) })
async function credentials(page) {
 await page.getByLabel('账号').fill('admin')
 await page.getByLabel('密码',{exact:false}).first().fill('123456')
 await page.getByLabel('验证码',{exact:false}).first().fill('ab234')
}
test('验证码刷新清空输入，失败登录保留账号密码并换图',async({page})=>{
 let count=0,body
 await page.route('**/meetroom/admin/captcha',r=>r.fulfill(ok({captchaId:String(++count).padStart(32,'0'),image,expiresIn:120})))
 await page.route('**/meetroom/admin/login',r=>{body=r.request().postDataJSON();return r.fulfill({json:{code:400,msg:'验证码错误或已过期，请刷新后重试'}})})
 await page.goto('/#/admin/login');await credentials(page)
 await page.getByRole('button',{name:'刷新验证码'}).click()
 await expect(page.locator('#admin-captcha')).toHaveValue('')
 await page.locator('#admin-captcha').fill('ab234')
 await page.getByRole('button',{name:'登录管理端',exact:true}).click()
 await expect(page.getByRole('alert')).toContainText('验证码错误')
 expect(body.captchaId).toBe('2'.padStart(32,'0'));expect(body.captchaCode).toBe('ab234')
 await expect.poll(()=>count).toBe(3)
 await expect(page.locator('#admin-captcha')).toHaveValue('')
 await expect(page.locator('#admin-account')).toHaveValue('admin')
 await expect(page.locator('#admin-password')).toHaveValue('123456')
})
test('加载失败禁止登录，点击重试恢复；窄屏无横向溢出',async({page})=>{
 let fail=true
 await page.route('**/meetroom/admin/captcha',r=>fail?r.abort():r.fulfill(ok({captchaId:'a'.repeat(32),image})))
 await page.setViewportSize({width:375,height:812});await page.goto('/#/admin/login')
 await expect(page.getByText('点击重试',{exact:true})).toBeVisible()
 await expect(page.getByRole('button',{name:'登录管理端',exact:true})).toBeDisabled()
 fail=false;await page.getByRole('button',{name:'刷新验证码'}).click()
 await expect(page.getByAltText('图形验证码')).toBeVisible()
 await expect(page.getByRole('button',{name:'登录管理端',exact:true})).toBeEnabled()
 expect(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth)).toBe(true)
})
test('重复提交只发送一次登录，成功跳转后台',async({page})=>{
 let count=0,pending
 await page.route('**/meetroom/admin/captcha',r=>r.fulfill(ok({captchaId:'a'.repeat(32),image})))
 await page.route('**/meetroom/admin/login',r=>{count++;pending=r})
 await page.goto('/#/admin/login');await credentials(page)
 await page.locator('form').evaluate(form=>{form.dispatchEvent(new Event('submit',{bubbles:true,cancelable:true}));form.dispatchEvent(new Event('submit',{bubbles:true,cancelable:true}))})
 await expect.poll(()=>count).toBe(1)
 await expect(page.getByRole('button',{name:'登录中...'})).toBeDisabled()
 await pending.fulfill(ok({id:1,token:'test-admin',adminType:1}))
 await expect(page).toHaveURL(/#\/admin$/)
 expect(count).toBe(1)
})

async function studentCredentials(page) {
 await page.locator('#account').fill('student')
 await page.locator('#password').fill('123456')
 await page.locator('#user-captcha').fill('ab234')
}
test('用户：验证码刷新清空输入，失败登录保留账号密码并换图',async({page})=>{
 let count=0,body
 await page.route('**/meetroom/passport/captcha',r=>r.fulfill(ok({captchaId:String(++count).padStart(32,'0'),image,expiresIn:120})))
 await page.route('**/meetroom/passport/login',r=>{body=r.request().postDataJSON();return r.fulfill({json:{code:400,msg:'验证码错误或已过期，请刷新后重试'}})})
 await page.goto('/#/login');await studentCredentials(page)
 await page.getByRole('button',{name:'刷新验证码'}).click()
 await expect(page.locator('#user-captcha')).toHaveValue('')
 await page.locator('#user-captcha').fill('ab234')
 await page.getByRole('button',{name:'登录',exact:true}).click()
 await expect(page.getByRole('alert')).toContainText('验证码错误')
 expect(body.captchaId).toBe('2'.padStart(32,'0'));expect(body.captchaCode).toBe('ab234')
 await expect.poll(()=>count).toBe(3)
 await expect(page.locator('#user-captcha')).toHaveValue('')
 await expect(page.locator('#account')).toHaveValue('student')
 await expect(page.locator('#password')).toHaveValue('123456')
})
test('用户：加载失败禁止登录，点击重试恢复；窄屏无横向溢出',async({page})=>{
 let fail=true
 await page.route('**/meetroom/passport/captcha',r=>fail?r.abort():r.fulfill(ok({captchaId:'a'.repeat(32),image})))
 await page.setViewportSize({width:375,height:812});await page.goto('/#/login')
 await expect(page.getByText('点击重试',{exact:true})).toBeVisible()
 await expect(page.getByRole('button',{name:'登录',exact:true})).toBeDisabled()
 fail=false;await page.getByRole('button',{name:'刷新验证码'}).click()
 await expect(page.getByAltText('图形验证码')).toBeVisible()
 await expect(page.getByRole('button',{name:'登录',exact:true})).toBeEnabled()
 expect(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth)).toBe(true)
})
test('用户：重复提交只发送一次登录，成功跳转首页',async({page})=>{
 let count=0,pending
 await page.route('**/meetroom/passport/captcha',r=>r.fulfill(ok({captchaId:'a'.repeat(32),image})))
 await page.route('**/meetroom/passport/login',r=>{count++;pending=r})
 await page.goto('/#/login');await studentCredentials(page)
 await page.locator('form').evaluate(form=>{form.dispatchEvent(new Event('submit',{bubbles:true,cancelable:true}));form.dispatchEvent(new Event('submit',{bubbles:true,cancelable:true}))})
 await expect.poll(()=>count).toBe(1)
 await expect(page.getByRole('button',{name:'登录中...'})).toBeDisabled()
 await pending.fulfill(ok({token:{id:1,token:'test-cust'}}))
 await expect(page).toHaveURL(/#\/home$/)
 expect(count).toBe(1)
})
