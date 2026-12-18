import { test, expect } from '@playwright/test'
import { studyServer } from './helpers/studyServer'
import { CAMERA_CHECK_INTERVAL, summarizePresence } from '../src/utils/cameraPresence'

async function enterRoom(page) {
  await studyServer(page)
  await page.goto('/#/study')
  await page.locator('.room-card').first().getByRole('button', { name: '加入自习' }).click()
  await page.locator('.focus-camera-disclosure summary').click()
  await expect(page.getByRole('heading', { name: '摄像头专注辅助' })).toBeVisible()
}

async function fakeCamera(page, deferred = false) {
  // Real video frames and real local MediaPipe inference; never use the machine's camera.
  await page.addInitScript(({ deferred }) => {
    window.cameraRequests = []
    window.cameraStreams = []
    navigator.mediaDevices.getUserMedia = async constraints => {
      window.cameraRequests.push(constraints)
      const canvas = document.createElement('canvas')
      canvas.width = 320; canvas.height = 240
      const ctx = canvas.getContext('2d')
      const draw = () => { ctx.fillStyle = '#21483b'; ctx.fillRect(0, 0, 320, 240) }
      draw()
      const timer = setInterval(draw, 100)
      const stream = canvas.captureStream(10)
      window.cameraStreams.push(stream)
      stream.getTracks()[0].addEventListener('ended', () => clearInterval(timer))
      if (deferred) await new Promise(resolve => { window.releaseCamera = resolve })
      return stream
    }
  }, { deferred })
}

test('检测采样只判断人脸线索，缺帧不判离座，周期固定五分钟', () => {
  expect(CAMERA_CHECK_INTERVAL).toBe(300000)
  expect(summarizePresence([0, 0, 0])).toBe('missing')
  expect(summarizePresence([0, 1, 0])).toBe('present')
  expect(summarizePresence([1, 2, 1])).toBe('multiple')
  for (const frames of [[], [0, 0], [0, null, 0], [0, -1, 0]]) expect(summarizePresence(frames)).toBe('unknown')
})

test('摄像头默认关闭，拒绝权限后仍可正常开始专注', async ({ page }) => {
  await page.addInitScript(() => {
    window.cameraCalls = 0
    navigator.mediaDevices.getUserMedia = async () => { window.cameraCalls++; throw new DOMException('Denied', 'NotAllowedError') }
  })
  await enterRoom(page)
  expect(await page.evaluate(() => window.cameraCalls)).toBe(0)
  await page.getByRole('button', { name: '开启摄像头辅助' }).click()
  await expect(page.getByRole('alert')).toContainText('摄像头权限被拒绝')
  await page.getByRole('textbox', { name: '这轮学习目标' }).fill('阅读文献')
  await page.getByRole('button', { name: '开始专注', exact: true }).click()
  await expect(page.getByRole('button', { name: '暂停专注', exact: true })).toBeVisible()
})

test('真实本地 AI 三帧检测，默认只提醒，五分钟后复检，离开页面释放设备', async ({ page }) => {
  test.setTimeout(45000)
  await fakeCamera(page)
  await enterRoom(page)
  const uploads = []
  page.on('request', r => { if (r.method() === 'POST' && /image|frame|camera|vision/i.test(r.postData() || '')) uploads.push(r.url()) })
  await page.getByRole('textbox', { name: '这轮学习目标' }).fill('整理错题')
  await page.getByRole('button', { name: '开始专注', exact: true }).click()
  await page.getByRole('button', { name: '开启摄像头辅助' }).click()
  const camera = page.locator('.camera-card')
  await expect(camera.locator('.camera-status')).toContainText('本次三帧均未检测到人脸', { timeout: 20000 })
  await expect(page.getByRole('button', { name: '暂停专注', exact: true })).toBeVisible()
  expect(await page.evaluate(() => window.cameraRequests[0].audio)).toBe(false)
  await page.clock.install()
  await page.clock.fastForward(301000)
  await expect(camera.locator('.camera-status')).toContainText('正在采样三帧')
  await page.clock.resume()
  await expect(camera.locator('.camera-status')).toContainText('本次三帧均未检测到人脸', { timeout: 10000 })
  await page.evaluate(() => window.scrollTo(0, 0))
  await page.screenshot({ path: 'test-results/study-camera-desktop.png', fullPage: true })
  await page.emulateMedia({ reducedMotion: 'reduce' })
  await page.setViewportSize({ width: 390, height: 844 })
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
  await page.evaluate(() => window.scrollTo(0, 0))
  await page.screenshot({ path: 'test-results/study-camera-mobile-active.png', fullPage: true })
  await page.setViewportSize({ width: 1280, height: 720 })
  await page.getByRole('link', { name: 'AI 助手', exact: true }).click()
  await expect.poll(() => page.evaluate(() => window.cameraStreams.every(s => s.getTracks().every(t => t.readyState === 'ended')))).toBe(true)
  await expect(page.getByRole('complementary', { name: '当前自习任务' })).toContainText('专注进行中')
  expect(uploads).toEqual([])
})

