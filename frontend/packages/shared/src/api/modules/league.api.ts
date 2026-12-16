import type { AxiosInstance } from 'axios';
import type { ApiResponse, GenericRecord, PageResponse } from '../../types/common';
import { unwrap } from '../http';

export function createLeagueApi(http: AxiosInstance) {
  return {
    // LeagueController (10)
    listLeagues: (params?: { organizationId?: string; sportId?: string; status?: string; countryCode?: string; page?: number; size?: number }) =>
      unwrap(http.get<ApiResponse<PageResponse<GenericRecord>>>('/api/v1/leagues', { params })),
    createLeague: (body: { organizationId: string; sportId: string; name: string; slug: string; description?: string; countryCode?: string }, idempotencyKey?: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/leagues', body, idempotencyKey ? { headers: { 'Idempotency-Key': idempotencyKey } } : undefined)),
    getLeague: (leagueId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/leagues/${leagueId}`)),
    updateLeague: (leagueId: string, body: GenericRecord) =>
      unwrap(http.put<ApiResponse<GenericRecord>>(`/api/v1/leagues/${leagueId}`, body)),
    updateLeagueStatus: (leagueId: string, status: string) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/leagues/${leagueId}/status`, { status })),
    archiveLeague: (leagueId: string) =>
      unwrap(http.delete<ApiResponse<void>>(`/api/v1/leagues/${leagueId}`)),
    getLeagueStatistics: (leagueId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/leagues/${leagueId}/statistics`)),
    listLeagueMembers: (leagueId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/leagues/${leagueId}/members`)),
    addLeagueMember: (leagueId: string, body: { userId: string; memberType?: string }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/leagues/${leagueId}/members`, body)),
    removeLeagueMember: (leagueId: string, userId: string) =>
      unwrap(http.delete<ApiResponse<void>>(`/api/v1/leagues/${leagueId}/members/${userId}`)),

    // SeasonController (6)
    listSeasons: (leagueId: string, params?: { page?: number; size?: number }) =>
      unwrap(http.get<ApiResponse<PageResponse<GenericRecord>>>(`/api/v1/leagues/${leagueId}/seasons`, { params })),
    createSeason: (leagueId: string, body: { name: string; startDate: string; endDate: string }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/leagues/${leagueId}/seasons`, body)),
    getSeason: (leagueId: string, seasonId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/leagues/${leagueId}/seasons/${seasonId}`)),
    updateSeason: (leagueId: string, seasonId: string, body: GenericRecord) =>
      unwrap(http.put<ApiResponse<GenericRecord>>(`/api/v1/leagues/${leagueId}/seasons/${seasonId}`, body)),
    updateSeasonStatus: (leagueId: string, seasonId: string, status: string) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/leagues/${leagueId}/seasons/${seasonId}/status`, { status })),
    cancelSeason: (leagueId: string, seasonId: string) =>
      unwrap(http.delete<ApiResponse<void>>(`/api/v1/leagues/${leagueId}/seasons/${seasonId}`)),

    // LeagueAnnouncementController (6)
    listAnnouncements: (leagueId: string, params?: { page?: number; size?: number }) =>
      unwrap(http.get<ApiResponse<PageResponse<GenericRecord>>>(`/api/v1/leagues/${leagueId}/announcements`, { params })),
    getAnnouncement: (leagueId: string, announcementId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/leagues/${leagueId}/announcements/${announcementId}`)),
    createAnnouncement: (leagueId: string, body: { seasonId?: string; title: string; body: string; priority?: string; expiresAt?: string }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/leagues/${leagueId}/announcements`, body)),
    updateAnnouncement: (leagueId: string, announcementId: string, body: GenericRecord) =>
      unwrap(http.put<ApiResponse<GenericRecord>>(`/api/v1/leagues/${leagueId}/announcements/${announcementId}`, body)),
    publishAnnouncement: (leagueId: string, announcementId: string) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/leagues/${leagueId}/announcements/${announcementId}/publish`)),
    deleteAnnouncement: (leagueId: string, announcementId: string) =>
      unwrap(http.delete<ApiResponse<void>>(`/api/v1/leagues/${leagueId}/announcements/${announcementId}`)),

    // TransferWindowController (6)
    listTransferWindows: (leagueId: string, params?: { page?: number; size?: number }) =>
      unwrap(http.get<ApiResponse<PageResponse<GenericRecord>>>(`/api/v1/leagues/${leagueId}/transfer-windows`, { params })),
    getTransferWindow: (leagueId: string, windowId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/leagues/${leagueId}/transfer-windows/${windowId}`)),
    createTransferWindow: (leagueId: string, body: { seasonId?: string; name: string; windowType: string; opensAt: string; closesAt: string }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/leagues/${leagueId}/transfer-windows`, body)),
    updateTransferWindow: (leagueId: string, windowId: string, body: GenericRecord) =>
      unwrap(http.put<ApiResponse<GenericRecord>>(`/api/v1/leagues/${leagueId}/transfer-windows/${windowId}`, body)),
    activateTransferWindow: (leagueId: string, windowId: string) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/leagues/${leagueId}/transfer-windows/${windowId}/activate`)),
    deactivateTransferWindow: (leagueId: string, windowId: string) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/leagues/${leagueId}/transfer-windows/${windowId}/deactivate`)),
  };
}
