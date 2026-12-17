import type { AxiosInstance } from 'axios';
import type { ApiResponse, GenericRecord } from '../../types/common';
import { unwrap } from '../http';

export function createExpansionApi(http: AxiosInstance) {
  return {
    listCricketInnings: (matchId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/expansions/matches/${matchId}/cricket-innings`)),
    upsertCricketInnings: (matchId: string, body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/expansions/matches/${matchId}/cricket-innings`, body)),
    listBasketballPeriods: (matchId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/expansions/matches/${matchId}/basketball-periods`)),
    upsertBasketballPeriod: (matchId: string, body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/expansions/matches/${matchId}/basketball-periods`, body)),
    listTicketCategories: (matchId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/expansions/matches/${matchId}/ticket-categories`)),
    createTicketCategory: (matchId: string, body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/expansions/matches/${matchId}/ticket-categories`, body)),
    bookTickets: (matchId: string, body: { categoryId: string; quantity: number }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/expansions/matches/${matchId}/ticket-orders`, body)),
    verifyTicketPayment: (
      orderId: string,
      body: { razorpayOrderId: string; razorpayPaymentId: string; razorpaySignature: string }
    ) => unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/expansions/ticket-orders/${orderId}/payment/verify`, body)),
    checkInTicket: (qrCode: string, gateName?: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/expansions/tickets/${qrCode}/check-in`, { gateName })),
    listAthleteInjuries: (athleteId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/expansions/athletes/${athleteId}/injuries`)),
    recordAthleteInjury: (athleteId: string, body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/expansions/athletes/${athleteId}/injuries`, body)),
    listMyOfficialAvailability: () =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/expansions/officials/availability')),
    addMyOfficialAvailability: (body: { availableFrom: string; availableTo: string; notes?: string }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/expansions/officials/availability', body)),
    listSponsors: () =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/expansions/sponsors')),
    createSponsor: (body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/expansions/sponsors', body)),
    listScoutingReports: () =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/expansions/scouting-reports')),
    createScoutingReport: (body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/expansions/scouting-reports', body)),
    listVenueFacilities: (venueId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/expansions/venues/${venueId}/facilities`)),
    createVenueFacility: (venueId: string, body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/expansions/venues/${venueId}/facilities`, body)),
    listMlModelRuns: () =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/expansions/ml/model-runs')),
    getMatchPredictions: (matchId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/expansions/ml/matches/${matchId}/predictions`)),
    getAthletePredictions: (athleteId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/expansions/ml/athletes/${athleteId}/predictions`)),
  };
}
