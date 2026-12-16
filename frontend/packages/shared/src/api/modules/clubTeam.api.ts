import type { AxiosInstance } from 'axios';
import type { ApiResponse, GenericRecord, PageResponse } from '../../types/common';
import { unwrap } from '../http';

export function createClubTeamApi(http: AxiosInstance) {
  return {
    // ClubController (10)
    listClubs: (params?: { organizationId?: string; status?: string; countryCode?: string; page?: number; size?: number }) =>
      unwrap(http.get<ApiResponse<PageResponse<GenericRecord>>>('/api/v1/clubs', { params })),
    createClub: (body: { organizationId: string; name: string; slug: string; shortName?: string; foundedYear?: number; countryCode?: string }, idempotencyKey?: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/clubs', body, idempotencyKey ? { headers: { 'Idempotency-Key': idempotencyKey } } : undefined)),
    getClub: (clubId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/clubs/${clubId}`)),
    updateClub: (clubId: string, body: GenericRecord) =>
      unwrap(http.put<ApiResponse<GenericRecord>>(`/api/v1/clubs/${clubId}`, body)),
    updateClubStatus: (clubId: string, status: string) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/clubs/${clubId}/status`, { status })),
    listClubMembers: (clubId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/clubs/${clubId}/members`)),
    addClubMember: (clubId: string, body: { userId: string; membershipType?: string; status?: string }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/clubs/${clubId}/members`, body)),
    updateClubMember: (clubId: string, userId: string, body: { membershipType?: string; status?: string }) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/clubs/${clubId}/members/${userId}`, body)),
    removeClubMember: (clubId: string, userId: string) =>
      unwrap(http.delete<ApiResponse<void>>(`/api/v1/clubs/${clubId}/members/${userId}`)),
    getClubStatistics: (clubId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/clubs/${clubId}/statistics`)),

    // TeamController (11)
    listClubTeams: (clubId: string, params?: { status?: string; sportId?: string; page?: number; size?: number }) =>
      unwrap(http.get<ApiResponse<PageResponse<GenericRecord>>>(`/api/v1/clubs/${clubId}/teams`, { params })),
    createTeam: (clubId: string, body: { sportId: string; name: string; ageCategory?: string; genderCategory?: string }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/clubs/${clubId}/teams`, body)),
    getTeam: (teamId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/teams/${teamId}`)),
    updateTeam: (teamId: string, body: GenericRecord) =>
      unwrap(http.put<ApiResponse<GenericRecord>>(`/api/v1/teams/${teamId}`, body)),
    updateTeamStatus: (teamId: string, status: string) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/teams/${teamId}/status`, { status })),
    listTeamMembers: (teamId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/teams/${teamId}/members`)),
    addTeamMember: (teamId: string, body: { userId: string; membershipType?: string; status?: string }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/teams/${teamId}/members`, body)),
    updateTeamMember: (teamId: string, userId: string, body: { membershipType?: string; status?: string }) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/teams/${teamId}/members/${userId}`, body)),
    removeTeamMember: (teamId: string, userId: string) =>
      unwrap(http.delete<ApiResponse<void>>(`/api/v1/teams/${teamId}/members/${userId}`)),
    getTeamRoster: (teamId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/teams/${teamId}/roster`)),
    getTeamStatistics: (teamId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/teams/${teamId}/statistics`)),
  };
}
