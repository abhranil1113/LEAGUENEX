import axios, { AxiosError, AxiosInstance, InternalAxiosRequestConfig } from 'axios';
import type { ApiError, ApiResponse, AuthResponse } from '../types/common';

export class ApiClientError extends Error {
  status: number;
  validationErrors?: Record<string, string>;
  path?: string;

  constructor(status: number, message: string, validationErrors?: Record<string, string>, path?: string) {
    super(message);
    this.name = 'ApiClientError';
    this.status = status;
    this.validationErrors = validationErrors;
    this.path = path;
  }
}

export interface TokenStore {
  getAccessToken(): string | null;
  getRefreshToken(): string | null;
  setTokens(auth: AuthResponse): void;
  clear(): void;
}

export function createBrowserTokenStore(storagePrefix: string): TokenStore {
  const accessKey = `${storagePrefix}:accessToken`;
  const refreshKey = `${storagePrefix}:refreshToken`;
  const userKey = `${storagePrefix}:user`;
  return {
    getAccessToken: () => localStorage.getItem(accessKey),
    getRefreshToken: () => localStorage.getItem(refreshKey),
    setTokens: (auth: AuthResponse) => {
      localStorage.setItem(accessKey, auth.accessToken);
      localStorage.setItem(refreshKey, auth.refreshToken);
      localStorage.setItem(userKey, JSON.stringify(auth.user));
    },
    clear: () => {
      localStorage.removeItem(accessKey);
      localStorage.removeItem(refreshKey);
      localStorage.removeItem(userKey);
    },
  };
}

export function resolveApiBaseUrl(): string {
  const env = (import.meta as unknown as { env?: Record<string, string> }).env;
  return env?.VITE_API_BASE_URL || 'http://localhost:8080';
}

const PUBLIC_AUTH_PATHS = [
  '/api/v1/auth/login',
  '/api/v1/auth/register',
  '/api/v1/auth/refresh',
  '/api/v1/auth/forgot-password',
  '/api/v1/auth/reset-password',
  '/api/v1/lookups/',
  '/api/v1/fan-portal/public/',
];

function isPublicRequest(url?: string): boolean {
  if (!url) return false;
  return PUBLIC_AUTH_PATHS.some((prefix) => url.includes(prefix));
}

export function createHttpClient(
  tokenStore: TokenStore,
  onSessionExpired?: () => void,
  baseURL: string = resolveApiBaseUrl()
): AxiosInstance {
  let refreshPromise: Promise<string | null> | null = null;
  const client = axios.create({
    baseURL,
    timeout: 20000,
    headers: { 'Content-Type': 'application/json' },
  });

  client.interceptors.request.use((config: InternalAxiosRequestConfig) => {
    if (!isPublicRequest(config.url)) {
      const token = tokenStore.getAccessToken();
      if (token && !config.headers.Authorization) {
        config.headers.Authorization = `Bearer ${token}`;
      }
    }
    return config;
  });

  client.interceptors.response.use(
    (response) => response,
    async (error: AxiosError<ApiError>) => {
      const original = error.config as (InternalAxiosRequestConfig & { _retry?: boolean }) | undefined;
      if (
        error.response?.status === 401 &&
        original &&
        !original._retry &&
        !isPublicRequest(original.url) &&
        !original.url?.includes('/api/v1/auth/logout')
      ) {
        original._retry = true;
        const refreshToken = tokenStore.getRefreshToken();
        if (refreshToken) {
          try {
            if (!refreshPromise) {
              refreshPromise = axios
                .post<ApiResponse<AuthResponse>>(`${baseURL}/api/v1/auth/refresh`, { refreshToken })
                .then((res) => {
                  tokenStore.setTokens(res.data.data);
                  return res.data.data.accessToken;
                })
                .finally(() => {
                  refreshPromise = null;
                });
            }
            const newToken = await refreshPromise;
            if (newToken) {
              original.headers.Authorization = `Bearer ${newToken}`;
              return client(original);
            }
          } catch {
            tokenStore.clear();
            onSessionExpired?.();
          }
        } else {
          tokenStore.clear();
          onSessionExpired?.();
        }
      }

      const apiErr = error.response?.data;
      throw new ApiClientError(
        error.response?.status ?? 0,
        apiErr?.message || error.message || 'Network or server error',
        apiErr?.validationErrors,
        apiErr?.path
      );
    }
  );

  return client;
}

export async function unwrap<T>(promise: Promise<{ data: ApiResponse<T> }>): Promise<T> {
  const res = await promise;
  return res.data.data;
}
