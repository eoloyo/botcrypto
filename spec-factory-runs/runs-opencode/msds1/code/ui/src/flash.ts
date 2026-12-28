import { reactive } from 'vue';

export interface FlashWarning {
  code?: string;
  description?: string;
  location?: string;
}

export interface FlashState {
  path: string;
  success: string;
  warnings: FlashWarning[];
  vocabularyName: string;
  version: number | null;
  created: boolean;
}

export const flash = reactive<FlashState>({
  path: '',
  success: '',
  warnings: [],
  vocabularyName: '',
  version: null,
  created: false,
});

export function setSuccessFlash(path: string, success: string): void {
  flash.path = path;
  flash.success = success;
  flash.warnings = [];
  flash.vocabularyName = '';
  flash.version = null;
  flash.created = false;
}

export function setCreatedFlash(
  path: string,
  name: string,
  version: number,
  warnings: FlashWarning[],
): void {
  flash.path = path;
  flash.success = `Version ${version} of ${name} was created.`;
  flash.warnings = warnings;
  flash.vocabularyName = name;
  flash.version = version;
  flash.created = true;
}

export function setWarningsOnly(path: string, name: string, warnings: FlashWarning[]): void {
  flash.path = path;
  flash.success = '';
  flash.warnings = warnings;
  flash.vocabularyName = name;
  flash.version = null;
  flash.created = false;
}

export function clearFlash(): void {
  flash.path = '';
  flash.success = '';
  flash.warnings = [];
  flash.vocabularyName = '';
  flash.version = null;
  flash.created = false;
}
