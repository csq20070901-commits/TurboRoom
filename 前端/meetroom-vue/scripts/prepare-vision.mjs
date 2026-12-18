import { cp, mkdir, readFile } from 'node:fs/promises'
import { createHash } from 'node:crypto'

// Serve the pinned runtime locally; no CDN is needed on student devices.
const root = new URL('../', import.meta.url)
const model = await readFile(new URL('public/models/blaze_face_short_range.tflite', root))
if (createHash('sha256').update(model).digest('hex') !== 'b4578f35940bf5a1a655214a1cce5cab13eba73c1297cd78e1a04c2380b0152f') {
  throw new Error('The bundled face detector model is damaged. Restore public/models/blaze_face_short_range.tflite from the source package.')
}
await mkdir(new URL('public/vision/', root), { recursive: true })
await cp(new URL('node_modules/@mediapipe/tasks-vision/wasm/', root), new URL('public/vision/', root), { recursive: true })
