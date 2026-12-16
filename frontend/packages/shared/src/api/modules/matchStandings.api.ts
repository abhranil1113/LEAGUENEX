import type { AxiosInstance } from 'axios';
import type { ApiResponse, GenericRecord, PageResponse } from '../../types/common';
import { unwrap } from '../http';

export function createMatchStandingsApi(http: AxiosInstance) {
  return {
    // MatchController (31)
    listMatches: (params?: { competitionId?: string; status?: string; page?: number; size?: number }) =>
      unwrap(http.get<ApiResponse<PageResponse<GenericRecord>>>('/api/v1/matches', { params })),
    createMatch: (fixtureId: string, idempotencyKey?: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/matches', { fixtureId }, idempotencyKey ? { headers: { 'Idempotency-Key': idempotencyKey } } : undefined)),
    getMatch: (matchId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/matches/${matchId}`)),
    startMatch: (matchId: string) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/matches/${matchId}/start`)),
    halftimeMatch: (matchId: string) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/matches/${matchId}/halftime`)),
    resumeMatch: (matchId: string) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/matches/${matchId}/resume`)),
    suspendMatch: (matchId: string, reason: string) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/matches/${matchId}/suspend`, { reason })),
    completeMatch: (matchId: string, idempotencyKey?: string) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/matches/${matchId}/complete`, {}, idempotencyKey ? { headers: { 'Idempotency-Key': idempotencyKey } } : undefined)),
    abandonMatch: (matchId: string, reason: string) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/matches/${matchId}/abandon`, { reason })),
    voidMatch: (matchId: string, reason: string) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/matches/${matchId}/void`, { reason })),
    listMatchOfficials: (matchId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/matches/${matchId}/officials`)),
    addMatchOfficial: (matchId: string, body: { officialUserId: string; officialRole: string }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/matches/${matchId}/officials`, body)),
    removeMatchOfficial: (matchId: string, officialId: string) =>
      unwrap(http.delete<ApiResponse<void>>(`/api/v1/matches/${matchId}/officials/${officialId}`)),
    listMatchLineups: (matchId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/matches/${matchId}/lineups`)),
    replaceMatchLineups: (matchId: string, body: GenericRecord) =>
      unwrap(http.put<ApiResponse<GenericRecord[]>>(`/api/v1/matches/${matchId}/lineups`, body)),
    updateMatchLineupEntry: (matchId: string, lineupId: string, body: GenericRecord) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/matches/${matchId}/lineups/${lineupId}`, body)),
    listMatchEvents: (matchId: string, params?: { sinceSequence?: number }) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/matches/${matchId}/events`, { params })),
    recordMatchEvent: (matchId: string, body: GenericRecord, idempotencyKey?: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/matches/${matchId}/events`, body, idempotencyKey ? { headers: { 'Idempotency-Key': idempotencyKey } } : undefined)),
    reverseMatchEvent: (matchId: string, eventId: string, reason: string, idempotencyKey?: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/matches/${matchId}/events/${eventId}/reverse`, { reason }, idempotencyKey ? { headers: { 'Idempotency-Key': idempotencyKey } } : undefined)),
    streamMatchEvents: (matchId: string, sinceSequence?: number) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/matches/${matchId}/events/stream`, { params: sinceSequence !== undefined ? { sinceSequence } : undefined })),
    getMatchResult: (matchId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/matches/${matchId}/result`)),
    submitMatchResult: (matchId: string, body: GenericRecord, idempotencyKey?: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/matches/${matchId}/result`, body, idempotencyKey ? { headers: { 'Idempotency-Key': idempotencyKey } } : undefined)),
    updateMatchResult: (matchId: string, body: GenericRecord, idempotencyKey?: string) =>
      unwrap(http.put<ApiResponse<GenericRecord>>(`/api/v1/matches/${matchId}/result`, body, idempotencyKey ? { headers: { 'Idempotency-Key': idempotencyKey } } : undefined)),
    verifyMatchResult: (matchId: string, idempotencyKey?: string) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/matches/${matchId}/result/verify`, {}, idempotencyKey ? { headers: { 'Idempotency-Key': idempotencyKey } } : undefined)),
    unverifyMatchResult: (matchId: string) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/matches/${matchId}/result/unverify`)),
    getMatchReconciliation: (matchId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/matches/${matchId}/result/reconciliation`)),
    reconcileMatchResult: (matchId: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/matches/${matchId}/result/reconcile`, {})),
    getMatchStatistics: (matchId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/matches/${matchId}/statistics`)),
    replaceMatchStatistics: (matchId: string, body: GenericRecord) =>
      unwrap(http.put<ApiResponse<GenericRecord[]>>(`/api/v1/matches/${matchId}/statistics`, body)),
    getMatchAthleteStatistics: (matchId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/matches/${matchId}/athlete-statistics`)),
    replaceMatchAthleteStatistics: (matchId: string, body: GenericRecord) =>
      unwrap(http.put<ApiResponse<GenericRecord[]>>(`/api/v1/matches/${matchId}/athlete-statistics`, body)),

    // StandingsController (4)
    listStandings: (params?: { competitionId?: string; stageId?: string; groupId?: string }) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/standings', { params })),
    getCompetitionStandings: (competitionId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/standings/${competitionId}`)),
    recalculateStandings: (competitionId: string, idempotencyKey?: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/standings/${competitionId}/recalculate`, {}, idempotencyKey ? { headers: { 'Idempotency-Key': idempotencyKey } } : undefined)),
    getStandingsHistory: (competitionId: string, asOf?: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/standings/${competitionId}/history`, { params: asOf ? { asOf } : undefined })),

    // RankingsController (4)
    listAthleteRankings: (params?: { competitionId?: string; rankingType?: string; page?: number; size?: number }) =>
      unwrap(http.get<ApiResponse<PageResponse<GenericRecord>>>('/api/v1/rankings/athletes', { params })),
    getAthleteRankingsByCompetition: (competitionId: string, rankingType: string, params?: { page?: number; size?: number }) =>
      unwrap(http.get<ApiResponse<PageResponse<GenericRecord>>>(`/api/v1/rankings/athletes/${competitionId}/${rankingType}`, { params })),
    listTeamRankings: (params?: { competitionId?: string; rankingType?: string; page?: number; size?: number }) =>
      unwrap(http.get<ApiResponse<PageResponse<GenericRecord>>>('/api/v1/rankings/teams', { params })),
    getTeamRankingsByCompetition: (competitionId: string, rankingType: string, params?: { page?: number; size?: number }) =>
      unwrap(http.get<ApiResponse<PageResponse<GenericRecord>>>(`/api/v1/rankings/teams/${competitionId}/${rankingType}`, { params })),
  };
}
