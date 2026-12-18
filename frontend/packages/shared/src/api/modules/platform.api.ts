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
    publishProduct: (productId: string, active: boolean) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/merch/products/${productId}/publish`, { active })),
    deleteProduct: (productId: string) => unwrap(http.delete<ApiResponse<void>>(`/api/v1/merch/products/${productId}`)),
    listProductVariants: (productId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/merch/products/${productId}/variants`)),
    createProductVariant: (productId: string, body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/merch/products/${productId}/variants`, body)),
    updateProductVariant: (variantId: string, body: GenericRecord) =>
      unwrap(http.put<ApiResponse<GenericRecord>>(`/api/v1/merch/variants/${variantId}`, body)),
    deleteProductVariant: (variantId: string) =>
      unwrap(http.delete<ApiResponse<void>>(`/api/v1/merch/variants/${variantId}`)),
    adjustVariantStock: (variantId: string, body: { stockQuantity?: number; delta?: number }) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/merch/variants/${variantId}/stock`, body)),
    getCart: () => unwrap(http.get<ApiResponse<GenericRecord>>('/api/v1/merch/cart')),
    addCartItem: (variantId: string, quantity: number) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/merch/cart/items', { variantId, quantity })),
    updateCartItem: (itemId: string, quantity: number) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/merch/cart/items/${itemId}`, { quantity })),
    removeCartItem: (itemId: string) =>
      unwrap(http.delete<ApiResponse<GenericRecord>>(`/api/v1/merch/cart/items/${itemId}`)),
    clearCart: () => unwrap(http.delete<ApiResponse<GenericRecord>>('/api/v1/merch/cart')),
    checkoutCart: (body?: GenericRecord, idempotencyKey?: string) =>
      unwrap(
        http.post<ApiResponse<GenericRecord>>('/api/v1/merch/cart/checkout', body ?? {}, {
          headers: idempotencyKey ? { 'Idempotency-Key': idempotencyKey } : undefined,
        }),
      ),
    placeMerchOrder: (variantId: string, quantity: number) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/merch/orders', { variantId, quantity })),
    listMerchOrders: () => unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/merch/orders')),
    listAdminMerchOrders: (params?: { status?: string; userId?: string; page?: number; size?: number }) =>
      unwrap(http.get<ApiResponse<GenericRecord>>('/api/v1/merch/admin/orders', { params })),
    getMerchOrder: (orderId: string) => unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/merch/orders/${orderId}`)),
    cancelMerchOrder: (orderId: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/merch/orders/${orderId}/cancel`)),
    refundMerchOrder: (orderId: string, reason?: string, idempotencyKey?: string) =>
      unwrap(
        http.post<ApiResponse<GenericRecord>>(
          `/api/v1/merch/orders/${orderId}/refund`,
          { reason },
          { headers: idempotencyKey ? { 'Idempotency-Key': idempotencyKey } : undefined },
        ),
      ),
    updateMerchOrderStatus: (orderId: string, status: string) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/merch/orders/${orderId}/status`, { status })),

    // ── Media & Content ────────────────────────────────────────────────────
    uploadMediaAsset: (body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/media/assets', body)),
    uploadMultipartMediaAsset: (formData: FormData, idempotencyKey?: string) =>
      unwrap(
        http.post<ApiResponse<GenericRecord>>('/api/v1/media/assets/upload', formData, {
          headers: {
            'Content-Type': 'multipart/form-data',
            ...(idempotencyKey ? { 'Idempotency-Key': idempotencyKey } : {}),
          },
        }),
      ),
    downloadMediaAssetUrl: (assetId: string) => `/api/v1/media/assets/${assetId}/download`,
    listMediaAssets: (params?: { targetType?: string; targetId?: string }) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/media/assets', { params })),
    getMediaAsset: (assetId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/media/assets/${assetId}`)),
    deleteMediaAsset: (assetId: string) =>
      unwrap(http.delete<ApiResponse<void>>(`/api/v1/media/assets/${assetId}`)),
    createNews: (body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/media/news', body)),
    listNews: () => unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/media/news')),
    listNewsDrafts: () => unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/media/news/drafts')),
    getNewsArticle: (articleId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/media/news/${articleId}`)),
    updateNewsArticle: (articleId: string, body: GenericRecord) =>
      unwrap(http.put<ApiResponse<GenericRecord>>(`/api/v1/media/news/${articleId}`, body)),
    publishNewsArticle: (articleId: string, publish = true) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/media/news/${articleId}/publish`, { publish })),
    archiveNewsArticle: (articleId: string) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/media/news/${articleId}/archive`)),
    registerLiveStream: (body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/media/streams', body)),
    listUpcomingStreams: () => unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/media/streams/upcoming')),
    updateStreamStatus: (streamId: string, status: string) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/media/streams/${streamId}/status`, { status })),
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
    rejectExpense: (expenseId: string) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/finance/expenses/${expenseId}/reject`)),
    payExpense: (expenseId: string, idempotencyKey?: string) =>
      unwrap(
        http.patch<ApiResponse<GenericRecord>>(`/api/v1/finance/expenses/${expenseId}/pay`, {}, {
          headers: idempotencyKey ? { 'Idempotency-Key': idempotencyKey } : undefined,
        }),
      ),
    createPrizeDistribution: (body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/finance/prize-distributions', body)),
    listPrizeDistributions: () => unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/finance/prize-distributions')),
    disbursePrizeDistribution: (prizeId: string, idempotencyKey?: string) =>
      unwrap(
        http.patch<ApiResponse<GenericRecord>>(`/api/v1/finance/prize-distributions/${prizeId}/disburse`, {}, {
          headers: idempotencyKey ? { 'Idempotency-Key': idempotencyKey } : undefined,
        }),
      ),
    recordSalaryPayment: (body: GenericRecord, idempotencyKey?: string) =>
      unwrap(
        http.post<ApiResponse<GenericRecord>>('/api/v1/finance/salary-payments', body, {
          headers: idempotencyKey ? { 'Idempotency-Key': idempotencyKey } : undefined,
        }),
      ),
    paySalaryPayment: (salaryId: string, transactionReference?: string, idempotencyKey?: string) =>
      unwrap(
        http.patch<ApiResponse<GenericRecord>>(
          `/api/v1/finance/salary-payments/${salaryId}/pay`,
          { transactionReference },
          { headers: idempotencyKey ? { 'Idempotency-Key': idempotencyKey } : undefined },
        ),
      ),
    listSalaryPayments: () => unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/finance/salary-payments')),
    getFinancialLedger: (params?: { organizationId?: string; clubId?: string; entryType?: string; page?: number; size?: number }) =>
      unwrap(http.get<ApiResponse<GenericRecord>>('/api/v1/finance/ledger', { params })),
    exportFinancialReport: (params?: { organizationId?: string; clubId?: string; format?: string }) =>
      unwrap(http.get<ApiResponse<GenericRecord>>('/api/v1/finance/export', { params })),
    getFinanceSummary: (clubId: string, season: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/finance/summary/${clubId}/${season}`)),

    // ── Youth Academy ──────────────────────────────────────────────────────
    createAcademyProgram: (body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/academy/programs', body)),
    updateAcademyProgram: (programId: string, body: GenericRecord) =>
      unwrap(http.put<ApiResponse<GenericRecord>>(`/api/v1/academy/programs/${programId}`, body)),
    archiveAcademyProgram: (programId: string) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/academy/programs/${programId}/archive`)),
    listAcademyPrograms: () => unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/academy/programs')),
    enrollAthleteInAcademy: (body: { programId: string; athleteId: string }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/academy/enrollments', body)),
    transitionAcademyEnrollmentStatus: (enrollmentId: string, status: string) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/academy/enrollments/${enrollmentId}/status`, { status })),
    createAcademyEvaluation: (enrollmentId: string, body: { score: number; notes?: string }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/academy/enrollments/${enrollmentId}/evaluations`, body)),
    listAcademyEvaluations: (enrollmentId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/academy/enrollments/${enrollmentId}/evaluations`)),
    listAthleteAcademyEnrollments: (athleteId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/academy/enrollments/${athleteId}`)),
    assignAcademyCoach: (body: { programId: string; userId: string }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/academy/coaches', body)),
    listAcademyCoaches: (programId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/academy/programs/${programId}/coaches`)),
    removeAcademyCoach: (programId: string, userId: string) =>
      unwrap(http.delete<ApiResponse<void>>(`/api/v1/academy/programs/${programId}/coaches/${userId}`)),
    getAcademyRoster: (programId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/academy/programs/${programId}/roster`)),

    // ── Training & Fitness ─────────────────────────────────────────────────
    createTrainingSession: (body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/training/sessions', body)),
    updateTrainingSession: (sessionId: string, body: GenericRecord) =>
      unwrap(http.put<ApiResponse<GenericRecord>>(`/api/v1/training/sessions/${sessionId}`, body)),
    cancelTrainingSession: (sessionId: string) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/training/sessions/${sessionId}/cancel`)),
    listTrainingSessions: () => unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/training/sessions')),
    markTrainingAttendance: (sessionId: string, body: { athleteId: string; status: string }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/training/sessions/${sessionId}/attendance`, body)),
    getTrainingAttendance: (sessionId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/training/sessions/${sessionId}/attendance`)),
    recordAthleteWorkload: (athleteId: string, body: { rpe: number; durationMinutes: number; distanceMeters?: number }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/training/athletes/${athleteId}/workload`, body)),
    getAthleteWorkload: (athleteId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/training/athletes/${athleteId}/workload`)),
    getAthleteReadiness: (athleteId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/training/athletes/${athleteId}/readiness`)),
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
    listLowStockEquipment: (threshold = 5) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/equipment/items/low-stock', { params: { threshold } })),
    retireEquipmentItem: (itemId: string) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/equipment/items/${itemId}/retire`)),
    assignEquipment: (body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/equipment/assignments', body)),
    returnEquipment: (id: string) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/equipment/assignments/${id}/return`)),
    logEquipmentMaintenance: (body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/equipment/maintenance', body)),
    completeEquipmentMaintenance: (maintenanceId: string) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/equipment/maintenance/${maintenanceId}/complete`)),
    listEquipmentMaintenance: () =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/equipment/maintenance')),

    // ── Travel & Logistics ─────────────────────────────────────────────────
    createTravelPlan: (body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/travel/plans', body)),
    updateTravelPlan: (planId: string, body: GenericRecord) =>
      unwrap(http.put<ApiResponse<GenericRecord>>(`/api/v1/travel/plans/${planId}`, body)),
    updateTravelPlanStatus: (planId: string, status: string) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/travel/plans/${planId}/status`, { status })),
    getTravelPlanCost: (planId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/travel/plans/${planId}/cost`)),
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
    updateVolunteerStatus: (volunteerId: string, status: string) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/volunteers/${volunteerId}/status`, { status })),
    getVolunteerHours: (volunteerId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/volunteers/${volunteerId}/hours`)),
    createVolunteerShift: (body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/volunteers/shifts', body)),
    assignVolunteerShift: (shiftId: string, volunteerId: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/volunteers/shifts/${shiftId}/assign`, { volunteerId })),
    removeVolunteerShiftAssignment: (shiftId: string, volunteerId: string) =>
      unwrap(http.delete<ApiResponse<void>>(`/api/v1/volunteers/shifts/${shiftId}/assign/${volunteerId}`)),
    checkInVolunteerShift: (shiftId: string, volunteerId: string, attendanceStatus = 'CHECKED_IN') =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/volunteers/shifts/${shiftId}/check-in`, { volunteerId, attendanceStatus })),
    checkOutVolunteerShift: (shiftId: string, volunteerId: string, hoursWorked?: number) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/volunteers/shifts/${shiftId}/check-out`, { volunteerId, hoursWorked })),
    submitRefereeEvaluation: (refereeId: string, body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/referees/${refereeId}/evaluations`, body)),
    updateRefereeEvaluation: (evaluationId: string, body: GenericRecord) =>
      unwrap(http.put<ApiResponse<GenericRecord>>(`/api/v1/referees/evaluations/${evaluationId}`, body)),
    listRefereeEvaluations: (refereeId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/referees/${refereeId}/evaluations`)),
    getRefereeStats: (refereeId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/referees/${refereeId}/stats`)),
    getRefereeTrend: (refereeId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/referees/${refereeId}/trend`)),
    getRefereeLeaderboard: () =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/referees/leaderboard')),

    // ── Fantasy ────────────────────────────────────────────────────────────
    createFantasyLeague: (body: { competitionId: string; name: string; visibility?: string }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/fantasy/leagues', body)),
    joinFantasyLeague: (leagueId: string, name: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/fantasy/leagues/${leagueId}/teams`, { name })),
    getFantasyLeaderboard: (leagueId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/fantasy/leagues/${leagueId}/leaderboard`)),
    getFantasySquad: (teamId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/fantasy/teams/${teamId}/squad`)),
    addFantasyPlayer: (teamId: string, body: { athleteId: string; purchasePrice?: number; isCaptain?: boolean }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/fantasy/teams/${teamId}/players`, body)),
    removeFantasyPlayer: (teamId: string, athleteId: string) =>
      unwrap(http.delete<ApiResponse<void>>(`/api/v1/fantasy/teams/${teamId}/players/${athleteId}`)),
    setFantasyCaptain: (teamId: string, athleteId: string) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/fantasy/teams/${teamId}/captain/${athleteId}`)),
    scoreFantasyMatch: (leagueId: string, matchId: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/fantasy/leagues/${leagueId}/score-match/${matchId}`)),

    // ── Cross-Cutting Enrichment & Analytics ───────────────────────────────
    updateMyUserProfile: (body: { bio?: string; avatarUrl?: string; preferredLanguage?: string }) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>('/api/v1/users/me/profile', body)),
    uploadMyAvatar: (file: File, idempotencyKey?: string) => {
      const formData = new FormData();
      formData.append('file', file);
      return unwrap(
        http.post<ApiResponse<GenericRecord>>('/api/v1/users/me/avatar', formData, {
          headers: {
            'Content-Type': 'multipart/form-data',
            ...(idempotencyKey ? { 'Idempotency-Key': idempotencyKey } : {}),
          },
        }),
      );
    },
    updateMyUserSecurity: (body: { twoFactorEnabled?: boolean }) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>('/api/v1/users/me/security', body)),
    getMyUserPreferences: () =>
      unwrap(http.get<ApiResponse<GenericRecord>>('/api/v1/users/me/preferences')),
    updateAthletePhysical: (athleteId: string, body: GenericRecord) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/athletes/${athleteId}/physical`, body)),
    updateAthleteIdentity: (athleteId: string, body: GenericRecord) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/athletes/${athleteId}/identity`, body)),
    updateAthleteEmergencyContact: (athleteId: string, body: { emergencyContactName: string; emergencyContactPhone: string }) =>
      unwrap(http.patch<ApiResponse<GenericRecord>>(`/api/v1/athletes/${athleteId}/emergency-contact`, body)),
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
