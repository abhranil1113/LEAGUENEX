import React, { useCallback, useEffect, useState } from 'react';
import { ApiClientError, DataTable, GenericRecord, StatusBadge, useAuth } from '@leaguenex/shared';

export function CoachRosterPage() {
  const { api } = useAuth();
  const [clubs, setClubs] = useState<GenericRecord[]>([]);
  const [teams, setTeams] = useState<GenericRecord[]>([]);
  const [selectedTeamId, setSelectedTeamId] = useState('');
  const [teamStats, setTeamStats] = useState<GenericRecord | null>(null);
  const [teamMembers, setTeamMembers] = useState<GenericRecord[]>([]);
  const [roster, setRoster] = useState<GenericRecord[]>([]);
  const [athletes, setAthletes] = useState<GenericRecord[]>([]);
  const [selectedAthleteId, setSelectedAthleteId] = useState('');
  const [athleteDetail, setAthleteDetail] = useState<GenericRecord | null>(null);
  const [athleteStats, setAthleteStats] = useState<GenericRecord[] | null>(null);
  const [athleteMatchStats, setAthleteMatchStats] = useState<GenericRecord[]>([]);
  const [athletePerf, setAthletePerf] = useState<GenericRecord | null>(null);
  const [athleteSuspensions, setAthleteSuspensions] = useState<GenericRecord[]>([]);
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
    void Promise.all([
      api.clubTeam.getTeamRoster(selectedTeamId).catch(() => []),
      api.clubTeam.getTeamStatistics(selectedTeamId).catch(() => null),
      api.clubTeam.listTeamMembers(selectedTeamId).catch(() => []),
    ]).then(([r, st, tm]) => {
      setRoster(r || []);
      setTeamStats(st);
      setTeamMembers(Array.isArray(tm) ? tm : []);
    });
  }, [api, selectedTeamId]);

  useEffect(() => {
    if (!selectedAthleteId) return;
    void Promise.all([
      api.athlete.getAthlete(selectedAthleteId),
      api.athlete.getAthleteStatistics(selectedAthleteId).catch(() => null),
      api.athlete.getAthleteMatchStatistics(selectedAthleteId).catch(() => []),
      api.disciplineNotifyAnalytics.getAthletePerformanceAnalytics(selectedAthleteId).catch(() => null),
      api.athlete.getAthleteSuspensions(selectedAthleteId).catch(() => []),
    ]).then(([det, st, ms, perf, susp]) => {
      setAthleteDetail(det);
      setAthleteStats(st);
      setAthleteMatchStats(Array.isArray(ms) ? ms : []);
      setAthletePerf(perf);
      setAthleteSuspensions(Array.isArray(susp) ? susp : []);
    });
  }, [api, selectedAthleteId]);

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

      {selectedTeamId && (
        <div className="lx-card">
          <h4 style={{ marginTop: 0 }}>Team Overview & Staff ({teamMembers.length})</h4>
          <div className="lx-muted" style={{ fontSize: 12 }}>
            Team Statistics: {teamStats ? JSON.stringify(teamStats) : 'N/A'}
          </div>
          <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap', marginTop: 6 }}>
            {teamMembers.map((m) => (
              <StatusBadge key={String(m.userId || m.id)} status={`${String(m.role || m.memberRole || 'STAFF')}: ${String(m.userId || '').slice(0, 8)}`} />
            ))}
          </div>
        </div>
      )}

      <div className="lx-grid-2">
        <div className="lx-card">
          <h3 style={{ marginTop: 0 }}>Team Roster ({roster.length})</h3>
          <DataTable
            rows={roster}
            keyExtractor={(r, i) => `${r.athleteId || r.id || i}`}
            columns={[
              {
                key: 'ath',
                header: 'Athlete',
                render: (r) => (
                  <button type="button" className="lx-btn lx-btn-outline" onClick={() => setSelectedAthleteId(String(r.athleteId || r.id))}>
                    {String(r.athleteName || r.athleteId)}
                  </button>
                ),
              },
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
              {
                key: 'name',
                header: 'Name',
                render: (r) => (
                  <button type="button" className="lx-btn lx-btn-outline" onClick={() => setSelectedAthleteId(String(r.id))}>
                    {String(r.firstName)} {String(r.lastName)}
                  </button>
                ),
              },
              { key: 'nat', header: 'Nation', render: (r) => String(r.nationality || '—') },
              { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.status)} /> },
            ]}
          />
        </div>
      </div>

      {selectedAthleteId && athleteDetail && (
        <div className="lx-card">
          <h3 style={{ marginTop: 0 }}>Athlete Scouting & Readiness: {String(athleteDetail.firstName)} {String(athleteDetail.lastName)}</h3>
          <div className="lx-muted" style={{ fontSize: 12 }}>
            Career Stats: {athleteStats ? JSON.stringify(athleteStats) : 'N/A'} | Performance Analytics: {athletePerf ? JSON.stringify(athletePerf) : 'N/A'}
          </div>
          <div className="lx-muted" style={{ fontSize: 12, marginTop: 6 }}>
            Match Stats Entries: {athleteMatchStats.length} • Active/Past Suspensions: {athleteSuspensions.length}
          </div>
        </div>
      )}
    </div>
  );
}
