import { reactive } from 'vue'
import type { VocabularyValidationWarning } from './types'

export interface FlashState {
  successMessage: string
  warnings: VocabularyValidationWarning[]
  vocabularyName: string
}

const STORAGE_KEY = 'vm_flash'

function readStored(): FlashState {
  try {
    const raw = sessionStorage.getItem(STORAGE_KEY)
    if (!raw) return { successMessage: '', warnings: [], vocabularyName: '' }
    const parsed = JSON.parse(raw) as Partial<FlashState>
    return {
      successMessage: parsed.successMessage ?? '',
      warnings: Array.isArray(parsed.warnings) ? parsed.warnings : [],
      vocabularyName: parsed.vocabularyName ?? '',
    }
  } catch {
    return { successMessage: '', warnings: [], vocabularyName: '' }
  }
}

export const flash = reactive<FlashState>(readStored())

export function setFlash(value: FlashState): void {
  flash.successMessage = value.successMessage
  flash.warnings = value.warnings
  flash.vocabularyName = value.vocabularyName
  try {
    sessionStorage.setItem(STORAGE_KEY, JSON.stringify(value))
  } catch {
    // ignore storage failures
  }
}

export function clearFlash(): void {
  flash.successMessage = ''
  flash.warnings = []
  flash.vocabularyName = ''
  try {
    sessionStorage.removeItem(STORAGE_KEY)
  } catch {
    // ignore storage failures
  }
}

export function refreshFlashFromStorage(): void {
  const stored = readStored()
  flash.successMessage = stored.successMessage
  flash.warnings = stored.warnings
  flash.vocabularyName = stored.vocabularyName
}

const EXTERNAL_STORAGE_KEY = 'vm_external_message'

export const externalFlash = reactive({ successMessage: '' })

export function setExternalFlash(message: string): void {
  externalFlash.successMessage = message
  try {
    sessionStorage.setItem(EXTERNAL_STORAGE_KEY, message)
  } catch {
    // ignore storage failures
  }
}

export function clearExternalFlash(): void {
  externalFlash.successMessage = ''
  try {
    sessionStorage.removeItem(EXTERNAL_STORAGE_KEY)
  } catch {
    // ignore storage failures
  }
}

export function hydrateExternalFlash(): void {
  try {
    externalFlash.successMessage = sessionStorage.getItem(EXTERNAL_STORAGE_KEY) ?? ''
  } catch {
    externalFlash.successMessage = ''
  }
}
