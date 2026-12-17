import React from 'react';
import { describe, it, expect, beforeEach, vi } from 'vitest';
import { render, screen, fireEvent } from '@testing-library/react';
import '@testing-library/jest-dom/vitest';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import {
  AuthProvider,
  createBrowserTokenStore,
  createHttpClient,
  createLeaguenexApi,
  DataTable,
  LeaguenexStompClient,
  LoginPage,
  NavGroup,
  PortalLayout,
  ProtectedRoute,
} from '../index';

function fakeJwt(permissions: string[]): string {
  const header = btoa(JSON.stringify({ alg: 'HS256', typ: 'JWT' }));
  const payload = btoa(JSON.stringify({ sub: '11111111-1111-1111-1111-111111111111', permissions }));
  return `${header}.${payload}.sig`;
}

describe('LEAGUENEX Shared Frontend Architecture', () => {
  beforeEach(() => {
    localStorage.clear();
  });

  it('creates all 11 typed API client modules cleanly', () => {
    const store = createBrowserTokenStore('test_prefix');
    const http = createHttpClient(store, vi.fn(), 'http://localhost:8080');
    const api = createLeaguenexApi(http);

    expect(typeof api.auth.login).toBe('function');
    expect(typeof api.identity.listUsers).toBe('function');
    expect(typeof api.orgSport.listSports).toBe('function');
    expect(typeof api.orgSport.listOrganizations).toBe('function');
    expect(typeof api.league.createLeague).toBe('function');
    expect(typeof api.clubTeam.listClubs).toBe('function');
    expect(typeof api.athlete.getMyAthleteProfile).toBe('function');
    expect(typeof api.regContractTransfer.createTransfer).toBe('function');
    expect(typeof api.compVenueFixture.listCompetitions).toBe('function');
    expect(typeof api.matchStandings.recordMatchEvent).toBe('function');
    expect(typeof api.disciplineNotifyAnalytics.getAnalyticsDashboard).toBe('function');
    expect(typeof api.ops.search).toBe('function');
    expect(typeof api.ops.uploadFile).toBe('function');
    expect(typeof api.ops.getCountries).toBe('function');
  });

  it('redirects unauthenticated requests to /login', () => {
    render(
      <AuthProvider requiredRole="SUPER_ADMIN" storagePrefix="lx_test_unauth">
        <MemoryRouter initialEntries={['/']}>
          <Routes>
            <Route path="/login" element={<LoginPage branding={{ appName: 'LEAGUENEX', subtitle: 'Admin', accentColor: '#f59e0b', logoText: 'LX' }} />} />
            <Route path="/" element={<ProtectedRoute><div>Secret Dashboard</div></ProtectedRoute>} />
          </Routes>
        </MemoryRouter>
      </AuthProvider>
    );

    expect(screen.getByText('Sign In')).toBeInTheDocument();
    expect(screen.queryByText('Secret Dashboard')).not.toBeInTheDocument();
  });

  it('blocks access when signed-in user lacks required portal role', () => {
    const store = createBrowserTokenStore('lx_test_wrong_role');
    store.setTokens({
      accessToken: fakeJwt(['ATHLETE_READ']),
      refreshToken: 'ref-1',
      user: {
        id: '11111111-1111-1111-1111-111111111111',
        email: 'player@leaguenex.local',
        firstName: 'Virat',
        lastName: 'Player',
        status: 'ACTIVE',
        roles: ['ATHLETE'],
      },
    });

    render(
      <AuthProvider requiredRole="SUPER_ADMIN" storagePrefix="lx_test_wrong_role">
        <MemoryRouter initialEntries={['/']}>
          <Routes>
            <Route path="/" element={<ProtectedRoute><div>Super Admin Area</div></ProtectedRoute>} />
          </Routes>
        </MemoryRouter>
      </AuthProvider>
    );

    expect(screen.getByText('Role Access Restricted')).toBeInTheDocument();
    expect(screen.queryByText('Super Admin Area')).not.toBeInTheDocument();
  });

  it('renders collapsible sidebar groups and filters nav items by permission', () => {
    const store = createBrowserTokenStore('lx_test_nav');
    store.setTokens({
      accessToken: fakeJwt(['LEAGUE_READ']),
      refreshToken: 'ref-2',
      user: {
        id: '11111111-1111-1111-1111-111111111111',
        email: 'admin@leaguenex.local',
        firstName: 'League',
        lastName: 'Admin',
        status: 'ACTIVE',
        roles: ['LEAGUE_ADMIN'],
      },
    });

    const groups: NavGroup[] = [
      {
        id: 'main',
        title: 'MAIN',
        defaultOpen: true,
        items: [{ to: '/', label: 'Dashboard', icon: <span>D</span> }],
      },
      {
        id: 'restricted',
        title: 'SYSTEM',
        defaultOpen: true,
        items: [
          { to: '/leagues', label: 'Leagues', icon: <span>L</span>, permission: 'LEAGUE_READ' },
          { to: '/settings', label: 'Secret Settings', icon: <span>S</span>, permission: 'IDENTITY_MANAGE' },
        ],
      },
    ];

    render(
      <AuthProvider requiredRole="LEAGUE_ADMIN" storagePrefix="lx_test_nav">
        <MemoryRouter initialEntries={['/']}>
          <PortalLayout branding={{ appName: 'LEAGUENEX', subtitle: 'League Portal', accentColor: '#2563eb', logoText: 'LG' }} groups={groups}>
            <div>Body Content</div>
          </PortalLayout>
        </MemoryRouter>
      </AuthProvider>
    );

    expect(screen.getByText('Leagues')).toBeInTheDocument();
    expect(screen.queryByText('Secret Settings')).not.toBeInTheDocument();

    const mainBtn = screen.getByRole('button', { name: /MAIN/i });
    fireEvent.click(mainBtn);
    expect(screen.queryByText('Dashboard', { selector: '.lx-nav-link span' })).not.toBeInTheDocument();
  });

  it('renders DataTable pagination and empty state', () => {
    const onPage = vi.fn();
    render(
      <DataTable
        rows={[]}
        keyExtractor={(_, idx) => String(idx)}
        columns={[{ key: 'name', header: 'Name', render: () => null }]}
        page={0}
        totalPages={3}
        onPageChange={onPage}
        emptyText="No teams found"
      />
    );

    expect(screen.getByText('No teams found')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: /Next/i }));
    expect(onPage).toHaveBeenCalledWith(1);
  });

  it('does not attach stale Bearer token to public login/register requests but attaches to protected requests', async () => {
    const store = createBrowserTokenStore('lx_test_stale');
    store.setTokens({
      accessToken: fakeJwt(['ATHLETE_READ']),
      refreshToken: 'stale-ref',
      user: {
        id: '11111111-1111-1111-1111-111111111111',
        email: 'a@b.com',
        firstName: 'A',
        lastName: 'B',
        status: 'ACTIVE',
        roles: ['ATHLETE'],
      },
    });
    const http = createHttpClient(store, vi.fn(), 'http://localhost:8080');
    const seenAuth: Record<string, unknown> = {};
    http.defaults.adapter = async (config) => {
      seenAuth[config.url || ''] = config.headers?.Authorization;
      return { data: { success: true, data: {} }, status: 200, statusText: 'OK', headers: {}, config };
    };

    await http.post('/api/v1/auth/login', { email: 'a@b.com', password: 'x' });
    await http.post('/api/v1/auth/register', { email: 'a@b.com', password: 'x', firstName: 'A', lastName: 'B' });
    await http.get('/api/v1/lookups/countries');
    await http.get('/api/v1/auth/me');

    expect(seenAuth['/api/v1/auth/login']).toBeUndefined();
    expect(seenAuth['/api/v1/auth/register']).toBeUndefined();
    expect(seenAuth['/api/v1/lookups/countries']).toBeUndefined();
    expect(String(seenAuth['/api/v1/auth/me'])).toMatch(/^Bearer /);
  });

  it('queues STOMP subscriptions cleanly before connection and cleans up on unsubscribe', () => {
    const stomp = new LeaguenexStompClient();
    const unsub = stomp.subscribeMatch('11111111-1111-1111-1111-111111111111', vi.fn());
    expect(typeof unsub).toBe('function');
    unsub();
    stomp.disconnect();
  });

  it('invokes newly integrated domain workflow endpoints with expected HTTP methods and paths', async () => {
    const store = createBrowserTokenStore('test_workflow_prefix');
    const http = createHttpClient(store, vi.fn(), 'http://localhost:8080');
    const calls: Array<{ method: string; url: string }> = [];
    http.defaults.adapter = async (config) => {
      calls.push({ method: (config.method || 'GET').toUpperCase(), url: config.url || '' });
      return { data: { success: true, data: {} }, status: 200, statusText: 'OK', headers: {}, config };
    };
    const api = createLeaguenexApi(http);

    await api.identity.replaceRolePermissions('COACH', ['MATCH_READ']);
    await api.league.createTransferWindow('lg-1', {
      name: 'Summer',
      windowType: 'PRIMARY',
      opensAt: '2026-06-01T00:00:00Z',
      closesAt: '2026-08-31T23:59:59Z',
    });
    await api.compVenueFixture.checkFixtureConflicts({ competitionId: 'comp-1' });
    await api.matchStandings.reconcileMatchResult('m-1');
    await api.disciplineNotifyAnalytics.decideAppeal('ap-1', { decision: 'UPHELD' });
    await api.regContractTransfer.bulkApproveRegistrations(['r-1', 'r-2']);

    expect(calls).toEqual([
      { method: 'PUT', url: '/api/v1/roles/COACH/permissions' },
      { method: 'POST', url: '/api/v1/leagues/lg-1/transfer-windows' },
      { method: 'POST', url: '/api/v1/fixtures/check-conflicts' },
      { method: 'POST', url: '/api/v1/matches/m-1/result/reconcile' },
      { method: 'PATCH', url: '/api/v1/discipline/appeals/ap-1/decision' },
      { method: 'POST', url: '/api/v1/registrations/bulk-approve' },
    ]);
  });

  it('registers user notification subscription once and cleans up on unsubscribe', () => {
    const stomp = new LeaguenexStompClient();
    const handler = vi.fn();
    const unsub = stomp.subscribeUserNotifications(handler);
    expect(typeof unsub).toBe('function');
    unsub();
    stomp.disconnect();
  });
});
