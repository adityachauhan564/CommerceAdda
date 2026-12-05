import type { PageResponse } from "@/types/api";

export function formatMoney(amount: number | string | null | undefined, currency = "INR"): string {
  const numeric = typeof amount === "string" ? Number(amount) : (amount ?? 0);
  try {
    return new Intl.NumberFormat("en-IN", {
      style: "currency",
      currency: currency || "INR",
      maximumFractionDigits: 2,
    }).format(Number.isFinite(numeric) ? numeric : 0);
  } catch {
    return `${currency} ${(Number.isFinite(numeric) ? numeric : 0).toFixed(2)}`;
  }
}

export function formatDateTime(value: string | null | undefined): string {
  if (!value) {
    return "—";
  }
  const parsed = new Date(value);
  if (Number.isNaN(parsed.getTime())) {
    return value;
  }
  return new Intl.DateTimeFormat("en-IN", {
    dateStyle: "medium",
    timeStyle: "short",
  }).format(parsed);
}

export function shortId(id: string | null | undefined): string {
  if (!id) {
    return "—";
  }
  return id.length > 12 ? `${id.slice(0, 8)}...` : id;
}

export function pageNumberOf<T>(page: PageResponse<T> | undefined): number {
  if (!page) {
    return 0;
  }
  return page.number ?? page.page ?? 0;
}

export function generateUuid(): string {
  if (typeof crypto !== "undefined" && typeof crypto.randomUUID === "function") {
    return crypto.randomUUID();
  }
  return `ca-${Date.now()}-${Math.random().toString(16).slice(2, 10)}`;
}

export function slugify(input: string): string {
  return input
    .toLowerCase()
    .trim()
    .replace(/[^a-z0-9\s-]/g, "")
    .replace(/\s+/g, "-")
    .replace(/-+/g, "-")
    .replace(/^-|-$/g, "");
}
