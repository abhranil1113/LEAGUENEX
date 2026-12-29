import React, { useState } from 'react';
import { useAuth } from '../auth/AuthContext';
import { Scale, ShieldAlert } from 'lucide-react';

export function OfficiatingCompliancePage({ mode = 'LEAGUE_ADMIN' }: { mode?: 'REFEREE' | 'LEAGUE_ADMIN' }) {
  const { api } = useAuth();
  const [leagueId, setLeagueId] = useState('');
  const [matchId, setMatchId] = useState('');
  const [competitionId, setCompetitionId] = useState('');
  const [clubId, setClubId] = useState('');
  const [description, setDescription] = useState('');
  const [severity, setSeverity] = useState('HIGH');
  const [appealDays, setAppealDays] = useState(7);
  const [recommendations, setRecommendations] = useState<any[]>([]);
  const [conflicts, setConflicts] = useState<any[]>([]);
  const [msg, setMsg] = useState<string | null>(null);

  const loadConflicts = async () => {
    if (!leagueId) return;
    setMsg(null);
    try {
      const res = await (api as any).http.get(`/api/v1/leagues/${leagueId.trim()}/officiating-compliance/conflicts`);
      setConflicts(res.data?.data || []);
    } catch (err: any) {
      setMsg(err?.response?.data?.message || err?.message || 'Failed to load conflicts');
    }
  };

  const declare = async (e: React.FormEvent) => {
    e.preventDefault();
    setMsg(null);
    try {
      await (api as any).http.post(`/api/v1/leagues/${leagueId.trim()}/officiating-compliance/conflicts`, {
        clubId: clubId.trim() || undefined,
        description,
        severity,
      });
      setDescription('');
      setMsg('Conflict declaration submitted.');
      if (mode === 'LEAGUE_ADMIN') loadConflicts();
    } catch (err: any) {
      setMsg(err?.response?.data?.message || err?.message || 'Declaration failed');
    }
  };

  const fetchRecommendations = async () => {
    if (!leagueId || !matchId) return;
    setMsg(null);
    try {
      const res = await (api as any).http.get(
        `/api/v1/leagues/${leagueId.trim()}/officiating-compliance/matches/${matchId.trim()}/recommendations`
      );
      setRecommendations(res.data?.data || []);
    } catch (err: any) {
      setMsg(err?.response?.data?.message || err?.message || 'Failed to load recommendations');
    }
  };

  const saveAppealRule = async (e: React.FormEvent) => {
    e.preventDefault();
    setMsg(null);
    try {
      await (api as any).http.put(
        `/api/v1/leagues/${leagueId.trim()}/officiating-compliance/competitions/${competitionId.trim()}/appeal-rule?appealWindowDays=${appealDays}&reminderHoursBefore=24`
      );
      setMsg(`Appeal deadline rule saved (${appealDays} days).`);
    } catch (err: any) {
      setMsg(err?.response?.data?.message || err?.message || 'Failed to save appeal rule');
    }
  };

  return (
    <div style={{ display: 'grid', gap: 16 }}>
      <h2 style={{ margin: 0, display: 'flex', alignItems: 'center', gap: 8 }}>
        <Scale size={20} /> Officiating & Compliance
      </h2>
      {msg && <div style={{ padding: 10, background: '#eff6ff', color: '#1e40af', borderRadius: 8 }}>{msg}</div>}

      <div style={{ display: 'flex', gap: 8, background: '#fff', padding: 14, borderRadius: 10, border: '1px solid #e5e7eb' }}>
        <input value={leagueId} onChange={(e) => setLeagueId(e.target.value)} placeholder="League ID (UUID)" style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db', minWidth: 260 }} />
        {mode === 'LEAGUE_ADMIN' && (
          <button type="button" onClick={loadConflicts} style={{ padding: '8px 14px', borderRadius: 6, border: 'none', background: '#2563eb', color: '#fff', fontWeight: 600, cursor: 'pointer' }}>
            Load Conflicts
          </button>
        )}
      </div>

      <form onSubmit={declare} style={{ display: 'flex', gap: 8, flexWrap: 'wrap', background: '#fff', padding: 14, borderRadius: 10, border: '1px solid #e5e7eb' }}>
        <input value={clubId} onChange={(e) => setClubId(e.target.value)} placeholder="Club ID (UUID, optional)" style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }} />
        <select value={severity} onChange={(e) => setSeverity(e.target.value)} style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }}>
          <option value="LOW">LOW</option>
          <option value="MEDIUM">MEDIUM</option>
          <option value="HIGH">HIGH</option>
          <option value="CRITICAL">CRITICAL</option>
        </select>
        <input value={description} onChange={(e) => setDescription(e.target.value)} placeholder="Conflict description" required style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db', minWidth: 240 }} />
        <button type="submit" style={{ padding: '8px 14px', borderRadius: 6, border: 'none', background: '#dc2626', color: '#fff', fontWeight: 600, cursor: 'pointer', display: 'inline-flex', alignItems: 'center', gap: 6 }}>
          <ShieldAlert size={14} /> Declare Conflict
        </button>
      </form>

      {mode === 'LEAGUE_ADMIN' && (
        <>
          <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap', background: '#fff', padding: 14, borderRadius: 10, border: '1px solid #e5e7eb' }}>
            <input value={matchId} onChange={(e) => setMatchId(e.target.value)} placeholder="Match ID (UUID)" style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db', minWidth: 240 }} />
            <button type="button" onClick={fetchRecommendations} style={{ padding: '8px 14px', borderRadius: 6, border: '1px solid #2563eb', background: '#fff', color: '#2563eb', fontWeight: 600, cursor: 'pointer' }}>
              Get Referee Recommendations
            </button>
          </div>

          {recommendations.length > 0 && (
            <div style={{ background: '#fff', padding: 14, borderRadius: 10, border: '1px solid #e5e7eb' }}>
              <div style={{ fontWeight: 700, marginBottom: 8 }}>Recommended Referees</div>
              {recommendations.map((r) => (
                <div key={r.refereeUserId} style={{ padding: '6px 0', borderBottom: '1px solid #f1f5f9', fontSize: 13 }}>
                  <strong>{r.name}</strong> — Score: {r.score} ({r.eligible ? 'ELIGIBLE' : 'BLOCKED'}) — {r.explanation}
                </div>
              ))}
            </div>
          )}

          {conflicts.length > 0 && (
            <div style={{ background: '#fff', padding: 14, borderRadius: 10, border: '1px solid #e5e7eb' }}>
              <div style={{ fontWeight: 700, marginBottom: 8 }}>Conflict Declarations ({conflicts.length})</div>
              {conflicts.map((c) => (
                <div key={c.id} style={{ display: 'flex', justifyContent: 'space-between', padding: '6px 0', borderBottom: '1px solid #f1f5f9', fontSize: 13 }}>
                  <span><strong>[{c.severity}]</strong> {c.description} ({c.review_status})</span>
                  {c.review_status === 'PENDING' && (
                    <div style={{ display: 'flex', gap: 6 }}>
                      <button onClick={() => (api as any).http.patch(`/api/v1/leagues/${leagueId}/officiating-compliance/conflicts/${c.id}/review`, { status: 'APPROVED' }).then(loadConflicts)} style={{ padding: '4px 8px', cursor: 'pointer' }}>Approve</button>
                      <button onClick={() => (api as any).http.patch(`/api/v1/leagues/${leagueId}/officiating-compliance/conflicts/${c.id}/review`, { status: 'REJECTED' }).then(loadConflicts)} style={{ padding: '4px 8px', cursor: 'pointer' }}>Reject</button>
                    </div>
                  )}
                </div>
              ))}
            </div>
          )}

          <form onSubmit={saveAppealRule} style={{ display: 'flex', gap: 8, flexWrap: 'wrap', background: '#fff', padding: 14, borderRadius: 10, border: '1px solid #e5e7eb' }}>
            <input value={competitionId} onChange={(e) => setCompetitionId(e.target.value)} placeholder="Competition ID (UUID)" required style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db', minWidth: 220 }} />
            <input type="number" min={1} max={90} value={appealDays} onChange={(e) => setAppealDays(Number(e.target.value))} style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db', width: 100 }} />
            <button type="submit" style={{ padding: '8px 14px', borderRadius: 6, border: 'none', background: '#0f172a', color: '#fff', fontWeight: 600, cursor: 'pointer' }}>
              Save Appeal Window (Days)
            </button>
          </form>
        </>
      )}
    </div>
  );
}
