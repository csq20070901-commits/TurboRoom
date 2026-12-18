<template>
  <section class="camera-card" aria-labelledby="study-camera-title">
    <div class="camera-heading"><div><small>LOCAL VISION AI</small><h2 id="study-camera-title">摄像头专注辅助</h2></div><span class="camera-badge">每 5 分钟</span></div>
    <p class="camera-intro">本机 AI 检测画面中的人脸，辅助发现可能离座。画面不上传、不录像、不向同桌展示。</p>
    <div v-show="enabled" class="camera-preview"><video ref="video" autoplay muted playsinline aria-label="仅自己可见的摄像头预览"></video><span>仅本机可见</span></div>
    <p v-if="!enabled && !starting && status==='off'" class="camera-status">尚未开启。开启需要你的摄像头授权。</p>
    <p class="camera-status" role="status">{{ statusText }}</p>
    <p v-if="enabled && nextCheck && !checking" class="camera-next">下次检测约 {{ countdown }} 后 · 上次 {{ lastChecked || '尚未完成' }}</p>
    <p v-if="notice" class="camera-notice" role="status">{{ notice }}</p>
    <p v-if="error" class="camera-error" role="alert">{{ error }}</p>
    <label class="camera-option"><input v-model="autoPause" type="checkbox"><span>本次三帧均未检测到人脸时，暂停当前专注</span></label>
    <p class="camera-limit">在镜头前不等于正在学习；低头阅读、遮挡或光线不足可能漏检。暂停后请自行确认并继续，不会自动恢复。切换站内页面、隐藏网页或离开房间会关闭摄像头，专注计时按原规则继续。</p>
    <div class="camera-actions"><button v-if="!enabled && !starting" class="primary" @click="start">开启摄像头辅助</button><button v-if="enabled || starting" @click="stopByUser">{{ starting ? '取消开启' : '关闭摄像头' }}</button><button v-if="enabled && detectorReady" :disabled="checking" @click="checkNow">{{ checking ? 'AI 检测中…' : '立即检测' }}</button></div>
  </section>
</template>

<script setup>
import { computed, onUnmounted, ref, watch } from 'vue'
import { useStudyStore, focusClock } from '../stores/study'
import { useUserStore } from '../stores/user'
import { CAMERA_CHECK_INTERVAL, summarizePresence } from '../utils/cameraPresence'

const study = useStudyStore(), user = useUserStore()
const video = ref(null), enabled = ref(false), starting = ref(false), detectorReady = ref(false)
const checking = ref(false), autoPause = ref(false), error = ref(''), notice = ref('')
const status = ref('off'), nextCheck = ref(0), now = ref(performance.now()), lastChecked = ref('')
const countdown = computed(() => focusClock(Math.max(0, nextCheck.value - now.value)))
const messages = { off: '尚未开启。开启需要你的摄像头授权。', loading: '正在加载本地 AI 模型…', checking: '正在采样三帧，请保持正常学习姿势…', present: '本次检测到人脸 · 不代表已验证学习状态', multiple: '本次画面中出现多张人脸，无法确定哪位是当前用户。', missing: '本次三帧均未检测到人脸，可能离座、低头或被遮挡。', unknown: '本次画面不可用，无法判断；不会据此暂停。', hidden: '网页已隐藏，摄像头已关闭；返回后可手动重新开启。' }
const statusText = computed(() => messages[status.value] || messages.off)
let stream = null, detector = null, generation = 0, interval = null, sampleTimer = null, releaseSample = null, disposed = false

