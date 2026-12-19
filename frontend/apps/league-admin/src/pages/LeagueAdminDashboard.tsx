import React, { useCallback, useEffect, useState } from 'react';
import { Calendar, CheckCircle2, ClipboardCheck, MapPin, Trophy, Users } from 'lucide-react';
import {
  ApiClientError,
  BarTrendChart,
  DonutDistributionChart,
  EnterprisePageHeader,
  GenericRecord,
  StatCard,
  useAuth,
} from '@leaguenex/shared';

export function LeagueAdminDashboard() {
  const { api } = useAuth();
  const [leagueCount, setLeagueCount] = useState(0);
  const [compCount, setCompCount] = useState(0);
  const [venueCount, setVenueCount] = useState(0);
  const [fixtureCount, setFixtureCount] = useState(0);
  const [matchSummary, setMatchSummary] = useState<GenericRecord>({});
  const [regSummary, setRegSummary] = useState<GenericRecord>({});
  const [transferSummary, setTransferSummary] = useState<GenericRecord>({});
  const [error, setError] = useState<string | null>(null);

  const load = useCallback(async () => {
    setError(null);
    try {
      const [leagues, comps, venues, fixtures, matches, regs, transfers] = await Promise.all([
        api.league.listLeagues({ page: 0, size: 1 }),
        api.compVenueFixture.listCompetitions({ page: 0, size: 1 }),
        api.compVenueFixture.listVenues({ page: 0, size: 1 }),
        api.compVenueFixture.listFixtures({ page: 0, size: 1 }),
        api.disciplineNotifyAnalytics.getMatchesSummaryAnalytics(),
        api.disciplineNotifyAnalytics.getRegistrationsSummaryAnalytics(),
        api.disciplineNotifyAnalytics.getTransfersSummaryAnalytics(),
      ]);
      setLeagueCount(leagues.totalElements ?? 0);
      setCompCount(comps.totalElements ?? 0);
      setVenueCount(venues.totalElements ?? 0);
      setFixtureCount(fixtures.totalElements ?? 0);
      setMatchSummary(matches || {});
      setRegSummary(regs || {});
      setTransferSummary(transfers || {});
    } catch (err) {
      setError(err instanceof ApiClientError ? err.message : 'Unable to load league analytics');
    }
  }, [api]);

  useEffect(() => {
    void load();
  }, [load]);

  const totalMatches = Number(matchSummary.total_matches ?? matchSummary.totalMatches ?? 0);
  const completedMatches = Number(matchSummary.completed_matches ?? matchSummary.completedMatches ?? 0);
  const pendingRegs = Number(regSummary.pending_count ?? regSummary.pendingCount ?? 0);
  const pendingTransfers = Number(transferSummary.pending_transfers ?? transferSummary.pendingTransfers ?? 0);

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 18 }}>
      {error && <div className="lx-alert lx-alert-error">{error}</div>}

      <div className="lx-kpi-grid">
        <StatCard label="Managed Leagues" value={leagueCount} icon={<Trophy size={18} />} tone="emerald" />
        <StatCard label="Competitions" value={compCount} icon={<CheckCircle2 size={18} />} tone="blue" />
        <StatCard label="Scheduled Fixtures" value={fixtureCount} icon={<Calendar size={18} />} tone="amber" />
        <StatCard label="Active Venues" value={venueCount} icon={<MapPin size={18} />} tone="cyan" />
        <StatCard label="Matches Tracked" value={totalMatches} icon={<ClipboardCheck size={18} />} tone="violet" />
        <StatCard label="Pending Registrations" value={pendingRegs} icon={<Users size={18} />} tone="orange" />
        <StatCard label="Pending Transfers" value={pendingTransfers} icon={<Users size={18} />} tone="rose" />
        <StatCard label="Completed Matches" value={completedMatches} icon={<CheckCircle2 size={18} />} tone="slate" />
      </div>

      <div className="lx-grid-2">
        <BarTrendChart
          title="League Operations Volume"
          items={[
            { label: 'Leagues', value: leagueCount, color: '#16a34a' },
            { label: 'Comps', value: compCount, color: '#2563eb' },
            { label: 'Fixtures', value: fixtureCount, color: '#d97706' },
            { label: 'Venues', value: venueCount, color: '#0891b2' },
            { label: 'Matches', value: totalMatches, color: '#9333ea' },
          ]}
        />
        <DonutDistributionChart
          title="Approvals & Match Completion"
          segments={[
            { label: 'Completed Matches', value: completedMatches, color: '#16a34a' },
            { label: 'Pending Registrations', value: pendingRegs, color: '#f59e0b' },
            { label: 'Pending Transfers', value: pendingTransfers, color: '#ef4444' },
          ]}
        />
      </div>
    </div>
  );
}
