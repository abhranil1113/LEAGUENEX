import React, { useCallback, useEffect, useState } from 'react';
import { Activity, Building2, Database, FileWarning, RefreshCw, ShieldCheck, Trophy, Users } from 'lucide-react';
import {
  ApiClientError,
  BarTrendChart,
  DonutDistributionChart,
  EnterprisePageHeader,
  GenericRecord,
  StatCard,
  useAuth,
} from '@leaguenex/shared';

export function SuperAdminDashboard() {
  const { api } = useAuth();
  const [dashboard, setDashboard] = useState<GenericRecord>({});
  const [topAthletes, setTopAthletes] = useState<GenericRecord[]>([]);
  const [topTeams, setTopTeams] = useState<GenericRecord[]>([]);
  const [disciplineSummary, setDisciplineSummary] = useState<GenericRecord>({});
  const [outboxPending, setOutboxPending] = useState(0);
  const [dlqUnresolved, setDlqUnresolved] = useState(0);
  const [userCount, setUserCount] = useState(0);
  const [orgCount, setOrgCount] = useState(0);
  const [sportCount, setSportCount] = useState(0);
  const [fromDate, setFromDate] = useState('');
  const [toDate, setToDate] = useState('');
  const [statusMsg, setStatusMsg] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  const load = useCallback(async () => {
    setError(null);
    try {
      const [dash, users, orgs, sports, outbox, dlq, athletesAnalytics, teamsAnalytics, discAnalytics] = await Promise.all([
        api.disciplineNotifyAnalytics.getAnalyticsDashboard({
          from: fromDate ? new Date(fromDate).toISOString() : undefined,
          to: toDate ? new Date(toDate).toISOString() : undefined,
        }),
        api.identity.listUsers({ page: 0, size: 1 }),
        api.orgSport.listOrganizations({ page: 0, size: 1 }),
        api.orgSport.listSports(),
        api.ops.listOutboxEvents({ status: 'FAILED', page: 0, size: 1 }),
        api.ops.listDeadLetters({ resolved: false, page: 0, size: 1 }),
        api.disciplineNotifyAnalytics.getTopAthletesAnalytics({ limit: 5 }).catch(() => []),
        api.disciplineNotifyAnalytics.getTopTeamsAnalytics({ limit: 5 }).catch(() => []),
        api.disciplineNotifyAnalytics.getDisciplineSummaryAnalytics().catch(() => ({})),
      ]);
      setDashboard(dash || {});
      setUserCount(users.totalElements ?? 0);
      setOrgCount(orgs.totalElements ?? 0);
      setSportCount(sports?.length ?? 0);
      setOutboxPending(outbox.totalElements ?? 0);
      setDlqUnresolved(dlq.totalElements ?? 0);
      setTopAthletes(Array.isArray(athletesAnalytics) ? athletesAnalytics : []);
      setTopTeams(Array.isArray(teamsAnalytics) ? teamsAnalytics : []);
      setDisciplineSummary(discAnalytics || {});
    } catch (err) {
      setError(err instanceof ApiClientError ? err.message : 'Unable to load platform dashboard');
    }
  }, [api, fromDate, toDate]);

  useEffect(() => {
    void load();
  }, [load]);

  const activeLeagues = Number(dashboard.active_leagues ?? dashboard.activeLeagues ?? 0);
  const activeCompetitions = Number(dashboard.active_competitions ?? 0);
  const totalMatches = Number(dashboard.total_matches ?? dashboard.totalMatches ?? 0);
  const pendingTransfers = Number(dashboard.pending_transfers ?? dashboard.pendingTransfers ?? 0);

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 18 }}>
      {statusMsg && <div className="lx-alert lx-alert-success">{statusMsg}</div>}
      {error && <div className="lx-alert lx-alert-error">{error}</div>}

      <div className="lx-filter-bar">
        <strong style={{ fontSize: 13 }}>Period Filter:</strong>
        <input type="date" className="lx-input" style={{ maxWidth: 165 }} value={fromDate} onChange={(e) => setFromDate(e.target.value)} />
        <input type="date" className="lx-input" style={{ maxWidth: 165 }} value={toDate} onChange={(e) => setToDate(e.target.value)} />
        <button type="button" className="lx-btn lx-btn-outline" onClick={() => void load()}>Apply</button>
        <button
          type="button"
          className="lx-btn lx-btn-gold"
          onClick={async () => {
            try {
              await api.disciplineNotifyAnalytics.refreshAnalyticsSnapshots(`snap-${Date.now()}`);
              setStatusMsg('Analytics snapshots refreshed');
              await load();
            } catch (err) {
              setError(err instanceof ApiClientError ? err.message : 'Snapshot refresh failed');
            }
          }}
        >
          <RefreshCw size={14} /> Refresh Snapshots
        </button>
      </div>

      <div className="lx-kpi-grid">
        <StatCard label="Platform Users" value={userCount} icon={<Users size={18} />} tone="emerald" />
        <StatCard label="Organizations" value={orgCount} icon={<Building2 size={18} />} tone="blue" />
        <StatCard label="Active Leagues" value={activeLeagues} icon={<Trophy size={18} />} tone="amber" />
        <StatCard label="Configured Sports" value={sportCount} icon={<ShieldCheck size={18} />} tone="cyan" />
        <StatCard label="Matches Recorded" value={totalMatches} icon={<Activity size={18} />} tone="violet" />
        <StatCard label="Pending Transfers" value={pendingTransfers} icon={<Database size={18} />} tone="orange" />
        <StatCard label="Failed Outbox Events" value={outboxPending} icon={<FileWarning size={18} />} tone="rose" />
        <StatCard label="Unresolved Dead Letters" value={dlqUnresolved} icon={<FileWarning size={18} />} tone="slate" />
      </div>

      <div className="lx-card">
        <h3 style={{ marginTop: 0, fontSize: 16 }}>Platform Operational Summary</h3>
        <div className="lx-grid-2">
          <div style={{ background: '#f8fafc', padding: 14, borderRadius: 10 }}>
            <strong>Tenant & Identity Posture</strong>
            <div className="lx-muted" style={{ marginTop: 6 }}>
              Users: {userCount} • Organizations: {orgCount} • Sports: {sportCount}
            </div>
          </div>
          <div style={{ background: '#f8fafc', padding: 14, borderRadius: 10 }}>
            <strong>Event Pipeline Health</strong>
            <div className="lx-muted" style={{ marginTop: 6 }}>
              Active Competitions: {activeCompetitions} • Total Matches: {totalMatches} • Failed Outbox: {outboxPending} • Unresolved DLQ: {dlqUnresolved}
            </div>
          </div>
        </div>
      </div>

      <div className="lx-grid-2">
        <BarTrendChart
          title="Platform Entity Volume"
          items={[
            { label: 'Users', value: userCount, color: '#16a34a' },
            { label: 'Orgs', value: orgCount, color: '#2563eb' },
            { label: 'Leagues', value: activeLeagues, color: '#d97706' },
            { label: 'Matches', value: totalMatches, color: '#9333ea' },
            { label: 'Transfers', value: pendingTransfers, color: '#ea580c' },
          ]}
        />
        <DonutDistributionChart
          title="Pipeline Status Breakdown"
          segments={[
            { label: 'Active Competitions', value: activeCompetitions, color: '#16a34a' },
            { label: 'Pending Transfers', value: pendingTransfers, color: '#f59e0b' },
            { label: 'Failed Outbox', value: outboxPending, color: '#ef4444' },
            { label: 'Unresolved DLQ', value: dlqUnresolved, color: '#64748b' },
          ]}
        />
      </div>

      <div className="lx-grid-2">
        <div className="lx-card">
          <h4 style={{ marginTop: 0 }}>Top Athletes & Teams Snapshot</h4>
          <div className="lx-muted" style={{ fontSize: 13 }}>
            Top Athletes tracked: {topAthletes.length} • Top Teams tracked: {topTeams.length}
          </div>
          {topAthletes.slice(0, 3).map((a, idx) => (
            <div key={String(a.athleteId || idx)} style={{ fontSize: 12, paddingTop: 6 }}>
              Athlete {String(a.athleteName || a.athleteId || idx + 1)} — Score: {String(a.score ?? a.totalPoints ?? 0)}
            </div>
          ))}
          {topTeams.slice(0, 3).map((t, idx) => (
            <div key={String(t.teamId || idx)} style={{ fontSize: 12, paddingTop: 6 }}>
              Team {String(t.teamName || t.teamId || idx + 1)} — Points: {String(t.points ?? t.wins ?? 0)}
            </div>
          ))}
        </div>
        <div className="lx-card">
          <h4 style={{ marginTop: 0 }}>Platform Discipline Summary</h4>
          <div className="lx-muted" style={{ fontSize: 13 }}>
            Total Cases: {String(disciplineSummary.totalCases ?? disciplineSummary.total_cases ?? 0)} • Active Suspensions:{' '}
            {String(disciplineSummary.activeSuspensions ?? disciplineSummary.active_suspensions ?? 0)}
          </div>
        </div>
      </div>
    </div>
  );
}
