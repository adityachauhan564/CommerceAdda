import axios, { type AxiosRequestConfig } from "axios";
import { toApiError } from "./errors";
import { generateUuid } from "./format";

let accessTokenRef: string | null = null;
let refreshHandler: (() => Promise<string | null>) | null = null;
let logoutHandler: (() => void) | null = null;
let inflightRefresh: Promise<string | null> | null = null;

export function configureApiAuth(options: {
  getAccessToken: () => string | null;
  onRefresh: () => Promise<string | null>;
  onAuthFailure: () => void;
}) {
  accessTokenRef = options.getAccessToken();
  refreshHandler = options.onRefresh;
  logoutHandler = options.onAuthFailure;
}

export function setApiAccessToken(token: string | null) {
  accessTokenRef = token;
}

export const apiClient = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL ?? "",
  withCredentials: true,
  headers: {
    "Content-Type": "application/json",
  },
});

apiClient.interceptors.request.use((config) => {
  config.headers = config.headers ?? {};
  if (!config.headers["X-Correlation-Id"]) {
    config.headers["X-Correlation-Id"] = generateUuid();
  }
  if (accessTokenRef && !config.headers.Authorization) {
    config.headers.Authorization = `Bearer ${accessTokenRef}`;
  }
  return config;
});

interface RetryableConfig extends AxiosRequestConfig {
  _retry?: boolean;
}

apiClient.interceptors.response.use(
  (response) => response,
  async (error) => {
    const original = (error?.config ?? {}) as RetryableConfig;
    const status = error?.response?.status;
    const url = original.url ?? "";

    const isAuthEndpoint =
      url.includes("/api/v1/auth/login") ||
      url.includes("/api/v1/auth/register") ||
      url.includes("/api/v1/auth/refresh");

    if (status === 401 && !original._retry && !isAuthEndpoint && refreshHandler) {
      original._retry = true;
      try {
        if (!inflightRefresh) {
          inflightRefresh = refreshHandler().finally(() => {
            inflightRefresh = null;
          });
        }
        const newToken = await inflightRefresh;
        if (newToken) {
          accessTokenRef = newToken;
          original.headers = {
            ...original.headers,
            Authorization: `Bearer ${newToken}`,
          };
          return apiClient(original);
        }
      } catch {
        // Fall through to logout below
      }
      logoutHandler?.();
    }

    return Promise.reject(toApiError(error));
  }
);
