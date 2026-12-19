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
    updateStrategy: (strategyId: string, body: Record<string, unknown>) =>
      unwrap<Record<string, unknown>>(http.put(`/api/v1/tactics/strategies/${strategyId}`, body)),
    deleteStrategy: (strategyId: string) =>
      unwrap<Record<string, unknown>>(http.delete(`/api/v1/tactics/strategies/${strategyId}`)),
    shareStrategy: (strategyId: string, targetUserId: string) =>
      unwrap<Record<string, unknown>>(http.post(`/api/v1/tactics/strategies/${strategyId}/share`, { targetUserId })),
    sharedStrategiesWithMe: () =>
      unwrap<Array<Record<string, unknown>>>(http.get('/api/v1/tactics/strategies/shared-with-me')),
    deleteRefereeAvailability: (slotId: string) =>
      unwrap<Record<string, unknown>>(http.delete(`/api/v1/referees/availability/${slotId}`)),
    rateRefereeAssignment: (assignmentId: string, body: { rating: number; comments?: string }) =>
      unwrap<Record<string, unknown>>(http.post(`/api/v1/referees/assignments/${assignmentId}/rate`, body)),
    myRefereePayments: () =>
      unwrap<Array<Record<string, unknown>>>(http.get('/api/v1/referees/payments/me')),
    createAgeGroup: (body: { academyId: string; name: string; minAge: number; maxAge: number }) =>
      unwrap<Record<string, unknown>>(http.post('/api/v1/academy/age-groups', body)),
    updateDevProgress: (planId: string, body: { progressPct: number; status?: string }) =>
      unwrap<Record<string, unknown>>(http.patch(`/api/v1/academy/development-plans/${planId}/progress`, body)),
    updateRehabProgress: (planId: string, recoveryProgressPct: number) =>
      unwrap<Record<string, unknown>>(http.patch(`/api/v1/medical/rehab-plans/${planId}/progress`, { recoveryProgressPct })),
    getClubSubscription: (clubId: string) =>
      unwrap<Array<Record<string, unknown>>>(http.get(`/api/v1/billing/clubs/${clubId}/subscription`)),
    cancelClubSubscription: (clubId: string) =>
      unwrap<Record<string, unknown>>(http.post(`/api/v1/billing/clubs/${clubId}/cancel`, {})),
    withdrawTransferListing: (listingId: string) =>
      unwrap<Record<string, unknown>>(http.patch(`/api/v1/transfers/market/listings/${listingId}/withdraw`, {})),
    respondTransferOffer: (offerId: string, status: string) =>
      unwrap<Record<string, unknown>>(http.patch(`/api/v1/transfers/market/offers/${offerId}/respond`, { status })),
    cancelVenueBooking: (bookingId: string) =>
      unwrap<Record<string, unknown>>(http.patch(`/api/v1/venues/market/bookings/${bookingId}/cancel`, {})),
    cancelShopOrder: (orderId: string) =>
      unwrap<Record<string, unknown>>(http.patch(`/api/v1/shop/orders/${orderId}/cancel`, {})),
    activateSponsorshipContract: (contractId: string) =>
      unwrap<Record<string, unknown>>(http.patch(`/api/v1/sponsorship/contracts/${contractId}/activate`, {})),
    createPrizePayout: (poolId: string, body: { recipientId: string; amount: number }) =>
      unwrap<Record<string, unknown>>(http.post(`/api/v1/prizes/pools/${poolId}/payouts`, body)),
    approvePrizePayout: (payoutId: string, status: string) =>
      unwrap<Record<string, unknown>>(http.patch(`/api/v1/prizes/payouts/${payoutId}/approve`, { status })),
  };
}
