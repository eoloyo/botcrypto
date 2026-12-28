/** Dates are shown in UTC as 'YYYY-MM-DD HH:mm UTC' (D60). */
export function formatDateTime(iso: string | null | undefined): string {
  if (!iso) return '';
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return iso;
  const pad = (value: number): string => String(value).padStart(2, '0');
  const day = `${date.getUTCFullYear()}-${pad(date.getUTCMonth() + 1)}-${pad(date.getUTCDate())}`;
  const time = `${pad(date.getUTCHours())}:${pad(date.getUTCMinutes())}`;
  return `${day} ${time} UTC`;
}

/** UI labels of the status values: 'Active' shows ACTIVE, 'Deprecated' shows DEPRECATED (D6). */
export function statusLabel(status: string): string {
  if (status === 'ACTIVE') return 'Active';
  if (status === 'DEPRECATED') return 'Deprecated';
  return status;
}
