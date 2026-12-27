import { reactive } from "vue";
import type { ValidationWarning } from "./types";

export const notification = reactive<{
  message: string;
  warnings: ValidationWarning[];
}>({ message: "", warnings: [] });

export function created(
  name: string,
  version: number,
  warnings: ValidationWarning[],
): void {
  notification.message = `Version ${version} of ${name} was created.`;
  notification.warnings = warnings;
}

export function inform(message: string): void {
  notification.message = message;
  notification.warnings = [];
}

export function clearNotification(): void {
  notification.message = "";
  notification.warnings = [];
}
