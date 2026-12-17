import type { AxiosInstance } from 'axios';
import type { ApiResponse, GenericRecord } from '../../types/common';
import { unwrap } from '../http';

export function createPlatformApi(http: AxiosInstance) {
  return {
    listFanPosts: () => unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/platform/fan/posts')),
    createFanPost: (body: { targetType?: string; title?: string; content: string }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/platform/fan/posts', body)),
    toggleFanLike: (targetType: string, targetId: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/platform/fan/likes/${targetType}/${targetId}`)),
    listFanPolls: () => unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/platform/fan/polls')),
    voteFanPoll: (pollId: string, option: string) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/platform/fan/polls/${pollId}/vote`, { option })),
    listProducts: () => unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/platform/merch/products')),
    createProduct: (body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/platform/merch/products', body)),
    placeMerchOrder: (variantId: string, quantity: number) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/platform/merch/orders', { variantId, quantity })),
    listNews: () => unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/platform/news')),
    createNews: (body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/platform/news', body)),
    listBudgets: () => unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/platform/finance/budgets')),
    createBudget: (body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/platform/finance/budgets', body)),
    listExpenses: () => unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/platform/finance/expenses')),
    submitExpense: (body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/platform/finance/expenses', body)),
    listTrainingSessions: (teamId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/platform/training/teams/${teamId}/sessions`)),
    createTrainingSession: (body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/platform/training/sessions', body)),
    listAcademyPrograms: () => unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/platform/academy/programs')),
    listEquipment: () => unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/platform/equipment')),
    listTravelPlans: (teamId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/platform/travel/teams/${teamId}`)),
    listVolunteers: () => unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/platform/volunteers')),
    submitRefereeEvaluation: (matchId: string, body: GenericRecord) =>
      unwrap(http.post<ApiResponse<GenericRecord>>(`/api/v1/platform/matches/${matchId}/referee-evaluations`, body)),
    listFantasyLeagues: () => unwrap(http.get<ApiResponse<GenericRecord[]>>('/api/v1/platform/fantasy/leagues')),
    createFantasyLeague: (body: { competitionId: string; name: string; visibility?: string }) =>
      unwrap(http.post<ApiResponse<GenericRecord>>('/api/v1/platform/fantasy/leagues', body)),
    getFantasyLeaderboard: (fantasyLeagueId: string) =>
      unwrap(http.get<ApiResponse<GenericRecord[]>>(`/api/v1/platform/fantasy/leagues/${fantasyLeagueId}/leaderboard`)),
  };
}
