import type { AxiosInstance } from 'axios';
import type { ApiResponse, GenericRecord, PageResponse } from '../../types/common';
import { unwrap } from '../http';

export function createDisciplineNotificationAnalyticsApi(http: AxiosInstance) {
  return {
    // DisciplinaryController (16)
    listDisciplinaryCases: (params?: { status?: string; subjectType?: string; subjectId?: string; competitionId?: string; page?: number; size?: number }) =>
      unwrap(http.get<ApiResponse<PageResponse<GenericRecord>>>('/api/v1/discipline/cases', { params })),
    createDisciplinaryCase: (body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/discipline/cases', body)),
    getDisciplinaryCase: (caseId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/discipline/cases/${caseId}`)),
    updateDisciplinaryCase: (caseId: string, body: GenericRecord) =>
      unwrap(http.put<ApiResponse<GenericRecord>>(`/api/v1/discipline/cases/${caseId}`, body)),
    updateDisciplinaryCaseStatus: (caseId: string, status: string) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/discipline/cases/${caseId}/status`, { status })),
    assignDisciplinaryCase: (caseId: string, assignedTo: string) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/discipline/cases/${caseId}/assign`, { assignedTo })),
    listDisciplinaryActions: (caseId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/discipline/cases/${caseId}/actions`)),
    createDisciplinaryAction: (caseId: string, body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/discipline/cases/${caseId}/actions`, body)),
    updateDisciplinaryAction: (actionId: string, body: GenericRecord) =>
      unwrap(http.put<ApiResponse<GenericRecord>>(`/api/v1/discipline/actions/${actionId}`, body)),
    deleteDisciplinaryAction: (actionId: string) =>
      unwrap(http.delete<ApiResponse<void>>(`/api/v1/discipline/actions/${actionId}`)),
    listSuspensionsForAction: (actionId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/discipline/actions/${actionId}/suspensions`)),
    serveSuspension: (actionId: string, body: { matchId: string; notes?: string }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/discipline/actions/${actionId}/suspensions/serve`, body)),
    getAthleteActiveSuspensions: (athleteId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/discipline/athletes/${athleteId}/active-suspensions`)),
    listCaseAppeals: (caseId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/discipline/cases/${caseId}/appeals`)),
    createAppeal: (caseId: string, body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/discipline/cases/${caseId}/appeals`, body)),
    decideAppeal: (appealId: string, body: { decision: string; decisionNotes?: string }) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/discipline/appeals/${appealId}/decision`, body)),

    // RefereeReportController (4)
    listMatchRefereeReports: (matchId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/matches/${matchId}/referee-reports`)),
    submitRefereeReport: (matchId: string, body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/matches/${matchId}/referee-reports`, body)),
    getRefereeReport: (reportId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/referee-reports/${reportId}`)),
    createCaseFromRefereeReport: (reportId: string, body?: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/referee-reports/${reportId}/create-case`, body ?? {})),

    // NotificationController (8)
    listNotifications: (params?: { unread?: boolean; type?: string; page?: number; size?: number }) =>
      unwrap(http.get<ApiResponse<PageResponse<GenericRecord>>>('/api/v1/notifications', { params })),
    countUnreadNotifications: () =>
      unwrap(http.get<ApiResponse<{ unreadCount: number }>>('/api/v1/notifications/count-unread')),
    markAllNotificationsRead: () =>
      unwrap(http.post<ApiResponse<{ updated: number }>>('/api/v1/notifications/read-all', {})),
    getNotification: (notificationId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/notifications/${notificationId}`)),
    markNotificationRead: (notificationId: string) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/notifications/${notificationId}/read`)),
    deleteNotification: (notificationId: string) =>
      unwrap(http.delete<ApiResponse<void>>(`/api/v1/notifications/${notificationId}`)),
    getNotificationDelivery: (notificationId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/notifications/${notificationId}/delivery`)),
    resendNotification: (notificationId: string) =>
      unwrap(http.post<ApiResponse<GenericRecord[]>>(`/api/v1/notifications/${notificationId}/resend`, {})),

    // AdminNotificationController (2)
    broadcastNotification: (body: { userIds?: string[]; roleCode?: string; organizationId?: string; notificationType: string; title: string; message: string; channels?: string[] }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/admin/notifications/broadcast', body)),
    listPendingDeliveries: (params?: { page?: number; size?: number }) =>
      unwrap(http.get<ApiResponse<PageResponse<GenericRecord>>>('/api/v1/admin/notifications/delivery/pending', { params })),

    // SchedulerController (16)
    getSchedulerSummary: (organizationId?: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>('/api/v1/admin/scheduler/summary', { params: organizationId ? { organizationId } : undefined })),
    listScheduledJobs: (params?: { jobType?: string; status?: string; organizationId?: string; page?: number; size?: number }) =>
      unwrap(http.get<ApiResponse<GenericRecord>>('/api/v1/admin/scheduler/jobs', { params })),
    getScheduledJob: (jobId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/admin/scheduler/jobs/${jobId}`)),
    retryScheduledJob: (jobId: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/admin/scheduler/jobs/${jobId}/retry`, {})),
    cancelScheduledJob: (jobId: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/admin/scheduler/jobs/${jobId}/cancel`, {})),
    getSchedulerChannels: () =>
      unwrap(http.get<ApiResponse<GenericRecord>>('/api/v1/admin/scheduler/channels')),
    listReminderRules: (params?: { eventType?: string; organizationId?: string }) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/admin/scheduler/rules', { params })),
    createReminderRule: (body: { organizationId?: string; eventType: string; offsetMinutes: number; reminderLabel?: string; enabled?: boolean }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/admin/scheduler/rules', body)),
    updateReminderRule: (ruleId: string, body: { offsetMinutes?: number; reminderLabel?: string; enabled?: boolean }) =>
      unwrap(http.put<ApiResponse<GenericRecord>>(`/api/v1/admin/scheduler/rules/${ruleId}`, body)),
    deleteReminderRule: (ruleId: string) =>
      unwrap(http.delete<ApiResponse<void>>(`/api/v1/admin/scheduler/rules/${ruleId}`)),
    listNotificationTemplates: () =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/admin/scheduler/templates')),
    updateNotificationTemplate: (templateId: string, body: { titleTemplate?: string; bodyTemplate?: string; deepLinkTemplate?: string; active?: boolean }) =>
      unwrap(http.put<ApiResponse<GenericRecord>>(`/api/v1/admin/scheduler/templates/${templateId}`, body)),
    getMyUpcomingSchedule: () =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/scheduler/my-schedule')),
    getMyUpcomingReminders: () =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/scheduler/my-reminders')),
    getNotificationPreferences: () =>
      unwrap(http.get<ApiResponse<GenericRecord>>('/api/v1/notifications/preferences')),
    updateNotificationPreferences: (body: {
      timezone?: string;
      locale?: string;
      notificationEmail?: boolean;
      notificationInApp?: boolean;
      notificationPush?: boolean;
      notificationSms?: boolean;
      quietHoursStart?: string;
      quietHoursEnd?: string;
    }) => unwrap(http.put<ApiResponse<GenericRecord>>('/api/v1/notifications/preferences', body)),

    // AnalyticsController (12)
    getAnalyticsDashboard: (params?: { organizationId?: string; from?: string; to?: string }) =>
      unwrap(http.get<ApiResponse<GenericRecord>>('/api/v1/analytics/dashboard', { params })),
    getLeagueAnalyticsOverview: (leagueId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/analytics/leagues/${leagueId}/overview`)),
    getCompetitionAnalyticsOverview: (competitionId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/analytics/competitions/${competitionId}/overview`)),
    getClubPerformanceAnalytics: (clubId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/analytics/clubs/${clubId}/performance`)),
    getAthletePerformanceAnalytics: (athleteId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/analytics/athletes/${athleteId}/performance`)),
    getTopAthletesAnalytics: (params?: { competitionId?: string; limit?: number }) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/analytics/athletes/top', { params })),
    getTopTeamsAnalytics: (params?: { competitionId?: string; limit?: number }) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/analytics/teams/top', { params })),
    getMatchesSummaryAnalytics: (params?: { organizationId?: string; competitionId?: string; from?: string; to?: string }) =>
      unwrap(http.get<ApiResponse<GenericRecord>>('/api/v1/analytics/matches/summary', { params })),
    getTransfersSummaryAnalytics: (params?: { organizationId?: string; from?: string; to?: string }) =>
      unwrap(http.get<ApiResponse<GenericRecord>>('/api/v1/analytics/transfers/summary', { params })),
    getRegistrationsSummaryAnalytics: (params?: { organizationId?: string; seasonId?: string }) =>
      unwrap(http.get<ApiResponse<GenericRecord>>('/api/v1/analytics/registrations/summary', { params })),
    getDisciplineSummaryAnalytics: (params?: { organizationId?: string; competitionId?: string }) =>
      unwrap(http.get<ApiResponse<GenericRecord>>('/api/v1/analytics/discipline/summary', { params })),
    refreshAnalyticsSnapshots: (idempotencyKey?: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/analytics/snapshots/refresh', {}, idempotencyKey ? { headers: { 'Idempotency-Key': idempotencyKey } } : undefined)),
  };
}
