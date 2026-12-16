import type { AxiosInstance } from 'axios';
import type {
  ApiResponse,
  AuthResponse,
  SessionResponse,
  UserPreferencesDto,
  UserSummary,
} from '../../types/common';
import { unwrap } from '../http';

export interface RegisterRequest {
  email: string;
  password: string;
  firstName: string;
  lastName: string;
  phoneNumber?: string;
}

export interface LoginRequest {
  email: string;
  password: string;
  deviceLabel?: string;
}

export interface ChangePasswordRequest {
  currentPassword: string;
  newPassword: string;
}

export interface UpdateProfileRequest {
  firstName?: string;
  lastName?: string;
  phoneNumber?: string;
}

export function createAuthApi(http: AxiosInstance) {
  return {
    register: (body: RegisterRequest) =>
      unwrap(http.post<ApiResponse<AuthResponse>>('/api/v1/auth/register', body)),
    login: (body: LoginRequest) =>
      unwrap(http.post<ApiResponse<AuthResponse>>('/api/v1/auth/login', body)),
    refresh: (refreshToken: string) =>
      unwrap(http.post<ApiResponse<AuthResponse>>('/api/v1/auth/refresh', { refreshToken })),
    logout: (refreshToken: string) =>
      unwrap(http.post<ApiResponse<void>>('/api/v1/auth/logout', { refreshToken })),
    forgotPassword: (email: string) =>
      unwrap(http.post<ApiResponse<void>>('/api/v1/auth/forgot-password', { email })),
    resetPassword: (token: string, newPassword: string) =>
      unwrap(http.post<ApiResponse<void>>('/api/v1/auth/reset-password', { token, newPassword })),
    changePassword: (body: ChangePasswordRequest) =>
      unwrap(http.post<ApiResponse<void>>('/api/v1/auth/change-password', body)),
    getMe: () =>
      unwrap(http.get<ApiResponse<UserSummary>>('/api/v1/auth/me')),
    updateMe: (body: UpdateProfileRequest) =>
      unwrap(http.patch<ApiResponse<UserSummary>>('/api/v1/auth/me', body)),
    listSessions: () =>
      unwrap(http.get<ApiResponse<SessionResponse[]>>('/api/v1/auth/sessions')),
    revokeSession: (sessionId: string) =>
      unwrap(http.delete<ApiResponse<void>>(`/api/v1/auth/sessions/${sessionId}`)),
    revokeAllSessions: () =>
      unwrap(http.delete<ApiResponse<void>>('/api/v1/auth/sessions')),
    getPreferences: () =>
      unwrap(http.get<ApiResponse<UserPreferencesDto>>('/api/v1/auth/me/preferences')),
    updatePreferences: (body: UserPreferencesDto) =>
      unwrap(http.put<ApiResponse<UserPreferencesDto>>('/api/v1/auth/me/preferences', body)),
  };
}
