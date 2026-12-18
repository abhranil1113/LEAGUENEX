import React, { useCallback, useEffect, useState } from 'react';
import { useAuth } from '../auth/AuthContext';
import { DataTable, StatusBadge } from '../ui/components';
import type { GenericRecord } from '../types/common';

export function LiveScorecardPage() {
  const { api, hasPermission } = useAuth();
  const canManage = hasPermission('LEAGUE_WRITE') || hasPermission('COMPETITION_MANAGE') || hasPermission('MATCH_WRITE');
  const [statusFilter, setStatusFilter] = useState('');
  const [matches, setMatches] = useState<GenericRecord[]>([]);
  const [selected, setSelected] = useState<GenericRecord | null>(null);
  const [matchIdInput, setMatchIdInput] = useState('');
  const [homeScore, setHomeScore] = useState('0');
  const [awayScore, setAwayScore] = useState('0');
  const [msg, setMsg] = useState<string | null>(null);
  const [err, setErr] = useState<string | null>(null);

  const load = useCallback(async () => {
    setErr(null);
    try {
      setMatches((await api.commLive.listPublicLiveScorecards(statusFilter || undefined)) || []);
    } catch (e) {
      setErr(e instanceof Error ? e.message : 'Unable to load live scorecards');
    }
  }, [api, statusFilter]);

  useEffect(() => {
    void load();
  }, [load]);

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
      <div className="lx-card" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 10 }}>
        <h3 style={{ margin: 0 }}>Universal Live Match Scorecard ({matches.length})</h3>
        <select className="lx-input" style={{ maxWidth: 180 }} value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)}>
          <option value="">All Matches</option>
          <option value="LIVE">LIVE</option>
          <option value="UPCOMING">UPCOMING</option>
          <option value="COMPLETED">COMPLETED</option>
        </select>
      </div>

      {err && <div className="lx-alert lx-alert-error">{err}</div>}
      {msg && <div className="lx-alert lx-alert-success">{msg}</div>}

      {canManage && (
        <div className="lx-card" style={{ display: 'flex', gap: 8, flexWrap: 'wrap', alignItems: 'center' }}>
          <input className="lx-input" style={{ maxWidth: 220 }} placeholder="Match UUID" value={matchIdInput} onChange={(e) => setMatchIdInput(e.target.value)} />
          <input className="lx-input" style={{ maxWidth: 80 }} type="number" value={homeScore} onChange={(e) => setHomeScore(e.target.value)} />
          <input className="lx-input" style={{ maxWidth: 80 }} type="number" value={awayScore} onChange={(e) => setAwayScore(e.target.value)} />
          <button type="button" className="lx-btn lx-btn-primary" onClick={() => void api.commLive.startLiveScorecard(matchIdInput).then(() => { setMsg('Live session started'); void load(); }).catch((e) => setErr(e.message))}>Start Live</button>
          <button type="button" className="lx-btn lx-btn-gold" onClick={() => void api.commLive.updateLiveScorecard(matchIdInput, { homeScore: Number(homeScore), awayScore: Number(awayScore) }).then(() => { setMsg('Score updated'); void load(); }).catch((e) => setErr(e.message))}>Update Score</button>
        </div>
      )}

      <DataTable
        rows={matches}
        keyExtractor={(r) => String(r.id)}
        columns={[
          { key: 'teams', header: 'Match', render: (r) => <strong>{String(r.home_team_name ?? 'Home')} vs {String(r.away_team_name ?? 'Away')}</strong> },
          { key: 'sport', header: 'Sport', render: (r) => String(r.sport_code) },
          { key: 'score', header: 'Score', render: (r) => <strong>{String(r.home_score)} - {String(r.away_score)}</strong> },
          { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.status)} /> },
          { key: 'view', header: 'Timeline', render: (r) => <button type="button" className="lx-btn lx-btn-outline" onClick={() => void api.commLive.getPublicLiveScorecard(String(r.match_id)).then(setSelected).catch((e) => setErr(e.message))}>Inspect</button> },
        ]}
      />
      {selected && <div className="lx-card">Selected Match Timeline Events: {Array.isArray(selected.timeline) ? selected.timeline.length : 0}</div>}
    </div>
  );
}
