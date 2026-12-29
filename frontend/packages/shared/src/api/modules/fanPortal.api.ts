import type { AxiosInstance } from 'axios';
import { unwrap } from '../http';

export function createFanPortalApi(http: AxiosInstance) {
  return {
    register: (body: {
      firstName: string;
      lastName: string;
      email: string;
      password: string;
      displayName?: string;
    }) => unwrap<Record<string, unknown>>(http.post('/api/v1/fan-portal/auth/register', body)),

    verifyEmail: (body: { token: string }) =>
      unwrap<Record<string, unknown>>(http.post('/api/v1/fan-portal/auth/verify-email', body)),

    getProfile: () => unwrap<Record<string, unknown>>(http.get('/api/v1/fan-portal/me')),

    updateProfile: (body: {
      fullName?: string;
      displayName?: string;
      favoriteSport?: string;
      country?: string;
      bio?: string;
    }) => unwrap<Record<string, unknown>>(http.put('/api/v1/fan-portal/me', body)),

    changePassword: (body: { currentPassword: string; newPassword: string }) =>
      unwrap<Record<string, unknown>>(http.post('/api/v1/fan-portal/me/change-password', body)),

    deactivateAccount: () => unwrap<Record<string, unknown>>(http.delete('/api/v1/fan-portal/me')),

    getDashboard: () => unwrap<Record<string, unknown>>(http.get('/api/v1/fan-portal/dashboard')),

    followTarget: (body: { targetType: 'CLUB' | 'TEAM' | 'ATHLETE'; targetId: string }) =>
      unwrap<Record<string, unknown>>(http.post('/api/v1/fan-portal/follows', body)),

    unfollowTarget: (targetType: 'CLUB' | 'TEAM' | 'ATHLETE', targetId: string) =>
      unwrap<Record<string, unknown>>(http.delete(`/api/v1/fan-portal/follows/${targetType}/${targetId}`)),

    listPublicPolls: (params?: { status?: string; matchId?: string; page?: number; size?: number }) => {
      const qs = new URLSearchParams();
      if (params?.status) qs.set('status', params.status);
      if (params?.matchId) qs.set('matchId', params.matchId);
      if (params?.page !== undefined) qs.set('page', String(params.page));
      if (params?.size !== undefined) qs.set('size', String(params.size));
      const q = qs.toString();
      return unwrap<Array<Record<string, unknown>> | Record<string, unknown>>(http.get(`/api/v1/fan-portal/public/polls${q ? `?${q}` : ''}`));
    },

    getPublicPoll: (pollId: string) =>
      unwrap<Record<string, unknown>>(http.get(`/api/v1/fan-portal/public/polls/${pollId}`)),

    votePoll: (pollId: string, body: { optionId: string; questionId: string }) =>
      unwrap<Record<string, unknown>>(http.post(`/api/v1/fan-portal/polls/${pollId}/vote`, [body])),

    getPublicPollResults: (pollId: string) =>
      unwrap<Record<string, unknown>>(http.get(`/api/v1/fan-portal/public/polls/${pollId}/results`)),

    listPublicMatches: (params?: { status?: string; competitionId?: string; page?: number; size?: number }) => {
      const qs = new URLSearchParams();
      if (params?.status) qs.set('status', params.status);
      if (params?.competitionId) qs.set('competitionId', params.competitionId);
      if (params?.page !== undefined) qs.set('page', String(params.page));
      if (params?.size !== undefined) qs.set('size', String(params.size));
      const q = qs.toString();
      return unwrap<Record<string, unknown>>(http.get(`/api/v1/fan-portal/public/matches${q ? `?${q}` : ''}`));
    },

    getPublicMatchDetail: (matchId: string) =>
      unwrap<Record<string, unknown>>(http.get(`/api/v1/fan-portal/public/matches/${matchId}`)),

    listPublicCompetitions: (params?: { page?: number; size?: number }) => {
      const qs = new URLSearchParams();
      if (params?.page !== undefined) qs.set('page', String(params.page));
      if (params?.size !== undefined) qs.set('size', String(params.size));
      const q = qs.toString();
      return unwrap<Record<string, unknown>>(http.get(`/api/v1/fan-portal/public/competitions${q ? `?${q}` : ''}`));
    },

    listPublicClubs: (params?: { page?: number; size?: number }) => {
      const qs = new URLSearchParams();
      if (params?.page !== undefined) qs.set('page', String(params.page));
      if (params?.size !== undefined) qs.set('size', String(params.size));
      const q = qs.toString();
      return unwrap<Record<string, unknown>>(http.get(`/api/v1/fan-portal/public/clubs${q ? `?${q}` : ''}`));
    },

    listPublicTeams: (params?: { clubId?: string; page?: number; size?: number }) => {
      const qs = new URLSearchParams();
      if (params?.clubId) qs.set('clubId', params.clubId);
      if (params?.page !== undefined) qs.set('page', String(params.page));
      if (params?.size !== undefined) qs.set('size', String(params.size));
      const q = qs.toString();
      return unwrap<Record<string, unknown>>(http.get(`/api/v1/fan-portal/public/teams${q ? `?${q}` : ''}`));
    },

    listPublicAthletes: (params?: { teamId?: string; page?: number; size?: number }) => {
      const qs = new URLSearchParams();
      if (params?.teamId) qs.set('teamId', params.teamId);
      if (params?.page !== undefined) qs.set('page', String(params.page));
      if (params?.size !== undefined) qs.set('size', String(params.size));
      const q = qs.toString();
      return unwrap<Record<string, unknown>>(http.get(`/api/v1/fan-portal/public/athletes${q ? `?${q}` : ''}`));
    },

    listPublicAnnouncements: (params?: { page?: number; size?: number }) => {
      const qs = new URLSearchParams();
      if (params?.page !== undefined) qs.set('page', String(params.page));
      if (params?.size !== undefined) qs.set('size', String(params.size));
      const q = qs.toString();
      return unwrap<Record<string, unknown>>(http.get(`/api/v1/fan-portal/public/announcements${q ? `?${q}` : ''}`));
    },

    createAdminPoll: (body: {
      title: string;
      description?: string;
      matchId?: string;
      status?: string;
      opensAt?: string;
      closesAt?: string;
      questions?: Array<{ questionText?: string; prompt?: string; questionType?: string; options: string[] }>;
      options?: string[];
    }) => unwrap<Record<string, unknown>>(http.post('/api/v1/admin/fan-polls', body)),

    updateAdminPollStatus: (pollId: string, body: { status: string }) =>
      unwrap<Record<string, unknown>>(http.patch(`/api/v1/admin/fan-polls/${pollId}`, body)),

    getAdminPollVoters: (pollId: string) =>
      unwrap<Record<string, unknown>>(http.get(`/api/v1/admin/fan-polls/${pollId}/voters`)),

    adminListFans: (params?: {
      search?: string;
      status?: string;
      sortBy?: string;
      sortDir?: 'ASC' | 'DESC';
      page?: number;
      size?: number;
    }) => {
      const qs = new URLSearchParams();
      if (params?.search) qs.set('search', params.search);
      if (params?.status) qs.set('status', params.status);
      if (params?.sortBy) qs.set('sortBy', params.sortBy);
      if (params?.sortDir) qs.set('sortDir', params.sortDir);
      if (params?.page !== undefined) qs.set('page', String(params.page));
      if (params?.size !== undefined) qs.set('size', String(params.size));
      const q = qs.toString();
      return unwrap<Record<string, unknown>>(http.get(`/api/v1/admin/fans${q ? `?${q}` : ''}`));
    },

    adminGetFanStats: () => unwrap<Record<string, unknown>>(http.get('/api/v1/admin/fans/stats')),

    adminGetFanDetail: (fanUserId: string) =>
      unwrap<Record<string, unknown>>(http.get(`/api/v1/admin/fans/${fanUserId}`)),

    adminUpdateFanStatus: (fanUserId: string, body: { status: 'ACTIVE' | 'SUSPENDED' | 'INACTIVE' | 'DEACTIVATED'; reason?: string }) =>
      unwrap<Record<string, unknown>>(http.patch(`/api/v1/admin/fans/${fanUserId}/status`, body)),

    adminListFanAuditLogs: (limit?: number) =>
      unwrap<Array<Record<string, unknown>>>(http.get(`/api/v1/admin/fans/audit-logs${limit ? `?limit=${limit}` : ''}`)),

    adminExportFansReport: () =>
      unwrap<Array<Record<string, unknown>>>(http.get('/api/v1/admin/fans/export')),

    getWinPredictorMatches: (stage: 'UPCOMING' | 'LIVE' | 'COMPLETED') =>
      unwrap<Array<Record<string, unknown>>>(http.get(`/api/v1/fan-portal/public/win-predictor/matches?stage=${stage}`)),

    getWinPredictorMatch: (matchId: string) =>
      unwrap<Record<string, unknown>>(http.get(`/api/v1/fan-portal/public/win-predictor/matches/${matchId}`)),

    getWinPredictorIntelligence: (matchId: string) =>
      unwrap<Record<string, unknown>>(http.get(`/api/v1/fan-portal/public/win-predictor/matches/${matchId}/intelligence`)),

    listMyAchievements: () =>
      unwrap<Array<Record<string, unknown>>>(http.get('/api/v1/fan-portal/achievements')),

    createPrivateLeague: (body: { name: string; description?: string; competitionId?: string; visibility?: string; maxMembers?: number }) =>
      unwrap<Record<string, unknown>>(http.post('/api/v1/fan-portal/private-leagues', body)),

    listMyPrivateLeagues: () =>
      unwrap<Array<Record<string, unknown>>>(http.get('/api/v1/fan-portal/private-leagues')),

    joinPrivateLeague: (leagueId: string, inviteCode?: string) =>
      unwrap<Record<string, unknown>>(http.post(`/api/v1/fan-portal/private-leagues/${leagueId}/join`, { inviteCode })),

    leavePrivateLeague: (leagueId: string) =>
      unwrap<void>(http.delete(`/api/v1/fan-portal/private-leagues/${leagueId}/leave`)),

    revokePrivateLeagueInvite: (leagueId: string) =>
      unwrap<void>(http.post(`/api/v1/fan-portal/private-leagues/${leagueId}/revoke-invite`)),

    listPrivateLeagueMembers: (leagueId: string) =>
      unwrap<Array<Record<string, unknown>>>(http.get(`/api/v1/fan-portal/private-leagues/${leagueId}/members`)),

    removePrivateLeagueMember: (leagueId: string, targetUserId: string) =>
      unwrap<void>(http.delete(`/api/v1/fan-portal/private-leagues/${leagueId}/members/${targetUserId}`)),

    getPrivateLeagueLeaderboard: (leagueId: string) =>
      unwrap<Array<Record<string, unknown>>>(http.get(`/api/v1/fan-portal/private-leagues/${leagueId}/leaderboard`)),

    claimReferral: (referrerUserId: string, referralCode: string) =>
      unwrap<Record<string, unknown>>(http.post('/api/v1/fan-portal/referrals/claim', { referrerUserId, referralCode })),

    getActivityTimeline: () =>
      unwrap<Array<Record<string, unknown>>>(http.get('/api/v1/fan-portal/activity-timeline')),
  };
}
