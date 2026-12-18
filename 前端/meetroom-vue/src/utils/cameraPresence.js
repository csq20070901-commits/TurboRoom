export const CAMERA_CHECK_INTERVAL = 5 * 60 * 1000

// Require three usable frames. Missing frames must never become an absence verdict.
// Face presence is neither an identity check nor evidence that someone is learning.
export function summarizePresence(samples) {
  if (samples.length !== 3 || samples.some(n => !Number.isInteger(n) || n < 0)) return 'unknown'
  if (samples.some(n => n > 1)) return 'multiple'
  if (samples.some(n => n === 1)) return 'present'
  return 'missing'
}
