import React, { useCallback, useEffect, useState } from 'react';
import { ApiClientError, DataTable, GenericRecord, StatusBadge, useAuth } from '@leaguenex/shared';

export function CoachRosterPage() {
  const { api } = useAuth();
  const [clubs, setClubs] = useState<GenericRecord[]>([]);
  const [teams, setTeams] = useState<GenericRecord[]>([]);
  const [selectedTeamId, setSelectedTeamId] = useState('');
  const [roster, setRoster] = useState<GenericRecord[]>([]);
  const [athletes, setAthletes] = useState<GenericRecord[]>([]);
  const [error, setError] = useState<string | null>(null);

  const loadClubs = useCallback(async () => {
    try {
      const [c, a] = await Promise.all([
        api.clubTeam.listClubs({ page: 0, size: 20 }),
        api.athlete.listAthletes({ page: 0, size: 25 }),
      ]);
      setClubs(c.content || []);
      setAthletes(a.content || []);
      if (c.content?.length) {
        const t = await api.clubTeam.listClubTeams(String(c.content[0].id), { page: 0, size: 20 });
        setTeams(t.content || []);
        if (t.content?.length) setSelectedTeamId(String(t.content[0].id));
      }
    } catch (err) {
      setError(err instanceof ApiClientError ? err.message : 'Unable to load teams');
    }
  }, [api]);

  useEffect(() => {
    void loadClubs();
  }, [loadClubs]);

  useEffect(() => {
    if (!selectedTeamId) return;
    void api.clubTeam.getTeamRoster(selectedTeamId).then((r) => setRoster(r || [])).catch(() => setRoster([]));
  }, [api, selectedTeamId]);

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 16 }}>
      {error && <div className="lx-alert lx-alert-error">{error}</div>}

      <div className="lx-filter-bar">
        <strong style={{ fontSize: 13 }}>Club:</strong>
        <select
          className="lx-select"
          style={{ maxWidth: 240 }}
          onChange={async (e) => {
            if (!e.target.value) return;
            const t = await api.clubTeam.listClubTeams(e.target.value, { page: 0, size: 20 });
            setTeams(t.content || []);
          }}
        >
          {clubs.map((c) => <option key={String(c.id)} value={String(c.id)}>{String(c.name)}</option>)}
        </select>
        <strong style={{ fontSize: 13 }}>Team:</strong>
        <select className="lx-select" style={{ maxWidth: 240 }} value={selectedTeamId} onChange={(e) => setSelectedTeamId(e.target.value)}>
          <option value="">Select Team...</option>
          {teams.map((t) => <option key={String(t.id)} value={String(t.id)}>{String(t.name)}</option>)}
        </select>
      </div>

      <div className="lx-grid-2">
        <div className="lx-card">
          <h3 style={{ marginTop: 0 }}>Team Roster ({roster.length})</h3>
          <DataTable
            rows={roster}
            keyExtractor={(r, i) => `${r.athleteId || r.id || i}`}
            columns={[
              { key: 'ath', header: 'Athlete', render: (r) => <strong>{String(r.athleteName || r.athleteId)}</strong> },
              { key: 'jersey', header: 'Jersey', render: (r) => String(r.jerseyNumber ?? '—') },
              { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.status || 'APPROVED')} /> },
            ]}
          />
        </div>

        <div className="lx-card">
          <h3 style={{ marginTop: 0 }}>Squad Athletes ({athletes.length})</h3>
          <DataTable
            rows={athletes}
            keyExtractor={(r) => String(r.id)}
            columns={[
              { key: 'name', header: 'Name', render: (r) => <strong>{String(r.firstName)} {String(r.lastName)}</strong> },
              { key: 'nat', header: 'Nation', render: (r) => String(r.nationality || '—') },
              { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.status)} /> },
            ]}
          />
        </div>
      </div>
    </div>
  );
}
