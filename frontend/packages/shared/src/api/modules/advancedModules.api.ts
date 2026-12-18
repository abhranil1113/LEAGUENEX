import type { AxiosInstance } from 'axios';
import { unwrap } from '../http';

export function createAdvancedModulesApi(http: AxiosInstance) {
  return {
    // Module 1: Ticketing & Razorpay
    createStadiumSection: (venueId: string, body: { name: string; category: string; basePrice: number; rows: number; seatsPerRow: number }) =>
      unwrap<Record<string, unknown>>(http.post(`/api/v1/ticketing/admin/venues/${venueId}/sections`, body)),
    upsertTicketPricing: (matchId: string, body: { category: string; basePrice: number; multiplier?: number; importanceLevel?: string }) =>
      unwrap<Record<string, unknown>>(http.put(`/api/v1/ticketing/admin/matches/${matchId}/pricing`, body)),
    getMatchSeatMap: (matchId: string) =>
      unwrap<Array<Record<string, unknown>>>(http.get(`/api/v1/ticketing/matches/${matchId}/seats`)),
    createTicketBooking: (matchId: string, seatIds: string[]) =>
      unwrap<Record<string, unknown>>(http.post(`/api/v1/ticketing/matches/${matchId}/bookings`, { seatIds })),
    verifyRazorpayPayment: (bookingId: string, body: { razorpayOrderId: string; razorpayPaymentId: string; razorpaySignature: string }) =>
      unwrap<Record<string, unknown>>(http.post(`/api/v1/ticketing/bookings/${bookingId}/verify-payment`, body)),
    validateQrEntry: (qrToken: string) =>
      unwrap<Record<string, unknown>>(http.post('/api/v1/ticketing/admin/qr/validate', { qrToken })),
    cancelBooking: (bookingId: string) =>
      unwrap<Record<string, unknown>>(http.post(`/api/v1/ticketing/bookings/${bookingId}/cancel`, {})),
    myBookings: () =>
      unwrap<Array<Record<string, unknown>>>(http.get('/api/v1/ticketing/me/bookings')),
    ticketingAnalytics: (matchId?: string) =>
      unwrap<Record<string, unknown>>(http.get(`/api/v1/ticketing/admin/analytics${matchId ? `?matchId=${matchId}` : ''}`)),

    // Module 2: Athlete Health & Injury Prevention
    recordHealthAssessment: (athleteId: string, body: Record<string, unknown>) =>
      unwrap<Record<string, unknown>>(http.post(`/api/v1/health/athletes/${athleteId}/assessments`, body)),
    logTrainingLoad: (athleteId: string, body: { sessionDate?: string; durationMinutes: number; intensityRpe: number; notes?: string }) =>
      unwrap<Record<string, unknown>>(http.post(`/api/v1/health/athletes/${athleteId}/training-loads`, body)),
    recordInjury: (athleteId: string, body: Record<string, unknown>) =>
      unwrap<Record<string, unknown>>(http.post(`/api/v1/health/athletes/${athleteId}/injuries`, body)),
    getAthleteHealthDashboard: (athleteId: string) =>
      unwrap<Record<string, unknown>>(http.get(`/api/v1/health/athletes/${athleteId}/dashboard`)),

    // Module 4: Sponsors & Advertisements
    listPublicAds: (leagueId?: string) =>
      unwrap<Array<Record<string, unknown>>>(http.get(`/api/v1/public/advertisements${leagueId ? `?leagueId=${leagueId}` : ''}`)),
    listLeagueAds: (leagueId: string) =>
      unwrap<Array<Record<string, unknown>>>(http.get(`/api/v1/league-admin/leagues/${leagueId}/advertisements`)),
    createLeagueAd: (leagueId: string, body: { title?: string; imageUrl: string; imageMimeType?: string; imageSizeBytes?: number }) =>
      unwrap<Record<string, unknown>>(http.post(`/api/v1/league-admin/leagues/${leagueId}/advertisements`, body)),
    updateLeagueAd: (adId: string, body: { title?: string; imageUrl?: string; isActive?: boolean }) =>
      unwrap<Record<string, unknown>>(http.patch(`/api/v1/league-admin/advertisements/${adId}`, body)),
    deleteLeagueAd: (adId: string) =>
      unwrap<Record<string, unknown>>(http.delete(`/api/v1/league-admin/advertisements/${adId}`)),
    listLeagueSponsors: (leagueId: string) =>
      unwrap<Array<Record<string, unknown>>>(http.get(`/api/v1/league-admin/leagues/${leagueId}/sponsors`)),
    createLeagueSponsor: (leagueId: string, body: Record<string, unknown>) =>
      unwrap<Record<string, unknown>>(http.post(`/api/v1/league-admin/leagues/${leagueId}/sponsors`, body)),
    getSponsorAnalytics: (leagueId: string) =>
      unwrap<Record<string, unknown>>(http.get(`/api/v1/league-admin/leagues/${leagueId}/sponsor-analytics`)),

    // Module 6: Training, Holidays & Attendance
    addClubHoliday: (clubId: string, body: { holidayDate: string; title: string; reason?: string; isRecurring?: boolean }) =>
      unwrap<Record<string, unknown>>(http.post(`/api/v1/training-ops/clubs/${clubId}/holidays`, body)),
    listClubHolidays: (clubId: string) =>
      unwrap<Array<Record<string, unknown>>>(http.get(`/api/v1/training-ops/clubs/${clubId}/holidays`)),
    deleteClubHoliday: (clubId: string, holidayId: string) =>
      unwrap<Record<string, unknown>>(http.delete(`/api/v1/training-ops/clubs/${clubId}/holidays/${holidayId}`)),
    createTrainingSession: (clubId: string, body: Record<string, unknown>) =>
      unwrap<Record<string, unknown>>(http.post(`/api/v1/training-ops/clubs/${clubId}/sessions`, body)),
    cancelTrainingSession: (sessionId: string, reason: string) =>
      unwrap<Record<string, unknown>>(http.patch(`/api/v1/training-ops/sessions/${sessionId}/cancel`, { reason })),
    listTrainingSessions: (clubId: string) =>
      unwrap<Array<Record<string, unknown>>>(http.get(`/api/v1/training-ops/clubs/${clubId}/sessions`)),
    markAthleteAttendance: (sessionId: string, body: { athleteId: string; status: 'PRESENT' | 'ABSENT' | 'LATE' | 'EXCUSED'; remarks?: string }) =>
      unwrap<Record<string, unknown>>(http.post(`/api/v1/training-ops/sessions/${sessionId}/attendance`, body)),
    getAthleteAttendanceSummary: (athleteId: string) =>
      unwrap<Record<string, unknown>>(http.get(`/api/v1/training-ops/athletes/${athleteId}/attendance-summary`)),
    markCoachAttendance: (clubId: string, coachId: string, body: { attendanceDate?: string; status: 'PRESENT' | 'ABSENT' | 'APPROVED_LEAVE'; remarks?: string }) =>
      unwrap<Record<string, unknown>>(http.post(`/api/v1/training-ops/clubs/${clubId}/coaches/${coachId}/attendance`, body)),
    getCoachAttendanceHistory: (clubId: string, coachId: string) =>
      unwrap<Array<Record<string, unknown>>>(http.get(`/api/v1/training-ops/clubs/${clubId}/coaches/${coachId}/attendance`)),
    listMonthlyReports: (clubId: string) =>
      unwrap<Array<Record<string, unknown>>>(http.get(`/api/v1/training-ops/clubs/${clubId}/monthly-reports`)),
  };
}
