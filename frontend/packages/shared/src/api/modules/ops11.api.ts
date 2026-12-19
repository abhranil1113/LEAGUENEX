import type { AxiosInstance } from 'axios';
import { unwrap } from '../http';

export function createOps11Api(http: AxiosInstance) {
  return {
    listFormationTemplates: () => unwrap<Array<Record<string, unknown>>>(http.get('/api/v1/tactics/templates')),
    createFormationTemplate: (body: { name: string; formation: string; layoutJson?: string }) =>
      unwrap<Record<string, unknown>>(http.post('/api/v1/tactics/templates', body)),
    listStrategies: () => unwrap<Array<Record<string, unknown>>>(http.get('/api/v1/tactics/strategies')),
    createStrategy: (body: Record<string, unknown>) =>
      unwrap<Record<string, unknown>>(http.post('/api/v1/tactics/strategies', body)),
    addRefereeAvailability: (body: Record<string, unknown>) =>
      unwrap<Record<string, unknown>>(http.post('/api/v1/referees/availability', body)),
    myRefereeAvailability: () => unwrap<Array<Record<string, unknown>>>(http.get('/api/v1/referees/availability/me')),
    assignReferee: (body: Record<string, unknown>) =>
      unwrap<Record<string, unknown>>(http.post('/api/v1/referees/assignments', body)),
    respondAssignment: (assignmentId: string, status: 'ACCEPTED' | 'REJECTED') =>
      unwrap<Record<string, unknown>>(http.patch(`/api/v1/referees/assignments/${assignmentId}/respond`, { status })),
    listAcademies: () => unwrap<Array<Record<string, unknown>>>(http.get('/api/v1/academy/academies')),
    createAcademy: (body: Record<string, unknown>) =>
      unwrap<Record<string, unknown>>(http.post('/api/v1/academy/academies', body)),
    createDevPlan: (body: Record<string, unknown>) =>
      unwrap<Record<string, unknown>>(http.post('/api/v1/academy/development-plans', body)),
    createRehabPlan: (body: Record<string, unknown>) =>
      unwrap<Record<string, unknown>>(http.post('/api/v1/medical/rehab-plans', body)),
    approveClearance: (planId: string, clearanceStatus: 'CLEARED' | 'REJECTED') =>
      unwrap<Record<string, unknown>>(http.patch(`/api/v1/medical/rehab-plans/${planId}/clearance`, { clearanceStatus })),
    listClearances: (athleteId: string) =>
      unwrap<Array<Record<string, unknown>>>(http.get(`/api/v1/medical/athletes/${athleteId}/clearances`)),
    listPlans: () => unwrap<Array<Record<string, unknown>>>(http.get('/api/v1/billing/plans')),
    subscribeClub: (clubId: string, planId: string) =>
      unwrap<Record<string, unknown>>(http.post(`/api/v1/billing/clubs/${clubId}/subscribe`, { planId })),
    listLedger: () => unwrap<Array<Record<string, unknown>>>(http.get('/api/v1/finance/ledger-entries')),
    listTransferListings: () => unwrap<Array<Record<string, unknown>>>(http.get('/api/v1/transfers/market/listings')),
    createTransferListing: (body: Record<string, unknown>) =>
      unwrap<Record<string, unknown>>(http.post('/api/v1/transfers/market/listings', body)),
    bookVenueSlot: (venueId: string, body: Record<string, unknown>) =>
      unwrap<Record<string, unknown>>(http.post(`/api/v1/venues/market/${venueId}/book`, body)),
    listShopProducts: () => unwrap<Array<Record<string, unknown>>>(http.get('/api/v1/shop/products')),
    placeShopOrder: (productId: string, quantity: number) =>
      unwrap<Record<string, unknown>>(http.post('/api/v1/shop/orders', { productId, quantity })),
    listSponsorshipContracts: (leagueId: string) =>
      unwrap<Array<Record<string, unknown>>>(http.get(`/api/v1/sponsorship/contracts?leagueId=${leagueId}`)),
    listPrizePools: (competitionId: string) =>
      unwrap<Array<Record<string, unknown>>>(http.get(`/api/v1/prizes/pools?competitionId=${competitionId}`)),
  };
}
