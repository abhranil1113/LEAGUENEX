import type { AxiosInstance } from 'axios';
import type { ApiResponse, GenericRecord } from '../../types/common';
import { unwrap } from '../http';

export function createPerformanceApi(http: AxiosInstance) {
  return {
    createScoringPolicy: (body: { sportId: string; competitionId?: string; name: string }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/performance/policies', body)),
    listScoringPolicies: (params?: { sportId?: string; competitionId?: string }) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/performance/policies', { params })),
    getScoringPolicy: (policyId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/performance/policies/${policyId}`)),
    addScoringRule: (policyId: string, body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/performance/policies/${policyId}/rules`, body)),
    publishScoringPolicy: (policyId: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/performance/policies/${policyId}/publish`, {})),
    listScoringPolicyVersions: (policyId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/performance/policies/${policyId}/versions`)),
    getActivePolicyForCompetition: (competitionId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/performance/competitions/${competitionId}/active-policy`)),
    submitMatchPerformance: (matchId: string, body: { athleteId: string; teamId: string; metrics: GenericRecord }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/performance/matches/${matchId}/submissions`, body)),
    listMatchPerformanceSubmissions: (matchId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/performance/matches/${matchId}/submissions`)),
    verifyPerformanceSubmission: (submissionId: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/performance/submissions/${submissionId}/verify`, {})),
    rejectPerformanceSubmission: (submissionId: string, reason: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/performance/submissions/${submissionId}/reject`, { reason })),
    reopenPerformanceSubmission: (submissionId: string, reason: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/performance/submissions/${submissionId}/reopen`, { reason })),
    manualPointsAdjustment: (body: { athleteId: string; competitionId: string; points: number; reason: string }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/performance/ledger/manual-adjustment', body)),
    getAthletePointsSummary: (athleteId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/performance/athletes/${athleteId}/summary`)),
    getCompetitionAthleteLeaderboard: (competitionId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/performance/leaderboards/competitions/${competitionId}`)),
    getTopPerformanceAthletes: (params?: { sportId?: string; clubId?: string; teamId?: string }) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/performance/leaderboards/top', { params })),
    recalculateCompetitionPoints: (competitionId: string) =>
      unwrap(http.post<ApiResponse<void>>(`/api/v1/performance/competitions/${competitionId}/recalculate`, {})),
  };
}
