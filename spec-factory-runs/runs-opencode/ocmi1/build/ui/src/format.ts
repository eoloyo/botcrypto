import type { Status } from "./types";

export function statusLabel(status: Status): string {
  return status === "ACTIVE" ? "Active" : "Deprecated";
}

export function utcDate(value: string): string {
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) {
    return value;
  }
  return date.toISOString().slice(0, 16).replace("T", " ") + " UTC";
}
