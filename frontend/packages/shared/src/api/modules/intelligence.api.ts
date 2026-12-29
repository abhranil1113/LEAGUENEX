import type { AxiosInstance } from 'axios';
import type { ApiResponse, GenericRecord, PageResponse } from '../../types/common';
import { unwrap } from '../http';

export function createIntelligenceApi(http: AxiosInstance) {
  return {
    // ── Feature 1: Fixture Optimization (11) ───────────────────────────────
    createOptimizationJob: (body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/scheduling/optimization/jobs', body)),
    listOptimizationJobs: (params?: { competitionId?: string; status?: string }) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/scheduling/optimization/jobs', { params })),
    getOptimizationJob: (jobId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/scheduling/optimization/jobs/${jobId}`)),
    getOptimizationResults: (jobId: string, alternativeIndex = 1) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/scheduling/optimization/jobs/${jobId}/results`, { params: { alternativeIndex } })),
    getOptimizationScore: (jobId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/scheduling/optimization/jobs/${jobId}/score`)),
    approveOptimizationJob: (jobId: string, alternativeIndex = 1) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/scheduling/optimization/jobs/${jobId}/approve`, { alternativeIndex })),
    rejectOptimizationJob: (jobId: string, reason?: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/scheduling/optimization/jobs/${jobId}/reject`, { reason })),
    deleteOptimizationJob: (jobId: string) =>
      unwrap(http.delete<ApiResponse<void>>(`/api/v1/scheduling/optimization/jobs/${jobId}`)),
    simulateOptimization: (body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/scheduling/optimization/simulate', body)),
    listOptimizationConflicts: (competitionId?: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/scheduling/optimization/conflicts', { params: competitionId ? { competitionId } : undefined })),
    listOptimizationAlternatives: (jobId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/scheduling/optimization/alternatives/${jobId}`)),

    // ── Feature 2: Match Integrity & VAR (14) ──────────────────────────────
    reportMatchIncident: (body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/match-integrity/incidents', body)),
    getMatchIncident: (id: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/match-integrity/incidents/${id}`)),
    listMatchIncidents: (params?: { matchId?: string; competitionId?: string; page?: number; size?: number }) =>
      unwrap(http.get<ApiResponse<PageResponse<GenericRecord>>>('/api/v1/match-integrity/incidents', { params })),
    openMatchReview: (incidentId: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/match-integrity/reviews', { incidentId })),
    getMatchReview: (id: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/match-integrity/reviews/${id}`)),
    listMatchReviews: (params?: { matchId?: string; status?: string; page?: number; size?: number }) =>
      unwrap(http.get<ApiResponse<PageResponse<GenericRecord>>>('/api/v1/match-integrity/reviews', { params })),
    assignMatchReviewer: (reviewId: string, reviewerUserId: string, role?: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/match-integrity/reviews/${reviewId}/assignments`, { reviewerUserId, role })),
    submitMatchEvidence: (reviewId: string, body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/match-integrity/reviews/${reviewId}/evidence`, body)),
    submitMatchOpinion: (reviewId: string, body: { recommendedOutcome: 'CONFIRM' | 'OVERTURN'; rationale: string }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/match-integrity/reviews/${reviewId}/opinions`, body)),
    recordMatchDecision: (reviewId: string, body: { overturn: boolean; finalDecision?: string; notes?: string }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/match-integrity/reviews/${reviewId}/decision`, body)),
    getMatchReviewHistory: (reviewId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/match-integrity/reviews/${reviewId}/history`)),
    createMatchAppeal: (body: { reviewCaseId: string; grounds: string }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/match-integrity/appeals', body)),
    getMatchAppeal: (id: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/match-integrity/appeals/${id}`)),
    reconcileMatchResult: (reviewId: string, body: { homeScore: number; awayScore: number }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/match-integrity/reviews/${reviewId}/reconcile-result`, body)),

    // ── Feature 3: AI Scouting Intelligence (11) ───────────────────────────
    generateScoutingRecommendations: (body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord[]>>('/api/v1/scouting/recommendations/generate', body)),
    getScoutingRecommendation: (id: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/scouting/recommendations/${id}`)),
    listScoutingRecommendations: (params?: { clubId?: string; criteriaId?: string }) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/scouting/recommendations', { params })),
    createScoutingShortlist: (body: { clubId: string; name: string }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/scouting/shortlists', body)),
    getScoutingShortlist: (id: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/scouting/shortlists/${id}`)),
    addAthleteToShortlist: (shortlistId: string, athleteId: string, notes?: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/scouting/shortlists/${shortlistId}/athletes`, { athleteId, notes })),
    compareScoutingAthletes: (athleteIds: string[]) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/scouting/athletes/compare', { params: { athleteIds: athleteIds.join(',') } })),
    explainScoutingAthlete: (athleteId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/scouting/athletes/${athleteId}/explanation`)),
    createScoutingCriteria: (body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/scouting/criteria', body)),
    getScoutingCriteria: (id: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/scouting/criteria/${id}`)),
    updateScoutingCriteria: (id: string, body: GenericRecord) =>
      unwrap(http.put<ApiResponse<GenericRecord>>(`/api/v1/scouting/criteria/${id}`, body)),

    // ── Feature 4: What-If Competition Simulator (8) ───────────────────────
    createSimulationScenario: (body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/competition-simulator/scenarios', body)),
    listSimulationScenarios: (params?: { competitionId?: string; seasonId?: string }) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/competition-simulator/scenarios', { params })),
    getSimulationScenario: (id: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/competition-simulator/scenarios/${id}`)),
    runSimulationScenario: (id: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/competition-simulator/scenarios/${id}/simulate`, {})),
    getSimulationComparison: (id: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/competition-simulator/scenarios/${id}/comparison`)),
    getCompetitionQualification: (competitionId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/competition-simulator/competitions/${competitionId}/qualification`)),
    deleteSimulationScenario: (id: string) =>
      unwrap(http.delete<ApiResponse<void>>(`/api/v1/competition-simulator/scenarios/${id}`)),
    cloneSimulationScenario: (id: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/competition-simulator/scenarios/${id}/clone`, {})),

    // ── Feature 5: Dynamic Policy Engine (11) ──────────────────────────────
    createPolicy: (body: { competitionId: string; name: string }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/policy-engine/policies', body)),
    getPolicy: (id: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/policy-engine/policies/${id}`)),
    listPolicies: (params?: { competitionId?: string; sportId?: string }) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/policy-engine/policies', { params })),
    addPolicyRule: (policyId: string, body: { ruleCode: string; priority: number; direction?: 'ASC' | 'DESC' }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/policy-engine/policies/${policyId}/rules`, body)),
    updatePolicyRule: (policyId: string, ruleId: string, body: { priority?: number; direction?: 'ASC' | 'DESC' }) =>
      unwrap(http.put<ApiResponse<GenericRecord>>(`/api/v1/policy-engine/policies/${policyId}/rules/${ruleId}`, body)),
    validatePolicy: (policyId: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/policy-engine/policies/${policyId}/validate`, {})),
    createPolicyVersion: (policyId: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/policy-engine/policies/${policyId}/versions`, {})),
    listPolicyVersions: (policyId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/policy-engine/policies/${policyId}/versions`)),
    rollbackPolicy: (policyId: string, versionNumber: number) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/policy-engine/policies/${policyId}/rollback`, { versionNumber })),
    previewPolicyImpact: (policyId: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/policy-engine/policies/${policyId}/preview-impact`, {})),
    explainCompetitionStandings: (competitionId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/policy-engine/competitions/${competitionId}/explain-standings`)),

    // ── Feature 6: Athlete Career & Transfer Market Intelligence (13) ──────
    getAthleteCareerTimeline: (athleteId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/athlete-market/athletes/${athleteId}/career-timeline`)),
    getAthleteValuation: (athleteId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/athlete-market/athletes/${athleteId}/valuation`)),
    getAthleteContractExpiryAlerts: (athleteId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/athlete-market/athletes/${athleteId}/contract-expiry-alerts`)),
    getAthleteSalaryComparison: (athleteId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/athlete-market/athletes/${athleteId}/salary-comparison`)),
    createContractProposal: (body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/athlete-market/contract-proposals', body)),
    getContractProposal: (id: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/athlete-market/contract-proposals/${id}`)),
    checkTransferEligibility: (body: { athleteId: string; leagueId?: string }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/athlete-market/transfer-eligibility/check', body)),
    createTransferNegotiation: (body: { athleteId: string; fromClubId?: string; toClubId: string }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/athlete-market/transfer-negotiations', body)),
    getTransferNegotiation: (id: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/athlete-market/transfer-negotiations/${id}`)),
    submitTransferOffer: (negotiationId: string, body: { offeredByClubId: string; transferFee: number; proposedSalary: number; notes?: string }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/athlete-market/transfer-negotiations/${negotiationId}/offers`, body)),
    getAthleteDemandAnalytics: (athleteId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord>>(`/api/v1/athlete-market/athletes/${athleteId}/demand-analytics`)),
    registerAthleteAgent: (body: { athleteId: string; agentUserId: string; commissionPercent?: number }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/athlete-market/agents', body)),
    listAgentAthletes: (agentId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/athlete-market/agents/${agentId}/athletes`)),
  };
}
