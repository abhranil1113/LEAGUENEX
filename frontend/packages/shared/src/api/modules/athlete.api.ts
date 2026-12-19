import type { AxiosInstance } from 'axios';
import type { ApiResponse, GenericRecord, PageResponse } from '../../types/common';
import { unwrap } from '../http';

export function createAthleteApi(http: AxiosInstance) {
  return {
    // AthleteController (27)
    createAthlete: (body: { firstName: string; lastName: string; displayName?: string; dateOfBirth?: string; gender?: string; nationality?: string; email?: string; phoneNumber?: string }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/athletes', body)),
    listAthletes: (params?: { status?: string; nationality?: string; clubId?: string; teamId?: string; q?: string; page?: number; size?: number }) =>
      unwrap(http.get<ApiResponse<PageResponse<GenericRecord>>>('/api/v1/athletes', { params })),
    getAthlete: (athleteId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/athletes/${athleteId}`)),
    updateAthlete: (athleteId: string, body: GenericRecord) =>
      unwrap(http.put<ApiResponse<GenericRecord>>(`/api/v1/athletes/${athleteId}`, body)),
    updateAthleteStatus: (athleteId: string, status: string) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/athletes/${athleteId}/status`, { status })),
    retireAthlete: (athleteId: string) =>
      unwrap(http.delete<ApiResponse<void>>(`/api/v1/athletes/${athleteId}`)),
    listSportProfiles: (athleteId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/athletes/${athleteId}/sport-profiles`)),
    createSportProfile: (athleteId: string, body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/athletes/${athleteId}/sport-profiles`, body)),
    getSportProfile: (athleteId: string, sportCode: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/athletes/${athleteId}/sport-profiles/${sportCode}`)),
    updateSportProfile: (athleteId: string, sportCode: string, body: GenericRecord) =>
      unwrap(http.put<ApiResponse<GenericRecord>>(`/api/v1/athletes/${athleteId}/sport-profiles/${sportCode}`, body)),
    deleteSportProfile: (athleteId: string, sportCode: string) =>
      unwrap(http.delete<ApiResponse<void>>(`/api/v1/athletes/${athleteId}/sport-profiles/${sportCode}`)),
    listAthleteDocuments: (athleteId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/athletes/${athleteId}/documents`)),
    addAthleteDocument: (athleteId: string, body: FormData | GenericRecord) =>
      unwrap(
        http.post<ApiResponse<GenericRecord>>(
          `/api/v1/athletes/${athleteId}/documents`,
          body,
          body instanceof FormData ? { headers: { 'Content-Type': 'multipart/form-data' } } : undefined
        )
      ),
    getAthleteDocument: (athleteId: string, documentId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/athletes/${athleteId}/documents/${documentId}`)),
    verifyAthleteDocument: (athleteId: string, documentId: string, body: { verificationStatus: string; note?: string }) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/athletes/${athleteId}/documents/${documentId}/verify`, body)),
    deleteAthleteDocument: (athleteId: string, documentId: string) =>
      unwrap(http.delete<ApiResponse<void>>(`/api/v1/athletes/${athleteId}/documents/${documentId}`)),
    getAthleteUserLink: (athleteId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/athletes/${athleteId}/user-link`)),
    linkAthleteUser: (athleteId: string, userId: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/athletes/${athleteId}/user-link`, { userId })),
    unlinkAthleteUser: (athleteId: string) =>
      unwrap(http.delete<ApiResponse<void>>(`/api/v1/athletes/${athleteId}/user-link`)),
    getAthleteRegistrations: (athleteId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/athletes/${athleteId}/registrations`)),
    getAthleteContracts: (athleteId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/athletes/${athleteId}/contracts`)),
    getAthleteTransfers: (athleteId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/athletes/${athleteId}/transfers`)),
    getAthleteStatistics: (athleteId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/athletes/${athleteId}/statistics`)),
    getAthleteMatchStatistics: (athleteId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/athletes/${athleteId}/statistics/matches`)),
    getAthleteRankings: (athleteId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/athletes/${athleteId}/rankings`)),
    getAthleteDisciplinaryCases: (athleteId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/athletes/${athleteId}/disciplinary-cases`)),
    getAthleteSuspensions: (athleteId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/athletes/${athleteId}/suspensions`)),

    // AthleteSelfServiceController (4)
    getMyAthleteProfile: () =>
      unwrap(http.get<ApiResponse<GenericRecord>>('/api/v1/me/athlete')),
    updateMyAthleteProfile: (body: GenericRecord) =>
      unwrap(http.put<ApiResponse<GenericRecord>>('/api/v1/me/athlete', body)),
    getMyAthleteStatistics: () =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/me/athlete/statistics')),
    getMyAthleteContracts: () =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/me/athlete/contracts')),
  };
}
