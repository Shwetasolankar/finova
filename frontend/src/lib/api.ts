import axios, { type AxiosError, type InternalAxiosRequestConfig } from 'axios';
import { session } from './session';

/** Mirrors the backend envelope: { success, data, error, timestamp }. */
export interface ApiError {
  code: string;
  message: string;
  details: { field: string; message: string }[];
}
export interface ApiResponse<T> {
  success: boolean;
  data: T | null;
  error: ApiError | null;
  timestamp: string;
}

export interface UserDto {
  id: number;
  email: string;
  fullName: string;
  timezone: string;
  currency: string;
  status: string;
  emailVerified: boolean;
  roles: string[];
  createdAt: string;
}
export interface AuthResponse {
  accessToken: string;
  refreshToken: string;
  tokenType: string;
  expiresInSeconds: number;
  user: UserDto;
}

export const api = axios.create({
  baseURL: import.meta.env.VITE_API_URL ?? '/api/v1',
  timeout: 10_000,
});

api.interceptors.request.use((config) => {
  const token = session.getAccessToken();
  if (token) config.headers.set('Authorization', `Bearer ${token}`);
  return config;
});

// ---- automatic refresh: when an access token expires, get a new one once and retry the request ----
let refreshing: Promise<boolean> | null = null;
let onSessionExpired: () => void = () => {};
export function setSessionExpiredHandler(handler: () => void) { onSessionExpired = handler; }

/** Exchanges the stored refresh token for new tokens. Shared, so parallel 401s trigger only one refresh. */
export function refreshSession(): Promise<boolean> {
  if (!refreshing) {
    const refreshToken = session.getRefreshToken();
    refreshing = (refreshToken
      ? axios.post<ApiResponse<AuthResponse>>(`${api.defaults.baseURL}/auth/refresh`, { refreshToken })
          .then((res) => {
            const data = res.data.data;
            if (!data) return false;
            session.setAccessToken(data.accessToken);
            session.setRefreshToken(data.refreshToken);
            return true;
          })
          .catch(() => false)
      : Promise.resolve(false)
    ).finally(() => { refreshing = null; });
  }
  return refreshing;
}

api.interceptors.response.use(undefined, async (error: AxiosError) => {
  const original = error.config as (InternalAxiosRequestConfig & { _retried?: boolean }) | undefined;
  const isAuthCall = original?.url?.startsWith('/auth/') ?? false;
  if (error.response?.status === 401 && original && !original._retried && !isAuthCall) {
    original._retried = true;
    if (await refreshSession()) return api(original);
    session.clear();
    onSessionExpired();
  }
  return Promise.reject(error);
});

export interface DashboardData {
  currency: string;
  month: string;
  totalBalance: number;
  totalIncome: number;
  totalExpense: number;
  netSavings: number;
  savingsRatePercent: number | null;
  recentTransactions: { id: number; type: string; amount: number; description: string | null; merchant: string | null;
    categoryName: string | null; walletName: string; occurredAt: string }[];
  topCategories: { name: string; color: string; total: number; percentOfExpense: number }[];
  monthlyTrend: { month: string; income: number; expense: number }[];
  goals: { id: number; name: string; targetAmount: number; currentAmount: number; progressPercent: number; targetDate: string | null }[];
  upcomingPayments: { type: string; name: string; amount: number; dueDate: string; overdue: boolean }[];
}
export interface LoginActivityDto { success: boolean; failureReason: string | null; ipAddress: string | null; userAgent: string | null; createdAt: string }
export interface PageDto<T> { content: T[]; page: number; size: number; totalElements: number; totalPages: number }

export interface WalletDto {
  id: number; name: string; type: 'CASH' | 'BANK' | 'UPI' | 'CREDIT_CARD' | 'CUSTOM'; currency: string;
  balance: number; creditLimit: number | null; archived: boolean;
}
export interface CategoryDto { id: number; name: string; kind: 'INCOME' | 'EXPENSE'; icon: string; color: string; isDefault: boolean }
export interface TransactionDto {
  id: number; type: 'INCOME' | 'EXPENSE' | 'TRANSFER' | 'OPENING'; walletId: number; walletName: string | null;
  toWalletId: number | null; toWalletName: string | null; categoryId: number | null; categoryName: string | null;
  categoryColor: string | null; amount: number; description: string | null; merchant: string | null;
  paymentMethod: string | null; notes: string | null; occurredAt: string; createdAt: string;
}

/** GET and return only `data`, or throw a readable Error. */
export async function getData<T>(url: string): Promise<T> {
  const res = await api.get<ApiResponse<T>>(url);
  if (!res.data.success || res.data.data === null) {
    throw new Error(res.data.error?.message ?? 'Unexpected response from the server.');
  }
  return res.data.data;
}

/** PUT and return `data`. */
export async function putData<T>(url: string, body: unknown): Promise<T> {
  const res = await api.put<ApiResponse<T>>(url, body);
  if (!res.data.success || res.data.data === null) {
    throw new Error(res.data.error?.message ?? 'Unexpected response from the server.');
  }
  return res.data.data;
}

/** DELETE (the server answers without data). */
export async function deleteData(url: string): Promise<void> {
  const res = await api.delete<ApiResponse<null>>(url);
  if (!res.data.success) {
    throw new Error(res.data.error?.message ?? 'Unexpected response from the server.');
  }
}

/** PATCH and return `data`. */
export async function patchData<T>(url: string, body: unknown): Promise<T> {
  const res = await api.patch<ApiResponse<T>>(url, body);
  if (!res.data.success || res.data.data === null) {
    throw new Error(res.data.error?.message ?? 'Unexpected response from the server.');
  }
  return res.data.data;
}

/** POST and return `data` (null for endpoints that answer with no data). */
export async function postData<T = null>(url: string, body?: unknown): Promise<T> {
  const res = await api.post<ApiResponse<T>>(url, body);
  if (!res.data.success) {
    throw new Error(res.data.error?.message ?? 'Unexpected response from the server.');
  }
  return res.data.data as T;
}

export function errorMessage(err: unknown): string {
  if (axios.isAxiosError(err)) {
    const body = err.response?.data as ApiResponse<unknown> | undefined;
    const first = body?.error?.details?.[0]?.message;
    if (first) return first;
    if (body?.error?.message) return body.error.message;
    if (err.response?.status === 429) return 'Too many attempts. Please wait a minute and try again.';
    if (!err.response) return 'Cannot reach the FINOVA server.';
    return `Request failed (${err.response.status}).`;
  }
  return err instanceof Error ? err.message : 'Something went wrong.';
}
