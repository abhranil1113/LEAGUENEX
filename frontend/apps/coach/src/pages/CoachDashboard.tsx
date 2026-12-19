import React, { useCallback, useEffect, useState } from 'react';
import { Calendar, ClipboardList, Radio, Users } from 'lucide-react';
import {
  BarTrendChart,
  DonutDistributionChart,
  EnterpriseKpiCard,
  EnterprisePageHeader,
  EnterprisePanel,
  GenericRecord,
  useAuth,
} from '@leaguenex/shared';

export function CoachDashboard() {
  const { user, api } = useAuth();
  const [teams, setTeams] = useState<GenericRecord[]>([]);
  const [fixtures, setFixtures] = useState<GenericRecord[]>([]);
  const [matches, setMatches] = useState<GenericRecord[]>([]);
  const [strategies, setStrategies] = useState<GenericRecord[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const [c, f, m, s] = await Promise.all([
        api.clubTeam.listClubs({ page: 0, size: 5 }).catch(() => ({ content: [] })),
        api.compVenueFixture.listFixtures({ page: 0, size: 10 }),
        api.fanPortal.listPublicMatches({ page: 0, size: 10 }).then((r: any) => ({ content: r.content || [] })),
        api.ops11.listStrategies().catch(() => []),
      ]);
      const clubId = c.content?.[0]?.id;
      if (clubId) {
        const t = await api.clubTeam.listClubTeams(String(clubId), { page: 0, size: 20 }).catch(() => ({ content: [] }));
        setTeams(t.content || []);
      } else {
        setTeams([]);
      }
      setFixtures(f.content || []);
      setMatches(m.content || []);
      setStrategies(s || []);
    } catch (e: any) {
      setError(e?.message || 'Failed to load coach dashboard');
    } finally {
      setLoading(false);
    }
  }, [api]);

  useEffect(() => { load(); }, [load]);

  return (
    <div style={{ display: 'grid', gap: 20 }}>
      <EnterprisePageHeader
        eyebrow="COACH PORTAL"
        title="Coach & Tactical Overview"
        subtitle={`Welcome back${user?.email ? `, ${user.email}` : ''}`}
      />

      {error && <div style={{ padding: 12, background: '#fef2f2', color: '#991b1b', borderRadius: 8 }}>{error}</div>}
      {loading && <div style={{ color: '#64748b', fontSize: 13 }}>Loading squad & match data...</div>}

      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))', gap: 16 }}>
        <EnterpriseKpiCard label="Assigned Teams" value={teams.length} hint="Active squads" icon={<Users size={18} />} tone="blue" />
        <EnterpriseKpiCard label="Upcoming Fixtures" value={fixtures.length} hint="Scheduled matches" icon={<Calendar size={18} />} tone="indigo" />
        <EnterpriseKpiCard label="Matches Tracked" value={matches.length} hint="Recent & live" icon={<Radio size={18} />} tone="emerald" />
        <EnterpriseKpiCard label="Tactical Strategies" value={strategies.length} hint="Saved formations" icon={<ClipboardList size={18} />} tone="amber" />
      </div>

      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(320px, 1fr))', gap: 16 }}>
        <EnterprisePanel title="Team & Match Activity">
          <BarTrendChart
            title="Workload"
            items={[
              { label: 'Teams', value: teams.length },
              { label: 'Fixtures', value: fixtures.length },
              { label: 'Matches', value: matches.length },
              { label: 'Strategies', value: strategies.length },
            ]}
          />
        </EnterprisePanel>

        <EnterprisePanel title="Match Status Breakdown">
          <DonutDistributionChart
            title="Matches"
            segments={[
              { label: 'Upcoming', value: fixtures.length, color: '#2563eb' },
              { label: 'Recorded', value: matches.length, color: '#059669' },
            ]}
          />
        </EnterprisePanel>
      </div>

      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(320px, 1fr))', gap: 16 }}>
        <EnterprisePanel title="Upcoming Fixtures">
          {fixtures.length === 0 ? <p style={{ color: '#64748b', fontSize: 13 }}>No upcoming fixtures.</p> : fixtures.slice(0, 6).map((f, i) => (
            <div key={String(f.id || i)} style={{ padding: '8px 0', borderBottom: '1px solid #f1f5f9', display: 'flex', justifyContent: 'space-between', fontSize: 13 }}>
              <span>{String(f.homeTeamName || 'Home')} vs {String(f.awayTeamName || 'Away')}</span>
              <span style={{ color: '#2563eb' }}>{String(f.status || 'SCHEDULED')}</span>
            </div>
          ))}
        </EnterprisePanel>

        <EnterprisePanel title="Saved Tactical Strategies">
          {strategies.length === 0 ? <p style={{ color: '#64748b', fontSize: 13 }}>No strategies saved yet.</p> : strategies.slice(0, 6).map((s, i) => (
            <div key={String(s.id || i)} style={{ padding: '8px 0', borderBottom: '1px solid #f1f5f9', fontSize: 13 }}>
              <strong>{String(s.title || 'Strategy')}</strong>
            </div>
          ))}
        </EnterprisePanel>
      </div>
    </div>
  );
}
