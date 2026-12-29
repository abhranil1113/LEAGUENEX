import type { AxiosInstance } from 'axios';
import { unwrap } from '../http';

export function createOfficiatingComplianceApi(http: AxiosInstance) {
  return {
    recommendReferees: (leagueId: string, matchId: string) =>
      unwrap<Array<Record<string, unknown>>>(
        http.get(`/api/v1/leagues/${leagueId}/officiating-compliance/matches/${matchId}/recommendations`)
      ),
    declareConflict: (leagueId: string, body: { clubId?: string; conflictType?: string; description: string; severity?: string }) =>
      unwrap<Record<string, unknown>>(http.post(`/api/v1/leagues/${leagueId}/officiating-compliance/conflicts`, body)),
    listConflicts: (leagueId: string) =>
      unwrap<Array<Record<string, unknown>>>(http.get(`/api/v1/leagues/${leagueId}/officiating-compliance/conflicts`)),
    reviewConflict: (leagueId: string, conflictId: string, body: { status: 'APPROVED' | 'REJECTED'; remarks?: string }) =>
      unwrap<Record<string, unknown>>(
        http.patch(`/api/v1/leagues/${leagueId}/officiating-compliance/conflicts/${conflictId}/review`, body)
      ),
    setAppealRule: (leagueId: string, competitionId: string, appealWindowDays: number, reminderHoursBefore = 24) =>
      unwrap<Record<string, unknown>>(
        http.put(
          `/api/v1/leagues/${leagueId}/officiating-compliance/competitions/${competitionId}/appeal-rule?appealWindowDays=${appealWindowDays}&reminderHoursBefore=${reminderHoursBefore}`
        )
      ),
  };
}
