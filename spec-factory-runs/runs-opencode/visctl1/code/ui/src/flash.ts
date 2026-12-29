// One-shot messages carried across a route change (D14, D72, D113, D180, D210).
import type { Warning } from './types'

export interface Flash {
  message: string
  warnings?: Warning[]
}

const KEY = 'vm.flash'

export function setFlash(flash: Flash): void {
  sessionStorage.setItem(KEY, JSON.stringify(flash))
}

export function takeFlash(): Flash | null {
  const raw = sessionStorage.getItem(KEY)
  if (!raw) return null
  sessionStorage.removeItem(KEY)
  try {
    return JSON.parse(raw) as Flash
  } catch {
    return null
  }
}
