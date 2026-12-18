import type { AxiosInstance } from 'axios';
import { unwrap } from '../http';

export function createFanEngagementApi(http: AxiosInstance) {
  return {
    getMyLoyalty: () => unwrap<Record<string, unknown>>(http.get('/api/v1/fan-engagement/loyalty/me')),
    redeemPoints: (body: { points: number; reason?: string }) =>
      unwrap<Record<string, unknown>>(http.post('/api/v1/fan-engagement/loyalty/redeem', body)),
    listContests: () => unwrap<Array<Record<string, unknown>>>(http.get('/api/v1/fan-engagement/predictions/contests')),
    submitPrediction: (contestId: string, body: { predictedWinner: 'HOME' | 'AWAY' | 'DRAW'; predictedHomeScore?: number; predictedAwayScore?: number }) =>
      unwrap<Record<string, unknown>>(http.post(`/api/v1/fan-engagement/predictions/contests/${contestId}/entries`, body)),
    getLeaderboard: () => unwrap<Array<Record<string, unknown>>>(http.get('/api/v1/fan-engagement/predictions/leaderboard')),
    listCommunities: () => unwrap<Array<Record<string, unknown>>>(http.get('/api/v1/fan-engagement/communities')),
    listCommunityPosts: (communityId: string) =>
      unwrap<Array<Record<string, unknown>>>(http.get(`/api/v1/fan-engagement/communities/${communityId}/posts`)),
    createCommunityPost: (communityId: string, body: { title: string; body: string }) =>
      unwrap<Record<string, unknown>>(http.post(`/api/v1/fan-engagement/communities/${communityId}/posts`, body)),
  };
}
