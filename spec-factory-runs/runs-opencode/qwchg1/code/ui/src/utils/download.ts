import type { DownloadedFile } from '@/api/client';

/**
 * Saves an API download as a file. The request carries the Bearer token, so the
 * bytes come through fetch and are offered through an object URL; the file name
 * comes from the Content-Disposition header of the API (D29).
 */
export async function saveDownload(
  download: Promise<DownloadedFile>,
  fallbackFilename: string,
): Promise<void> {
  const { blob, filename } = await download;
  if (typeof URL.createObjectURL !== 'function') return;
  const url = URL.createObjectURL(blob);
  const anchor = document.createElement('a');
  anchor.href = url;
  anchor.download = filename ?? fallbackFilename;
  document.body.appendChild(anchor);
  anchor.click();
  anchor.remove();
  URL.revokeObjectURL(url);
}
