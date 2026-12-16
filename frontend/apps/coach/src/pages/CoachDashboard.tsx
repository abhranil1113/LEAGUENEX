import React, { useCallback, useEffect, useState } from 'react';
import { Calendar, ClipboardList, Radio, Shield, Users } from 'lucide-react';
import {
  ApiClientError,
  BarTrendChart,
  DataTable,
  GenericRecord,
  StatCard,
  StatusBadge,
  useAuth,
} from '@leaguenex/shared';

export function CoachDashboard() {
  const { api } = useAuth();
  const [clubs, setClubs] = useState(0);
  const [athletes, setAthletes] = useState(0);
  const [fixtures, setFixtures] = useState<GenericRecord[]>([]);
  const [matches, setMatches] = useState<GenericRecord[]>([]);
  const [error, setError] = useState<string | null>(null);

  const load = useCallback(async () => {
    setError(null);
    try {
      const [c, a, m] = await Promise.all([
        api.clubTeam.listClubs({ page: 0, size: 10 }),
        api.athlete.listAthletes({ page: 0, size: 1 }),
        api.matchStandings.listMatches({ page: 0, size: 10 }),
      ]);
      setClubs(c.totalElements ?? 0);
      setAthletes(a.totalElements ?? 0);
      setMatches(m.content || []);
    } catch (err) {
      setError(err instanceof ApiClientError ? err.message : 'Unable to load coach dashboard');
    }
    try {
      const f = await api.compVenueFixture.listFixtures({ page: 0, size: 10 });
      setFixtures(f.content || []);
    } catch {
      // Fixture list requires LEAGUE_READ if assigned
    }
  }, [api]);

  useEffect(() => {
    void load();
  }, [load]);

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 18 }}>
      {error && <div className="lx-alert lx-alert-error">{error}</div>}

      <div className="lx-kpi-grid">
        <StatCard label="Accessible Clubs" value={clubs} icon={<Shield size={18} />} tone="emerald" />
        <StatCard label="Squad Athletes" value={athletes} icon={<Users size={18} />} tone="blue" />
        <StatCard label="Upcoming Fixtures" value={fixtures.length} icon={<Calendar size={18} />} tone="amber" />
        <StatCard label="Recent Matches" value={matches.length} icon={<Radio size={18} />} tone="violet" />
      </div>

      <div className="lx-grid-2">
        <BarTrendChart
          title="Coaching Operations Overview"
          items={[
            { label: 'Clubs', value: clubs, color: '#16a34a' },
            { label: 'Athletes', value: athletes, color: '#2563eb' },
            { label: 'Fixtures', value: fixtures.length, color: '#d97706' },
            { label: 'Matches', value: matches.length, color: '#9333ea' },
          ]}
        />
        <div className="lx-card">
          <h3 style={{ marginTop: 0 }}>Recent Match Status</h3>
          <DataTable
            rows={matches}
            keyExtractor={(r) => String(r.id)}
            columns={[
              { key: 'id', header: 'Match', render: (r) => <ClipboardList size={14} /> },
              { key: 'mid', header: 'ID', render: (r) => String(r.id).slice(0, 8) },
              { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.status)} /> },
            ]}
          />
        </div>
      </div>
    </div>
  );
}
