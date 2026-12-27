import { login, token } from "./auth";
import type { Problem } from "./types";

export class ApiError extends Error {
  readonly status: number;
  readonly problem: Problem;

  constructor(status: number, problem: Problem) {
    super(
      problem.detail || problem.title || `Request failed with status ${status}`,
    );
    this.name = "ApiError";
    this.status = status;
    this.problem = problem;
  }

  get detail(): string {
    return this.problem.detail || this.message;
  }

  get issues() {
    return this.problem.issues || [];
  }
}

export function problemType(problem: Problem): string {
  const type = problem.type || "";
  if (type.startsWith("urn:")) {
    return type.split(":").pop() || type;
  }
  return type.split("/").pop() || type;
}

async function responseProblem(response: Response): Promise<Problem> {
  try {
    return (await response.json()) as Problem;
  } catch {
    return {
      status: response.status,
      title: response.statusText,
      detail: `Request failed with status ${response.status}.`,
    };
  }
}

export async function apiFetch<T>(
  path: string,
  options: RequestInit = {},
): Promise<T> {
  const headers = new Headers(options.headers);
  headers.set("Authorization", `Bearer ${await token()}`);
  if (!headers.has("Accept")) {
    headers.set("Accept", "application/json");
  }
  if (
    options.body &&
    !(options.body instanceof FormData) &&
    !headers.has("Content-Type")
  ) {
    headers.set("Content-Type", "application/json");
  }
  const response = await fetch(path, { ...options, headers });
  if (response.status === 401) {
    login();
  }
  if (!response.ok) {
    throw new ApiError(response.status, await responseProblem(response));
  }
  if (response.status === 204) {
    return undefined as T;
  }
  return (await response.json()) as T;
}

export async function apiContent(path: string): Promise<Blob> {
  const headers = new Headers({ Accept: "text/turtle" });
  headers.set("Authorization", `Bearer ${await token()}`);
  const response = await fetch(path, { headers });
  if (!response.ok) {
    throw new ApiError(response.status, await responseProblem(response));
  }
  return response.blob();
}

export async function downloadFile(
  path: string,
  fallbackName: string,
): Promise<void> {
  const headers = new Headers({ Accept: "text/turtle" });
  headers.set("Authorization", `Bearer ${await token()}`);
  const response = await fetch(path, { headers });
  if (!response.ok) {
    throw new ApiError(response.status, await responseProblem(response));
  }
  const disposition = response.headers.get("Content-Disposition") || "";
  const match = /filename="?([^";]+)"?/.exec(disposition);
  const url = URL.createObjectURL(await response.blob());
  const link = document.createElement("a");
  link.href = url;
  link.download = match?.[1] || fallbackName;
  document.body.appendChild(link);
  link.click();
  link.remove();
  URL.revokeObjectURL(url);
}

export function errorText(error: unknown): string {
  if (error instanceof ApiError) {
    if (error.status === 403) {
      return "You are not authorized to perform this action.";
    }
    if (error.status === 500 || error.status === 503) {
      return `Something went wrong. Retry later or contact support. ${error.detail}`;
    }
    return error.detail;
  }
  return error instanceof Error
    ? error.message
    : "Something went wrong. Retry later or contact support.";
}

export function jsonBody(value: unknown): string {
  return JSON.stringify(value);
}
