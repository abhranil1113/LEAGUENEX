import type { AxiosInstance } from 'axios';
import { unwrap } from '../http';

export function createSquadRosterApi(http: AxiosInstance) {
  return {
    setSquadRule: (competitionId: string, minSquadSize: number, maxSquadSize: number) =>
      unwrap<Record<string, unknown>>(
        http.put(`/api/v1/squad-roster/competitions/${competitionId}/rules?minSquadSize=${minSquadSize}&maxSquadSize=${maxSquadSize}`)
      ),
    validateTeamSquad: (teamId: string, competitionId: string) =>
      unwrap<Record<string, unknown>>(
        http.get(`/api/v1/squad-roster/teams/${teamId}/validate?competitionId=${encodeURIComponent(competitionId)}`)
      ),
    getExpiringContracts: (clubId: string, daysAhead = 30) =>
      unwrap<Array<Record<string, unknown>>>(
        http.get(`/api/v1/squad-roster/clubs/${clubId}/expiring-contracts?daysAhead=${daysAhead}`)
      ),
    submitRosterChange: (teamId: string, body: { athleteId: string; changeType: 'ADD' | 'REMOVE' | 'POSITION_CHANGE'; reason: string }) =>
      unwrap<Record<string, unknown>>(http.post(`/api/v1/squad-roster/teams/${teamId}/changes`, body)),
    listRosterChanges: (teamId: string) =>
      unwrap<Array<Record<string, unknown>>>(http.get(`/api/v1/squad-roster/teams/${teamId}/changes`)),
    reviewRosterChange: (requestId: string, decision: 'APPROVED' | 'REJECTED') =>
      unwrap<Record<string, unknown>>(http.patch(`/api/v1/squad-roster/changes/${requestId}/review?decision=${decision}`)),
  };
}
