import type { AxiosInstance } from 'axios';
import type { ApiResponse, GenericRecord, PageResponse } from '../../types/common';
import { unwrap } from '../http';

export function createOrganizationSportApi(http: AxiosInstance) {
  return {
    // OrganizationController (9)
    listOrganizations: (params?: { page?: number; size?: number }) =>
      unwrap(http.get<ApiResponse<PageResponse<GenericRecord>>>('/api/v1/organizations', { params })),
    createOrganization: (body: { name: string; slug: string; organizationType?: string; countryCode?: string; timezone?: string }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/organizations', body)),
    getOrganization: (orgId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/organizations/${orgId}`)),
    updateOrganization: (orgId: string, body: GenericRecord) =>
      unwrap(http.put<ApiResponse<GenericRecord>>(`/api/v1/organizations/${orgId}`, body)),
    updateOrganizationStatus: (orgId: string, status: string) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/organizations/${orgId}/status`, { status })),
    listOrganizationMembers: (orgId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/organizations/${orgId}/members`)),
    addOrganizationMember: (orgId: string, body: { userId: string; membershipStatus?: string }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/organizations/${orgId}/members`, body)),
    updateOrganizationMember: (orgId: string, userId: string, membershipStatus: string) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/organizations/${orgId}/members/${userId}`, { membershipStatus })),
    removeOrganizationMember: (orgId: string, userId: string) =>
      unwrap(http.delete<ApiResponse<void>>(`/api/v1/organizations/${orgId}/members/${userId}`)),

    // SportController (10)
    listSports: () =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/sports')),
    createSport: (body: { code: string; name: string; description?: string }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/sports', body)),
    getSport: (sportCode: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/sports/${sportCode}`)),
    updateSport: (sportCode: string, body: { name?: string; description?: string; active?: boolean }) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/sports/${sportCode}`, body)),
    listRulesets: (sportCode: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/sports/${sportCode}/rulesets`)),
    getRuleset: (sportCode: string, rulesetId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/sports/${sportCode}/rulesets/${rulesetId}`)),
    createRuleset: (sportCode: string, body: { version: string; name: string; rulesConfig: string; effectiveFrom?: string; effectiveTo?: string }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/sports/${sportCode}/rulesets`, body)),
    updateRuleset: (sportCode: string, rulesetId: string, body: GenericRecord) =>
      unwrap(http.put<ApiResponse<GenericRecord>>(`/api/v1/sports/${sportCode}/rulesets/${rulesetId}`, body)),
    activateRuleset: (sportCode: string, rulesetId: string) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/sports/${sportCode}/rulesets/${rulesetId}/activate`)),
    listSportPositions: (sportCode: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/sports/${sportCode}/positions`)),
  };
}
