import type { AxiosInstance } from 'axios';
import type { ApiResponse, GenericRecord } from '../../types/common';
import { unwrap } from '../http';

export function createPlatformApi(http: AxiosInstance) {
  return {
    // ── AI/ML Predictions ──────────────────────────────────────────────────
    generateMatchPrediction: (matchId: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/predictions/matches/${matchId}/generate`)),
    getLatestMatchPrediction: (matchId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/predictions/matches/${matchId}`)),
    getMatchPredictionHistory: (matchId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/predictions/matches/${matchId}/history`)),
    getAthletePerformanceForecast: (athleteId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/predictions/athletes/${athleteId}/performance`)),
    getAthleteInjuryRisk: (athleteId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/predictions/athletes/${athleteId}/injury-risk`)),
    triggerModelRetrain: () =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/predictions/model/retrain')),
    getModelStatus: () =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/predictions/model/status')),

    // ── Fan Engagement ─────────────────────────────────────────────────────
    listFanPosts: (params?: { targetType?: string; targetId?: string }) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/fan/posts', { params })),
    createFanPost: (body: { targetType?: string; targetId?: string; title?: string; content: string }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/fan/posts', body)),
    updateFanPost: (postId: string, body: { title?: string; content?: string }) =>
      unwrap(http.put<ApiResponse<GenericRecord>>(`/api/v1/fan/posts/${postId}`, body)),
    deleteFanPost: (postId: string) =>
      unwrap(http.delete<ApiResponse<void>>(`/api/v1/fan/posts/${postId}`)),
    addFanComment: (postId: string, content: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/fan/posts/${postId}/comments`, { content })),
    listFanComments: (postId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/fan/posts/${postId}/comments`)),
    toggleFanLike: (postId: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/fan/posts/${postId}/likes`)),
    createFanPoll: (body: { question: string; pollType?: string; optionsJson?: string; expiresAt: string }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/fan/polls', body)),
    getFanPoll: (pollId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/fan/polls/${pollId}`)),
    voteFanPoll: (pollId: string, option: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/fan/polls/${pollId}/votes`, { option })),

    // ── Merchandise ────────────────────────────────────────────────────────
    listProducts: () => unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/merch/products')),
    getProduct: (productId: string) => unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/merch/products/${productId}`)),
    createProduct: (body: GenericRecord) => unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/merch/products', body)),
    updateProduct: (productId: string, body: GenericRecord) =>
      unwrap(http.put<ApiResponse<GenericRecord>>(`/api/v1/merch/products/${productId}`, body)),
    deleteProduct: (productId: string) => unwrap(http.delete<ApiResponse<void>>(`/api/v1/merch/products/${productId}`)),
    listProductVariants: (productId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/merch/products/${productId}/variants`)),
    placeMerchOrder: (variantId: string, quantity: number) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/merch/orders', { variantId, quantity })),
    listMerchOrders: () => unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/merch/orders')),
    getMerchOrder: (orderId: string) => unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/merch/orders/${orderId}`)),
    cancelMerchOrder: (orderId: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/merch/orders/${orderId}/cancel`)),
    updateMerchOrderStatus: (orderId: string, status: string) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/merch/orders/${orderId}/status`, { status })),

    // ── Media & Content ────────────────────────────────────────────────────
    uploadMediaAsset: (body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/media/assets', body)),
    listMediaAssets: (params?: { targetType?: string; targetId?: string }) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/media/assets', { params })),
    getMediaAsset: (assetId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/media/assets/${assetId}`)),
    deleteMediaAsset: (assetId: string) =>
      unwrap(http.delete<ApiResponse<void>>(`/api/v1/media/assets/${assetId}`)),
    createNews: (body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/media/news', body)),
    listNews: () => unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/media/news')),
    getNewsArticle: (articleId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/media/news/${articleId}`)),
    publishNewsArticle: (articleId: string, publish = true) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/media/news/${articleId}/publish`, { publish })),
    registerLiveStream: (body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/media/streams', body)),
    getMatchStreams: (matchId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/media/streams/${matchId}`)),

    // ── Finance ────────────────────────────────────────────────────────────
    createBudget: (body: GenericRecord) => unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/finance/budgets', body)),
    listBudgets: () => unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/finance/budgets')),
    getBudget: (budgetId: string) => unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/finance/budgets/${budgetId}`)),
    submitExpense: (body: GenericRecord) => unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/finance/expenses', body)),
    listExpenses: () => unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/finance/expenses')),
    approveExpense: (expenseId: string) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/finance/expenses/${expenseId}/approve`)),
    createPrizeDistribution: (body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/finance/prize-distributions', body)),
    listPrizeDistributions: () => unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/finance/prize-distributions')),
    recordSalaryPayment: (body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/finance/salary-payments', body)),
    listSalaryPayments: () => unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/finance/salary-payments')),
    getFinanceSummary: (clubId: string, season: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/finance/summary/${clubId}/${season}`)),

    // ── Youth Academy ──────────────────────────────────────────────────────
    createAcademyProgram: (body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/academy/programs', body)),
    listAcademyPrograms: () => unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/academy/programs')),
    enrollAthleteInAcademy: (body: { programId: string; athleteId: string }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/academy/enrollments', body)),
    listAthleteAcademyEnrollments: (athleteId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/academy/enrollments/${athleteId}`)),
    assignAcademyCoach: (body: { programId: string; userId: string }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/academy/coaches', body)),
    getAcademyRoster: (programId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/academy/programs/${programId}/roster`)),

    // ── Training & Fitness ─────────────────────────────────────────────────
    createTrainingSession: (body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/training/sessions', body)),
    listTrainingSessions: () => unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/training/sessions')),
    markTrainingAttendance: (sessionId: string, body: { athleteId: string; status: string }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/training/sessions/${sessionId}/attendance`, body)),
    getTrainingAttendance: (sessionId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/training/sessions/${sessionId}/attendance`)),
    recordFitnessTest: (body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/fitness/tests', body)),
    getAthleteFitnessHistory: (athleteId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/fitness/athletes/${athleteId}/history`)),
    getAthleteFitnessTrend: (athleteId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/fitness/athletes/${athleteId}/trend`)),

    // ── Equipment ──────────────────────────────────────────────────────────
    addEquipmentItem: (body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/equipment/items', body)),
    listEquipment: () => unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/equipment/items')),
    assignEquipment: (body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/equipment/assignments', body)),
    returnEquipment: (id: string) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/equipment/assignments/${id}/return`)),
    logEquipmentMaintenance: (body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/equipment/maintenance', body)),
    listEquipmentMaintenance: () =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/equipment/maintenance')),

    // ── Travel & Logistics ─────────────────────────────────────────────────
    createTravelPlan: (body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/travel/plans', body)),
    listTravelPlans: () => unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/travel/plans')),
    bookAccommodation: (planId: string, body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/travel/plans/${planId}/accommodation`, body)),
    bookTransport: (planId: string, body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/travel/plans/${planId}/transport`, body)),
    getTravelItinerary: (planId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/travel/plans/${planId}/itinerary`)),

    // ── Volunteers & Referee Performance ───────────────────────────────────
    registerVolunteer: (body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/volunteers', body)),
    listVolunteers: () => unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/volunteers')),
    createVolunteerShift: (body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/volunteers/shifts', body)),
    assignVolunteerShift: (shiftId: string, volunteerId: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/volunteers/shifts/${shiftId}/assign`, { volunteerId })),
    checkInVolunteerShift: (shiftId: string, volunteerId: string, attendanceStatus = 'CHECKED_IN') =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/volunteers/shifts/${shiftId}/check-in`, { volunteerId, attendanceStatus })),
    submitRefereeEvaluation: (refereeId: string, body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/referees/${refereeId}/evaluations`, body)),
    listRefereeEvaluations: (refereeId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/referees/${refereeId}/evaluations`)),
    getRefereeStats: (refereeId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/referees/${refereeId}/stats`)),
    getRefereeLeaderboard: () =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/referees/leaderboard')),

    // ── Fantasy ────────────────────────────────────────────────────────────
    createFantasyLeague: (body: { competitionId: string; name: string; visibility?: string }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/fantasy/leagues', body)),
    joinFantasyLeague: (leagueId: string, name: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/fantasy/leagues/${leagueId}/teams`, { name })),
    getFantasyLeaderboard: (leagueId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/fantasy/leagues/${leagueId}/leaderboard`)),

    // ── Cross-Cutting Enrichment & Analytics ───────────────────────────────
    updateMyUserProfile: (body: { bio?: string; avatarUrl?: string; preferredLanguage?: string }) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>('/api/v1/users/me/profile', body)),
    updateMyUserSecurity: (body: { twoFactorEnabled?: boolean }) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>('/api/v1/users/me/security', body)),
    getMyUserPreferences: () =>
      unwrap(http.get<ApiResponse<GenericRecord>>('/api/v1/users/me/preferences')),
    updateAthletePhysical: (athleteId: string, body: GenericRecord) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/athletes/${athleteId}/physical`, body)),
    updateAthleteIdentity: (athleteId: string, body: GenericRecord) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/athletes/${athleteId}/identity`, body)),
    getFanEngagementAnalytics: () =>
      unwrap(http.get<ApiResponse<GenericRecord>>('/api/v1/analytics/fan/engagement')),
    getMerchSalesAnalytics: () =>
      unwrap(http.get<ApiResponse<GenericRecord>>('/api/v1/analytics/merch/sales')),
    getClubFinanceAnalytics: (clubId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/analytics/finance/club/${clubId}`)),
    getAcademyProgressAnalytics: (programId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/analytics/academy/${programId}/progress`)),
  };
}