function stop(reason = 'off') {
  generation++
  clearInterval(interval); interval = null
  clearTimeout(sampleTimer); sampleTimer = null
  if (releaseSample) { releaseSample(false); releaseSample = null }
  if (stream) { for (const track of stream.getTracks()) { track.onended = null; track.stop() }; stream = null }
  if (video.value) video.value.srcObject = null
  if (detector) { detector.close(); detector = null }
  enabled.value = false; starting.value = false; detectorReady.value = false; checking.value = false; nextCheck.value = 0; status.value = reason
}
function stopByUser() { stop(); error.value = ''; notice.value = '' }
function sampleDelay() {
  return new Promise(resolve => { releaseSample = resolve; sampleTimer = setTimeout(() => { releaseSample = null; resolve(true) }, 2000) })
}
function cameraError(e) {
  if (e.name === 'NotAllowedError' || e.name === 'SecurityError') return '摄像头权限被拒绝。请在浏览器网站权限中允许后重试，也可以继续不用摄像头学习。'
  if (e.name === 'NotFoundError') return '未找到摄像头，请连接设备后重试。'
  if (e.name === 'NotReadableError') return '摄像头可能被其他应用占用，请关闭占用后重试。'
  return '摄像头或本地 AI 模型加载失败。请检查设备和模型静态文件后重试，学习计时不受影响。'
}
async function start() {
  if (starting.value || enabled.value || disposed) return
  error.value = ''; notice.value = ''; lastChecked.value = ''
  if (!window.isSecureContext || !navigator.mediaDevices?.getUserMedia) {
    error.value = '当前环境无法访问摄像头。请使用 HTTPS 部署，或在本机 localhost / 127.0.0.1 打开。'; return
  }
  if (document.hidden || !study.room) return
  const version = ++generation
  starting.value = true; status.value = 'loading'
  try {
    const camera = await navigator.mediaDevices.getUserMedia({ video: { facingMode: 'user', width: { ideal: 640 }, height: { ideal: 480 } }, audio: false })
    if (version !== generation || disposed) { camera.getTracks().forEach(t => t.stop()); return }
    stream = camera; enabled.value = true
    for (const track of stream.getVideoTracks()) track.onended = () => { stop(); error.value = '摄像头已断开，请检查设备后重新开启。' }
    video.value.srcObject = stream
    await video.value.play()
    if (version !== generation) return
    const { FaceDetector, FilesetResolver } = await import('@mediapipe/tasks-vision')
    if (version !== generation) return
    const base = import.meta.env.BASE_URL
    const files = await FilesetResolver.forVisionTasks(`${base}vision`)
    if (version !== generation) return
    const model = await FaceDetector.createFromOptions(files, { baseOptions: { modelAssetPath: `${base}models/blaze_face_short_range.tflite`, delegate: 'CPU' }, runningMode: 'VIDEO', minDetectionConfidence: 0.6 })
    if (version !== generation) { model.close(); return }
    detector = model; detectorReady.value = true; starting.value = false
    await checkNow()
    if (version !== generation) return
    interval = setInterval(() => {
      now.value = performance.now()
      if (!checking.value && nextCheck.value && now.value >= nextCheck.value) checkNow()
    }, 1000)
  } catch (e) {
    if (version === generation) { stop(); error.value = cameraError(e) }
  }
}
async function checkNow() {
  if (!enabled.value || !detector || checking.value || document.hidden) return
  const version = generation, sessionId = study.session?.id
  checking.value = true; status.value = 'checking'; notice.value = ''
  nextCheck.value = performance.now() + CAMERA_CHECK_INTERVAL
  const samples = []
  let lastVideoTime = -1
  try {
    for (let i = 0; i < 3; i++) {
      if (i && !await sampleDelay()) return
      if (version !== generation || document.hidden) return
      const frame = video.value
      if (!frame || frame.readyState < 2 || frame.videoWidth === 0 || frame.currentTime === lastVideoTime || !stream?.getVideoTracks().some(t => t.readyState === 'live' && !t.muted)) { samples.push(null); continue }
      lastVideoTime = frame.currentTime
      samples.push(detector.detectForVideo(frame, performance.now()).detections.length)
    }
    if (version !== generation) return
    const result = summarizePresence(samples)
    status.value = result; lastChecked.value = new Date().toLocaleTimeString('zh-CN', { hour12: false })
    if (result === 'missing' && autoPause.value && sessionId && study.session?.id === sessionId && study.session.state === 'RUNNING' && !study.busy) {
      try {
        await study.control('pause')
        if (version === generation) notice.value = '已请求暂停当前专注。请确认计时状态，回到座位后手动继续。'
      } catch {
        if (version === generation) notice.value = '暂停未成功，请检查连接并手动暂停；检测结果不会扣除已累计时长。'
      }
    }
  } catch {
    if (version === generation) { status.value = 'unknown'; notice.value = '本地 AI 检测失败，可立即重试或关闭摄像头。' }
  } finally { if (version === generation) { checking.value = false; now.value = performance.now() } }
}
function onVisibility() { if (document.hidden && (enabled.value || starting.value)) stop('hidden') }
document.addEventListener('visibilitychange', onVisibility)
watch([() => study.room?.id, () => user.getToken('cust')], () => { stop(); autoPause.value = false; error.value = ''; notice.value = ''; lastChecked.value = '' })
onUnmounted(() => { disposed = true; stop(); document.removeEventListener('visibilitychange', onVisibility) })
</script>

<style scoped>
.camera-card{min-width:0;padding:24px;border:1px solid #e0e8e1;border-radius:18px;background:#fff;color:#21483b}.camera-heading{display:flex;justify-content:space-between;align-items:center;gap:12px}.camera-heading small{font-size:10px;letter-spacing:1.5px;color:#789080}.camera-heading h2{font-size:18px;margin:5px 0 0}.camera-badge{flex:none;border-radius:20px;padding:5px 10px;background:#edf4e8;color:#43694d;font-size:12px}.camera-intro,.camera-limit{color:#6c7e70;font-size:13px;line-height:1.8}.camera-preview{position:relative;margin:16px 0;background:#17382e;border-radius:12px;overflow:hidden;aspect-ratio:4/3;max-width:400px}.camera-preview video{display:block;width:100%;height:100%;object-fit:cover;transform:scaleX(-1)}.camera-preview>span{position:absolute;bottom:10px;left:10px;background:#153d30d9;color:#fff;border-radius:6px;padding:4px 8px;font-size:12px}.camera-status{font-size:14px;line-height:1.8;margin-bottom:6px}.camera-next{font-size:12px;color:#73826f;font-variant-numeric:tabular-nums}.camera-option{display:flex;flex-direction:row;min-height:44px;align-items:flex-start;gap:10px;font-size:13px;line-height:1.7;margin-top:18px;cursor:pointer}.camera-option input{flex:none;width:18px;height:18px;min-height:18px;padding:0;margin:2px 0;accent-color:#226b53}.camera-limit{font-size:12px}.camera-actions{display:flex;flex-wrap:wrap;gap:10px;margin-top:16px}.camera-actions button{min-height:44px;font-size:13px}.camera-error,.camera-notice{padding:10px 12px;background:#fff7e9;border-radius:8px;font-size:13px;line-height:1.8;color:#795421}.camera-actions button:focus-visible{outline:2px solid #226b53;outline-offset:3px}@media(max-width:520px){.camera-card{padding:20px}.camera-heading{align-items:flex-start}.camera-preview{max-width:100%}}
</style>
