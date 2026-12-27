import { ApiError } from './api'
import type { Problem } from './types'

export const UNAUTHORIZED_MESSAGE = 'You are not authorized to perform this action.'
export const GENERIC_ERROR_TEXT = 'Something went wrong. Retry later or contact support.'

export function isForbidden(error: unknown): boolean {
  return error instanceof ApiError && error.status === 403
}

export function problemDetail(error: unknown): string {
  if (error instanceof ApiError) return error.detail
  if (error instanceof Error) return error.message
  return ''
}

export function problemFrom(error: unknown): Problem | null {
  return error instanceof ApiError ? error.problem : null
}

export function isServerOrUnavailable(error: unknown): boolean {
  return error instanceof ApiError && (error.status === 500 || error.status === 503)
}