test('选择自动暂停后调用现有专注服务，关闭摄像头不会自动继续', async ({ page }) => {
  test.setTimeout(35000)
  await fakeCamera(page)
  await enterRoom(page)
  await page.getByRole('textbox', { name: '这轮学习目标' }).fill('完成作业')
  await page.getByRole('button', { name: '开始专注', exact: true }).click()
  await page.getByRole('checkbox', { name: '本次三帧均未检测到人脸时，暂停当前专注' }).check()
  const controls = []
  page.on('request', r => { if (r.url().endsWith('/study/focus/control')) controls.push(r.postDataJSON().action) })
  await page.getByRole('button', { name: '开启摄像头辅助' }).click()
  await expect(page.getByRole('button', { name: '继续专注', exact: true })).toBeVisible({ timeout: 20000 })
  expect(controls).toEqual(['pause'])
  await page.getByRole('button', { name: '关闭摄像头', exact: true }).click()
  expect(await page.evaluate(() => window.cameraStreams[0].getTracks()[0].readyState)).toBe('ended')
  await expect(page.getByRole('button', { name: '继续专注', exact: true })).toBeVisible()
})

test('加载模型失败关闭已获得的视频流，可重试且手机无横向溢出', async ({ page }) => {
  await fakeCamera(page)
  await page.setViewportSize({ width: 390, height: 844 })
  await page.route('**/models/*.tflite', route => route.abort())
  await enterRoom(page)
  await page.getByRole('button', { name: '开启摄像头辅助' }).click()
  await expect(page.getByRole('alert')).toContainText('本地 AI 模型加载失败', { timeout: 15000 })
  expect(await page.evaluate(() => window.cameraStreams[0].getTracks()[0].readyState)).toBe('ended')
  await expect(page.getByRole('button', { name: '开启摄像头辅助' })).toBeEnabled()
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
  await page.screenshot({ path: 'test-results/study-camera-mobile.png', fullPage: true })
})

test('授权尚未返回时取消，迟到的视频流也会释放', async ({ page }) => {
  await fakeCamera(page, true)
  await enterRoom(page)
  await page.getByRole('button', { name: '开启摄像头辅助' }).click()
  await expect(page.getByRole('button', { name: '取消开启' })).toBeVisible()
  await page.getByRole('button', { name: '取消开启' }).click()
  await page.evaluate(() => window.releaseCamera())
  await expect.poll(() => page.evaluate(() => window.cameraStreams[0].getTracks()[0].readyState)).toBe('ended')
  await expect(page.getByRole('button', { name: '开启摄像头辅助' })).toBeVisible()
})

test('网页隐藏和设备断开时停止摄像头，不自动再次申请权限', async ({ page }) => {
  test.setTimeout(60000)
  await fakeCamera(page)
  await enterRoom(page)
  await page.getByRole('button', { name: '开启摄像头辅助' }).click()
  await expect(page.locator('.camera-status')).toContainText('本次三帧均未检测到人脸', { timeout: 20000 })
  await page.evaluate(() => {
    Object.defineProperty(document, 'hidden', { configurable: true, value: true })
    document.dispatchEvent(new Event('visibilitychange'))
  })
  await expect(page.locator('.camera-status')).toContainText('网页已隐藏')
  expect(await page.evaluate(() => window.cameraStreams[0].getTracks()[0].readyState)).toBe('ended')
  await page.evaluate(() => {
    Object.defineProperty(document, 'hidden', { configurable: true, value: false })
    document.dispatchEvent(new Event('visibilitychange'))
  })
  expect(await page.evaluate(() => window.cameraRequests.length)).toBe(1)
  await page.getByRole('button', { name: '开启摄像头辅助' }).click()
  await expect(page.locator('.camera-status')).toContainText('本次三帧均未检测到人脸', { timeout: 15000 })
  await page.evaluate(() => window.cameraStreams[1].getVideoTracks()[0].dispatchEvent(new Event('ended')))
  await expect(page.getByRole('alert')).toContainText('摄像头已断开')
  expect(await page.evaluate(() => window.cameraStreams[1].getTracks()[0].readyState)).toBe('ended')
})
