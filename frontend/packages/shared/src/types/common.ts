export interface ApiResponse<T> {
  success: boolean;
  message?: string;
  data: T;
  timestamp?: string;
}

export interface ApiError {
  timestamp: string;
  status: number;
  error: string;
  message: string;
  path: string;
  validationErrors?: Record<string, string>;
}

export interface PageResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  first?: boolean;
  last: boolean;
  hasNext?: boolean;
  hasPrevious?: boolean;
}

export type RoleCode =
  | 'SUPER_ADMIN'
  | 'LEAGUE_ADMIN'
  | 'CLUB_ADMIN'
  | 'COACH'
  | 'ATHLETE'
  | 'REFEREE';

export interface UserSummary {
  id: string;
  email: string;
  firstName: string;
  lastName: string;
  phoneNumber?: string | null;
  status: string;
  roles: RoleCode[];
  lastLoginAt?: string | null;
}

export interface AuthResponse {
  accessToken: string;
  refreshToken: string;
  user: UserSummary;
}

export interface SessionResponse {
  id: string;
  deviceLabel?: string | null;
  createdAt: string;
  expiresAt: string;
}

export interface UserPreferencesDto {
  locale: string;
  timezone: string;
  notificationEmail: boolean;
  notificationInApp: boolean;
  notificationTypes: Record<string, unknown>;
  theme: string;
}

export interface PaginationParams {
  page?: number;
  size?: number;
  sort?: string;
}

export type GenericRecord = Record<string, unknown>;
