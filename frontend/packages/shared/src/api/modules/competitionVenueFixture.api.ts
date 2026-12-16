import type { AxiosInstance } from 'axios';
import type { ApiResponse, GenericRecord, PageResponse } from '../../types/common';
import { unwrap } from '../http';

export function createCompetitionVenueFixtureApi(http: AxiosInstance) {
  return {
    // CompetitionFormatController (5)
    listCompetitionFormats: (params?: { sportId?: string; formatType?: string; active?: boolean; page?: number; size?: number }) =>
      unwrap(http.get<ApiResponse<PageResponse<GenericRecord>>>('/api/v1/competition-formats', { params })),
    createCompetitionFormat: (body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/competition-formats', body)),
    getCompetitionFormat: (formatId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/competition-formats/${formatId}`)),
    updateCompetitionFormat: (formatId: string, body: GenericRecord) =>
      unwrap(http.put<ApiResponse<GenericRecord>>(`/api/v1/competition-formats/${formatId}`, body)),
    deactivateCompetitionFormat: (formatId: string) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/competition-formats/${formatId}/deactivate`)),

    // CompetitionController (22)
    listCompetitions: (params?: { leagueId?: string; seasonId?: string; status?: string; page?: number; size?: number }) =>
      unwrap(http.get<ApiResponse<PageResponse<GenericRecord>>>('/api/v1/competitions', { params })),
    createCompetition: (body: GenericRecord, idempotencyKey?: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/competitions', body, idempotencyKey ? { headers: { 'Idempotency-Key': idempotencyKey } } : undefined)),
    getCompetition: (competitionId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/competitions/${competitionId}`)),
    updateCompetition: (competitionId: string, body: GenericRecord) =>
      unwrap(http.put<ApiResponse<GenericRecord>>(`/api/v1/competitions/${competitionId}`, body)),
    updateCompetitionStatus: (competitionId: string, status: string) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/competitions/${competitionId}/status`, { status })),
    deleteCompetition: (competitionId: string) =>
      unwrap(http.delete<ApiResponse<void>>(`/api/v1/competitions/${competitionId}`)),
    listStages: (competitionId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/competitions/${competitionId}/stages`)),
    createStage: (competitionId: string, body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/competitions/${competitionId}/stages`, body)),
    updateStage: (competitionId: string, stageId: string, body: GenericRecord) =>
      unwrap(http.put<ApiResponse<GenericRecord>>(`/api/v1/competitions/${competitionId}/stages/${stageId}`, body)),
    updateStageStatus: (competitionId: string, stageId: string, status: string) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/competitions/${competitionId}/stages/${stageId}/status`, { status })),
    deleteStage: (competitionId: string, stageId: string) =>
      unwrap(http.delete<ApiResponse<void>>(`/api/v1/competitions/${competitionId}/stages/${stageId}`)),
    listGroups: (competitionId: string, stageId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/competitions/${competitionId}/stages/${stageId}/groups`)),
    createGroup: (competitionId: string, stageId: string, body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/competitions/${competitionId}/stages/${stageId}/groups`, body)),
    updateGroup: (competitionId: string, stageId: string, groupId: string, body: GenericRecord) =>
      unwrap(http.put<ApiResponse<GenericRecord>>(`/api/v1/competitions/${competitionId}/stages/${stageId}/groups/${groupId}`, body)),
    deleteGroup: (competitionId: string, stageId: string, groupId: string) =>
      unwrap(http.delete<ApiResponse<void>>(`/api/v1/competitions/${competitionId}/stages/${stageId}/groups/${groupId}`)),
    listCompetitionTeams: (competitionId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/competitions/${competitionId}/teams`)),
    enrollCompetitionTeam: (competitionId: string, body: { teamId: string; groupId?: string; seedNumber?: number }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/competitions/${competitionId}/teams`, body)),
    approveCompetitionTeam: (competitionId: string, teamId: string) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/competitions/${competitionId}/teams/${teamId}/approve`)),
    rejectCompetitionTeam: (competitionId: string, teamId: string, reason?: string) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/competitions/${competitionId}/teams/${teamId}/reject`, reason ? { reason } : {})),
    seedCompetitionTeam: (competitionId: string, teamId: string, seedNumber: number) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/competitions/${competitionId}/teams/${teamId}/seed`, { seedNumber })),
    assignCompetitionTeamGroup: (competitionId: string, teamId: string, groupId: string) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/competitions/${competitionId}/teams/${teamId}/group`, { groupId })),
    withdrawCompetitionTeam: (competitionId: string, teamId: string) =>
      unwrap(http.delete<ApiResponse<void>>(`/api/v1/competitions/${competitionId}/teams/${teamId}`)),

    // VenueController (10)
    listVenues: (params?: { organizationId?: string; status?: string; countryCode?: string; page?: number; size?: number }) =>
      unwrap(http.get<ApiResponse<PageResponse<GenericRecord>>>('/api/v1/venues', { params })),
    createVenue: (body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/venues', body)),
    getVenue: (venueId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/venues/${venueId}`)),
    updateVenue: (venueId: string, body: GenericRecord) =>
      unwrap(http.put<ApiResponse<GenericRecord>>(`/api/v1/venues/${venueId}`, body)),
    updateVenueStatus: (venueId: string, status: string) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/venues/${venueId}/status`, { status })),
    listVenueAvailability: (venueId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/venues/${venueId}/availability`)),
    createVenueAvailability: (venueId: string, body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/venues/${venueId}/availability`, body)),
    updateVenueAvailability: (venueId: string, availabilityId: string, body: GenericRecord) =>
      unwrap(http.put<ApiResponse<GenericRecord>>(`/api/v1/venues/${venueId}/availability/${availabilityId}`, body)),
    deleteVenueAvailability: (venueId: string, availabilityId: string) =>
      unwrap(http.delete<ApiResponse<void>>(`/api/v1/venues/${venueId}/availability/${availabilityId}`)),
    getVenueSchedule: (venueId: string, params?: { from?: string; to?: string }) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/venues/${venueId}/schedule`, { params })),

    // FixtureController (15)
    listFixtures: (params?: { competitionId?: string; teamId?: string; venueId?: string; status?: string; page?: number; size?: number }) =>
      unwrap(http.get<ApiResponse<PageResponse<GenericRecord>>>('/api/v1/fixtures', { params })),
    createFixture: (body: GenericRecord, idempotencyKey?: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/fixtures', body, idempotencyKey ? { headers: { 'Idempotency-Key': idempotencyKey } } : undefined)),
    generateFixtures: (body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord[]>>('/api/v1/fixtures/generate', body)),
    getFixture: (fixtureId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/fixtures/${fixtureId}`)),
    updateFixture: (fixtureId: string, body: GenericRecord) =>
      unwrap(http.put<ApiResponse<GenericRecord>>(`/api/v1/fixtures/${fixtureId}`, body)),
    scheduleFixture: (fixtureId: string, body: GenericRecord) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/fixtures/${fixtureId}/schedule`, body)),
    confirmFixture: (fixtureId: string) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/fixtures/${fixtureId}/confirm`)),
    postponeFixture: (fixtureId: string, reason?: string) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/fixtures/${fixtureId}/postpone`, reason ? { reason } : {})),
    cancelFixture: (fixtureId: string, reason?: string) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/fixtures/${fixtureId}/cancel`, reason ? { reason } : {})),
    rescheduleFixture: (fixtureId: string, body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/fixtures/${fixtureId}/reschedule`, body)),
    listFixtureOfficials: (fixtureId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/fixtures/${fixtureId}/officials`)),
    assignFixtureOfficial: (fixtureId: string, body: { officialUserId: string; officialRole: string }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/fixtures/${fixtureId}/officials`, body)),
    updateFixtureOfficialStatus: (fixtureId: string, assignmentId: string, assignmentStatus: string) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/fixtures/${fixtureId}/officials/${assignmentId}`, { assignmentStatus })),
    removeFixtureOfficial: (fixtureId: string, assignmentId: string) =>
      unwrap(http.delete<ApiResponse<void>>(`/api/v1/fixtures/${fixtureId}/officials/${assignmentId}`)),
    checkFixtureConflicts: (body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/fixtures/check-conflicts', body)),
  };
}
