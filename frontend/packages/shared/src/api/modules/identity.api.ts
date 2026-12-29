import type { AxiosInstance } from 'axios';
import type { ApiResponse, GenericRecord, PageResponse } from '../../types/common';
import { unwrap } from '../http';

export interface RoleAssignmentRequest {
  roleCode: string;
  organizationId?: string;
  leagueId?: string;
  clubId?: string;
  teamId?: string;
  expiresAt?: string;
}

export function createIdentityApi(http: AxiosInstance) {
  return {
    // UserController (10)
    listUsers: (params?: { status?: string; email?: string; role?: string; page?: number; size?: number }) =>
      unwrap(http.get<ApiResponse<PageResponse<GenericRecord>>>('/api/v1/users', { params })),
    getUser: (userId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/users/${userId}`)),
    updateUserStatus: (userId: string, status: string) =>
      unwrap(http.patch<ApiResponse<void>>(`/api/v1/users/${userId}/status`, { status })),
    activateUser: (userId: string) =>
      unwrap(http.patch<ApiResponse<void>>(`/api/v1/users/${userId}/activate`)),
    deactivateUser: (userId: string) =>
      unwrap(http.patch<ApiResponse<void>>(`/api/v1/users/${userId}/deactivate`)),
    softDeleteUser: (userId: string) =>
      unwrap(http.delete<ApiResponse<void>>(`/api/v1/users/${userId}`)),
    listUserRoleAssignments: (userId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/users/${userId}/role-assignments`)),
    assignUserRole: (userId: string, body: RoleAssignmentRequest) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/users/${userId}/role-assignments`, body)),
    removeUserRoleAssignment: (userId: string, assignmentId: string) =>
      unwrap(http.delete<ApiResponse<void>>(`/api/v1/users/${userId}/role-assignments/${assignmentId}`)),
    expireUserRoleAssignment: (userId: string, assignmentId: string) =>
      unwrap(http.post<ApiResponse<void>>(`/api/v1/users/${userId}/role-assignments/${assignmentId}/expire`)),

    // RolePermissionController (4)
    listRoles: () =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/roles')),
    getRolePermissions: (roleCode: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/roles/${roleCode}/permissions`)),
    replaceRolePermissions: (roleCode: string, permissionCodes: string[]) =>
      unwrap(http.put<ApiResponse<void>>(`/api/v1/roles/${roleCode}/permissions`, { permissionCodes })),
    listPermissions: () =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/permissions')),

    // LoginAttemptController (1)
    listLoginAttempts: (params?: { email?: string; ip?: string; success?: boolean; from?: string; to?: string }) =>
      unwrap(http.get<ApiResponse<PageResponse<GenericRecord>>>('/api/v1/audit/login-attempts', { params })),
  };
}
