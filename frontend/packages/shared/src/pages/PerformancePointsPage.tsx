import React, { useCallback, useEffect, useState } from 'react';
import { useAuth } from '../auth/AuthContext';
import { DataTable, StatusBadge } from '../ui/components';
import type { GenericRecord } from '../types/common';

export function PerformancePointsPage() {
  const { api, hasPermission } = useAuth();
  const isSuperAdmin = hasPermission('IDENTITY_MANAGE');
  const canSubmit = hasPermission('MATCH_WRITE') || hasPermission('LEAGUE_WRITE');
  const canVerify = hasPermission('RESULT_VERIFY') || isSuperAdmin;

  const [policies, setPolicies] = useState<GenericRecord[]>([]);
  const [topAthletes, setTopAthletes] = useState<GenericRecord[]>([]);
  const [submissions, setSubmissions] = useState<GenericRecord[]>([]);

  const [sportId, setSportId] = useState('');
  const [policyName, setPolicyName] = useState('Standard Scoring Policy');
  const [matchId, setMatchId] = useState('');
  const [teamId, setTeamId] = useState('');
  const [athleteId, setAthleteId] = useState('');
  const [runsOrGoals, setRunsOrGoals] = useState('50');

  const [msg, setMsg] = useState<string | null>(null);
  const [err, setErr] = useState<string | null>(null);

  const load = useCallback(async () => {
    setErr(null);
    try {
      const [top, pol] = await Promise.all([
        api.performance.getTopPerformanceAthletes(),
        hasPermission('LEAGUE_READ') || isSuperAdmin ? api.performance.listScoringPolicies() : Promise.resolve([]),
      ]);
      setTopAthletes(top || []);
      setPolicies(pol || []);
    } catch (e) {
      setErr(e instanceof Error ? e.message : 'Unable to load performance points');
    }
  }, [api, hasPermission, isSuperAdmin]);

  useEffect(() => {
    void load();
  }, [load]);

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
      {err && <div className="lx-alert lx-alert-error">{err}</div>}
      {msg && <div className="lx-alert lx-alert-success">{msg}</div>}

      {isSuperAdmin && (
        <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
          <h3 style={{ margin: 0 }}>Super Admin — Athlete Scoring Policies ({policies.length})</h3>
          <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
            <input className="lx-input" style={{ maxWidth: 220 }} placeholder="Sport UUID" value={sportId} onChange={(e) => setSportId(e.target.value)} />
            <input className="lx-input" style={{ maxWidth: 220 }} placeholder="Policy Name" value={policyName} onChange={(e) => setPolicyName(e.target.value)} />
            <button type="button" className="lx-btn lx-btn-primary" onClick={() => void api.performance.createScoringPolicy({ sportId, name: policyName }).then(() => { setMsg('Scoring policy created'); void load(); }).catch((e) => setErr(e.message))}>Create Policy</button>
          </div>
          <DataTable
            rows={policies}
            keyExtractor={(r) => String(r.id)}
            columns={[
              { key: 'name', header: 'Policy', render: (r) => <strong>{String(r.name)}</strong> },
              { key: 'ver', header: 'Version', render: (r) => `v${String(r.active_version ?? 1)}` },
              { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.status)} /> },
              { key: 'pub', header: 'Publish', render: (r) => <button type="button" className="lx-btn lx-btn-gold" onClick={() => void api.performance.publishScoringPolicy(String(r.id)).then(() => { setMsg('Policy published'); void load(); }).catch((e) => setErr(e.message))}>Publish</button> },
            ]}
          />
        </div>
      )}

      {canSubmit && (
        <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
          <h3 style={{ margin: 0 }}>League Admin — Match Performance Entry & Verification</h3>
          <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
            <input className="lx-input" style={{ maxWidth: 180 }} placeholder="Match UUID" value={matchId} onChange={(e) => setMatchId(e.target.value)} />
            <input className="lx-input" style={{ maxWidth: 180 }} placeholder="Team UUID" value={teamId} onChange={(e) => setTeamId(e.target.value)} />
            <input className="lx-input" style={{ maxWidth: 180 }} placeholder="Athlete UUID" value={athleteId} onChange={(e) => setAthleteId(e.target.value)} />
            <input className="lx-input" style={{ maxWidth: 100 }} type="number" value={runsOrGoals} onChange={(e) => setRunsOrGoals(e.target.value)} />
            <button type="button" className="lx-btn lx-btn-primary" onClick={() => void api.performance.submitMatchPerformance(matchId, { athleteId, teamId, metrics: { RUNS: Number(runsOrGoals), GOALS: Number(runsOrGoals) } }).then(() => { setMsg('Performance submitted'); return api.performance.listMatchPerformanceSubmissions(matchId).then(setSubmissions); }).catch((e) => setErr(e.message))}>Submit Performance</button>
            <button type="button" className="lx-btn lx-btn-outline" onClick={() => void api.performance.listMatchPerformanceSubmissions(matchId).then(setSubmissions).catch((e) => setErr(e.message))}>Load Submissions</button>
          </div>
          {submissions.length > 0 && (
            <DataTable
              rows={submissions}
              keyExtractor={(r) => String(r.id)}
              columns={[
                { key: 'ath', header: 'Athlete', render: (r) => `${String(r.first_name ?? '')} ${String(r.last_name ?? '')}` },
                { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.status)} /> },
                {
                  key: 'act',
                  header: 'Verify',
                  render: (r) => canVerify ? (
                    <button type="button" className="lx-btn lx-btn-gold" onClick={() => void api.performance.verifyPerformanceSubmission(String(r.id)).then(() => { setMsg('Verified & points awarded'); void load(); }).catch((e) => setErr(e.message))}>Verify & Award</button>
                  ) : null,
                },
              ]}
            />
          )}
        </div>
      )}

      <div className="lx-card">
        <h3 style={{ marginTop: 0 }}>Tournament Athlete Performance Leaderboard ({topAthletes.length})</h3>
        <DataTable
          rows={topAthletes}
          keyExtractor={(r) => String(r.athlete_id)}
          columns={[
            { key: 'name', header: 'Athlete', render: (r) => <strong>{String(r.first_name)} {String(r.last_name)}</strong> },
            { key: 'pts', header: 'Performance Points', render: (r) => <strong>{String(r.total_points)}</strong> },
          ]}
        />
      </div>
    </div>
  );
}
