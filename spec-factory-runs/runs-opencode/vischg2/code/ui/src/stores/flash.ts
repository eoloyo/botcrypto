import { reactive } from 'vue';
import type { ValidationWarning } from '@/api/types';

/**
 * One-shot messages carried over a navigation: after a successful creation the UI
 * opens the details page and shows the notification and the validation warnings
 * there (D14, D72, D113, D180).
 */
export interface Flash {
  notice: string | null;
  warnings: ValidationWarning[];
}

export const flash = reactive<Flash>({ notice: null, warnings: [] });

export function setFlash(notice: string, warnings: ValidationWarning[] = []): void {
  flash.notice = notice;
  flash.warnings = warnings;
}

export function consumeFlash(): Flash {
  const consumed: Flash = { notice: flash.notice, warnings: [...flash.warnings] };
  flash.notice = null;
  flash.warnings = [];
  return consumed;
}
