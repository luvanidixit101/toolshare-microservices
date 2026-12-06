import axios, { AxiosError, type AxiosInstance, type InternalAxiosRequestConfig } from 'axios';
import type { AuthUser } from '@/types';

const baseURL = import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080/api';

const api: AxiosInstance = axios.create({
  baseURL,
  headers: { 'Content-Type': 'application/json' },
  timeout: 15000,
});

const TOKEN_KEY = 'toolshare_token';
const USER_KEY = 'toolshare_user';

export function getStoredToken(): string | null {
  return localStorage.getItem(TOKEN_KEY);
}

export function getStoredUser(): AuthUser | null {
  const raw = localStorage.getItem(USER_KEY);
  if (!raw) return null;
  try {
    const user = JSON.parse(raw) as AuthUser;
    // Check JWT expiry (decode payload without library)
    if (user.token && !user.token.startsWith('mock-')) {
      const parts = user.token.split('.');
      if (parts.length === 3) {
        const payload = JSON.parse(atob(parts[1].replace(/-/g, '+').replace(/_/g, '/')));
        if (payload.exp && Date.now() / 1000 > payload.exp) {
          clearAuth();
          return null;
        }
      }
    }
    return user;
  } catch {
    return null;
  }
}

export function storeAuth(user: AuthUser): void {
  localStorage.setItem(TOKEN_KEY, user.token);
  localStorage.setItem(USER_KEY, JSON.stringify(user));
}

export function clearAuth(): void {
  localStorage.removeItem(TOKEN_KEY);
  localStorage.removeItem(USER_KEY);
}

// Request interceptor: attach JWT + Correlation ID
api.interceptors.request.use(
  (config: InternalAxiosRequestConfig) => {
    const token = getStoredToken();
    if (config.headers) {
      if (token) {
        config.headers.Authorization = `Bearer ${token}`;
      }
      if (!config.headers['X-Correlation-Id']) {
        config.headers['X-Correlation-Id'] =
          typeof crypto !== 'undefined' && crypto.randomUUID
            ? crypto.randomUUID()
            : `${Date.now()}-${Math.random().toString(36).slice(2, 8)}`;
      }
    }
    return config;
  },
  (error) => Promise.reject(error)
);

interface ErrorBody {
  message?: string;
  errorCode?: string;
  fieldErrors?: Record<string, string>;
  errors?: Record<string, string>;
}

// Response interceptor: global error handling
api.interceptors.response.use(
  (response) => response,
  (error: AxiosError<ErrorBody>) => {
    const status = error.response?.status;
    const body = error.response?.data;
    const fieldErrors = body?.fieldErrors ?? body?.errors ?? {};
    const errorCode = body?.errorCode;
    let message = body?.message;
    if (Object.keys(fieldErrors).length > 0 && (!message || message.startsWith('Validation failed'))) {
      message = Object.values(fieldErrors)[0];
    }

    if (status === 401) {
      const currentToken = getStoredToken();
      if (currentToken && !currentToken.startsWith('mock-jwt-token-')) {
        clearAuth();
        if (!window.location.pathname.startsWith('/auth/login')) {
          window.location.href = '/auth/login?session=expired';
        }
      }
    }

    const friendly = mapErrorToMessage(status, message);
    return Promise.reject({ status, errorCode, fieldErrors, message: friendly });
  }
);

export function mapErrorToMessage(
  status: number | undefined,
  backendMessage: string | undefined
): string {
  if (!status) {
    return 'Unable to connect to the server. Please check your internet connection.';
  }
  switch (status) {
    case 400:
      return backendMessage || 'Please check the entered information and try again.';
    case 401:
      return backendMessage || (window.location.pathname.startsWith('/auth/login')
        ? 'Incorrect email or password. Please try again.'
        : 'Your session has expired. Please log in again.');
    case 403:
      return backendMessage || "You don't have permission to perform this action.";
    case 404:
      return backendMessage || 'The requested information could not be found.';
    case 405:
      return 'This action is not supported.';
    case 409:
      return backendMessage || 'This request conflicts with existing information. Please refresh and try again.';
    case 413:
      return backendMessage || 'The uploaded file is too large.';
    case 415:
      return 'This file format is not supported.';
    case 422:
      return backendMessage || 'Please correct the highlighted fields and try again.';
    case 428:
      return backendMessage || 'Please complete your profile before continuing.';
    case 429:
      return 'Too many requests. Please wait a moment and try again.';
    case 500:
      return 'Something went wrong on our side. Please try again later.';
    case 502:
      return 'The service is temporarily unavailable. Please try again.';
    case 503:
      return 'ToolShare is temporarily unavailable. Please try again later.';
    default:
      return backendMessage || 'Something went wrong. Please try again.';
  }
}

export default api;
