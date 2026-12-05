import type { AxiosError } from "axios";
import type { ProblemDetail } from "@/types/api";

export class ApiError extends Error {
  readonly status: number;
  readonly title: string;
  readonly correlationId: string;
  readonly errors?: Record<string, string>;

  constructor(
    message: string,
    status = 500,
    title = "Error",
    correlationId = "unavailable",
    errors?: Record<string, string>
  ) {
    super(message);
    this.name = "ApiError";
    this.status = status;
    this.title = title;
    this.correlationId = correlationId;
    this.errors = errors;
  }
}

export function toApiError(error: unknown): ApiError {
  if (error instanceof ApiError) {
    return error;
  }
  const axiosErr = error as AxiosError<ProblemDetail> | undefined;
  const response = axiosErr?.response;
  if (response) {
    const body = response.data;
    const headerCorr = response.headers?.["x-correlation-id"];
    const correlationId =
      body?.correlationId || (typeof headerCorr === "string" ? headerCorr : "unavailable");
    const detail = body?.detail || body?.title || axiosErr.message || "Request failed";
    return new ApiError(detail, response.status, body?.title ?? "Error", correlationId, body?.errors);
  }
  if (error instanceof Error) {
    return new ApiError(error.message, 0, "Network Error", "unavailable");
  }
  return new ApiError("An unexpected error occurred", 500, "Error", "unavailable");
}
