import type { AxiosInstance } from 'axios';
import type { ApiResponse, GenericRecord } from '../../types/common';
import { unwrap } from '../http';

export function createCommunicationLiveApi(http: AxiosInstance) {
  return {
    // Athlete Provisioning, QR & Banning (9)
    provisionAthleteAccount: (body: { clubId: string; athleteId: string; email: string; temporaryPassword: string }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/athletes/provision-account', body)),
    completeFirstLoginPasswordReset: (newPassword: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/athletes/me/complete-password-reset', { newPassword })),
    completeAthleteProfile: (athleteId: string, body: GenericRecord) =>
      unwrap(http.put<ApiResponse<GenericRecord>>(`/api/v1/athletes/${athleteId}/complete-profile`, body)),
    generateAthleteQr: (athleteId: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/athletes/${athleteId}/qr/generate`, {})),
    verifyAthleteQrPublic: (qrToken: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/athletes/qr/verify/${qrToken}`)),
    scanAthleteQr: (qrToken: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/athletes/qr/scan/${qrToken}`)),
    revokeAthleteQr: (athleteId: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/athletes/${athleteId}/qr/revoke`, {})),
    banAthlete: (athleteId: string, body: { clubId?: string; banScope?: string; reason: string }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/athletes/${athleteId}/ban`, body)),
    getAthleteDisciplineSummary: (athleteId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/athletes/${athleteId}/discipline-summary`)),

    // Universal Live Scorecard (4)
    startLiveScorecard: (matchId: string, body?: { sportCode?: string; periodLabel?: string }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/live-scorecard/matches/${matchId}/start`, body ?? {})),
    updateLiveScorecard: (matchId: string, body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/live-scorecard/matches/${matchId}/score`, body)),
    listPublicLiveScorecards: (status?: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/public/live-scorecard/matches', { params: status ? { status } : undefined })),
    getPublicLiveScorecard: (matchId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/public/live-scorecard/matches/${matchId}`)),

    // Coach Announcements & Private Group Chat (10)
    createCoachAnnouncement: (body: { teamId: string; title: string; message: string; category?: string; priority?: string; athleteIds?: string[] }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/coach/announcements', body)),
    listCoachAnnouncements: (teamId?: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/coach/announcements', { params: teamId ? { teamId } : undefined })),
    createChatGroup: (body: { teamId?: string; clubId?: string; name: string; description?: string; retentionDays?: number | null }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/chat/groups', body)),
    listMyChatGroups: () =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/chat/groups')),
    addChatGroupMember: (groupId: string, userId: string, role?: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/chat/groups/${groupId}/members`, { userId, role })),
    removeChatGroupMember: (groupId: string, userId: string) =>
      unwrap(http.delete<ApiResponse<void>>(`/api/v1/chat/groups/${groupId}/members/${userId}`)),
    updateChatRetention: (groupId: string, retentionDays: number | null) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/chat/groups/${groupId}/retention`, { retentionDays })),
    sendChatMessage: (groupId: string, content: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/chat/groups/${groupId}/messages`, { content })),
    listChatMessages: (groupId: string, page = 0, size = 30) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/chat/groups/${groupId}/messages`, { params: { page, size } })),
    deleteChatMessage: (messageId: string) =>
      unwrap(http.delete<ApiResponse<void>>(`/api/v1/chat/messages/${messageId}`)),
  };
}
