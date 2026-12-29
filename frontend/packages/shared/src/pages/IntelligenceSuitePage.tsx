import React, { useCallback, useEffect, useState } from 'react';
import { useAuth } from '../auth/AuthContext';
import { DataTable, StatusBadge } from '../ui/components';
import type { GenericRecord } from '../types/common';

type Tab = 'OPTIMIZER' | 'VAR' | 'SCOUTING' | 'SIMULATOR' | 'POLICY' | 'MARKET';

export function IntelligenceSuitePage() {
  const { api, hasPermission } = useAuth();
  const [tab, setTab] = useState<Tab>('OPTIMIZER');

  const [competitionId, setCompetitionId] = useState('');
  const [matchId, setMatchId] = useState('');
  const [clubId, setClubId] = useState('');
  const [athleteId, setAthleteId] = useState('');

  const [optJobs, setOptJobs] = useState<GenericRecord[]>([]);
  const [incidents, setIncidents] = useState<GenericRecord[]>([]);
  const [reviews, setReviews] = useState<GenericRecord[]>([]);
  const [recommendations, setRecommendations] = useState<GenericRecord[]>([]);
  const [scenarios, setScenarios] = useState<GenericRecord[]>([]);
  const [simStanding, setSimStanding] = useState<GenericRecord[]>([]);
  const [policies, setPolicies] = useState<GenericRecord[]>([]);
  const [valuation, setValuation] = useState<GenericRecord | null>(null);
  const [eligibility, setEligibility] = useState<GenericRecord | null>(null);

  const [msg, setMsg] = useState<string | null>(null);
  const [err, setErr] = useState<string | null>(null);

  const load = useCallback(async () => {
    setErr(null);
    try {
      const tasks: Promise<void>[] = [];
      if (hasPermission('COMPETITION_MANAGE') || hasPermission('LEAGUE_READ')) {
        tasks.push(
          api.intelligence.listOptimizationJobs().then((r) => setOptJobs(r || [])),
          api.intelligence.listSimulationScenarios().then((r) => setScenarios(r || [])),
          api.intelligence.listPolicies().then((r) => setPolicies(r || [])),
        );
      }
      if (hasPermission('MATCH_READ')) {
        tasks.push(
          api.intelligence.listMatchIncidents().then((r) => setIncidents(r?.content || [])),
          api.intelligence.listMatchReviews().then((r) => setReviews(r?.content || [])),
        );
      }
      if (hasPermission('ATHLETE_READ')) {
        tasks.push(api.intelligence.listScoutingRecommendations().then((r) => setRecommendations(r || [])));
      }
      await Promise.all(tasks);
    } catch (e) {
      setErr(e instanceof Error ? e.message : 'Unable to load intelligence suite');
    }
  }, [api, hasPermission]);

  useEffect(() => {
    void load();
  }, [load]);

  const runAction = async (fn: () => Promise<unknown>, success: string) => {
    setErr(null);
    setMsg(null);
    try {
      await fn();
      setMsg(success);
      await load();
    } catch (e) {
      setErr(e instanceof Error ? e.message : 'Operation failed');
    }
  };

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
      <div className="lx-card" style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
        {(['OPTIMIZER', 'VAR', 'SCOUTING', 'SIMULATOR', 'POLICY', 'MARKET'] as Tab[]).map((t) => (
          <button key={t} type="button" className={`lx-btn ${tab === t ? 'lx-btn-primary' : 'lx-btn-outline'}`} onClick={() => setTab(t)}>
            {t}
          </button>
        ))}
      </div>

      {err && <div className="lx-alert lx-alert-error">{err}</div>}
      {msg && <div className="lx-alert lx-alert-success">{msg}</div>}

      {tab === 'OPTIMIZER' && (
        <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
          <h3 style={{ margin: 0 }}>Fixture Optimization Engine ({optJobs.length})</h3>
          <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
            <input className="lx-input" style={{ maxWidth: 240 }} placeholder="Competition UUID" value={competitionId} onChange={(e) => setCompetitionId(e.target.value)} />
            <button type="button" className="lx-btn lx-btn-primary" onClick={() => void runAction(() => api.intelligence.createOptimizationJob({ competitionId, minRestHours: 48 }), 'Optimization job created')}>Optimize Schedule</button>
            <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(() => api.intelligence.simulateOptimization({ competitionId }), 'Ad-hoc simulation complete')}>Simulate Constraints</button>
          </div>
          <DataTable
            rows={optJobs}
            keyExtractor={(r) => String(r.id)}
            columns={[
              { key: 'id', header: 'Job', render: (r) => String(r.id).slice(0, 8) },
              { key: 'algo', header: 'Algorithm', render: (r) => String(r.algorithm) },
              { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.status)} /> },
              {
                key: 'act',
                header: 'Actions',
                render: (r) => (
                  <div style={{ display: 'flex', gap: 6 }}>
                    <button type="button" className="lx-btn lx-btn-gold" onClick={() => void runAction(() => api.intelligence.approveOptimizationJob(String(r.id), 1), 'Schedule approved & promoted')}>Approve</button>
                    <button type="button" className="lx-btn lx-btn-danger" onClick={() => void runAction(() => api.intelligence.rejectOptimizationJob(String(r.id), 'Rejected in UI'), 'Rejected')}>Reject</button>
                  </div>
                ),
              },
            ]}
          />
        </div>
      )}

      {tab === 'VAR' && (
        <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
          <h3 style={{ margin: 0 }}>Match Integrity & VAR ({incidents.length} incidents • {reviews.length} reviews)</h3>
          <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
            <input className="lx-input" style={{ maxWidth: 240 }} placeholder="Match UUID" value={matchId} onChange={(e) => setMatchId(e.target.value)} />
            <button type="button" className="lx-btn lx-btn-primary" onClick={() => void runAction(() => api.intelligence.reportMatchIncident({ matchId, incidentType: 'PENALTY_DISPUTE', minuteMark: 65, description: 'Handball check', onFieldDecision: 'NO_PENALTY' }), 'Incident reported')}>Report Incident</button>
          </div>
          <DataTable
            rows={reviews}
            keyExtractor={(r) => String(r.id)}
            columns={[
              { key: 'id', header: 'Review', render: (r) => String(r.id).slice(0, 8) },
              { key: 'status', header: 'State', render: (r) => <StatusBadge status={String(r.status)} /> },
              {
                key: 'act',
                header: 'Decision',
                render: (r) => (
                  <div style={{ display: 'flex', gap: 6 }}>
                    <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(() => api.intelligence.recordMatchDecision(String(r.id), { overturn: false, finalDecision: 'CONFIRMED' }), 'Confirmed')}>Confirm</button>
                    <button type="button" className="lx-btn lx-btn-gold" onClick={() => void runAction(() => api.intelligence.recordMatchDecision(String(r.id), { overturn: true, finalDecision: 'OVERTURNED' }), 'Overturned')}>Overturn</button>
                  </div>
                ),
              },
            ]}
          />
        </div>
      )}

      {tab === 'SCOUTING' && (
        <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
          <h3 style={{ margin: 0 }}>Explainable AI Scouting ({recommendations.length})</h3>
          <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
            <input className="lx-input" style={{ maxWidth: 240 }} placeholder="Club UUID" value={clubId} onChange={(e) => setClubId(e.target.value)} />
            <button type="button" className="lx-btn lx-btn-primary" onClick={() => void runAction(() => api.intelligence.generateScoutingRecommendations({ clubId }), 'Recommendations generated')}>Generate Rankings</button>
          </div>
          <DataTable
            rows={recommendations}
            keyExtractor={(r) => String(r.id)}
            columns={[
              { key: 'ath', header: 'Athlete', render: (r) => String(r.athlete_id).slice(0, 8) },
              { key: 'score', header: 'Score', render: (r) => <strong>{String(r.overall_score)}</strong> },
              { key: 'tier', header: 'Tier', render: (r) => <StatusBadge status={String(r.recommendation_tier)} /> },
            ]}
          />
        </div>
      )}

      {tab === 'SIMULATOR' && (
        <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
          <h3 style={{ margin: 0 }}>What-If Competition Simulator ({scenarios.length})</h3>
          <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
            <input className="lx-input" style={{ maxWidth: 240 }} placeholder="Competition UUID" value={competitionId} onChange={(e) => setCompetitionId(e.target.value)} />
            <button type="button" className="lx-btn lx-btn-primary" onClick={() => void runAction(() => api.intelligence.createSimulationScenario({ competitionId, name: 'Title Race Scenario' }), 'Scenario created')}>Create Scenario</button>
          </div>
          <DataTable
            rows={scenarios}
            keyExtractor={(r) => String(r.id)}
            columns={[
              { key: 'name', header: 'Scenario', render: (r) => <strong>{String(r.name)}</strong> },
              {
                key: 'act',
                header: 'Actions',
                render: (r) => (
                  <div style={{ display: 'flex', gap: 6 }}>
                    <button type="button" className="lx-btn lx-btn-gold" onClick={() => void runAction(async () => { const res = await api.intelligence.runSimulationScenario(String(r.id)); setSimStanding(Array.isArray(res?.standings) ? res.standings : []); }, 'Simulation executed')}>Run Simulation</button>
                    <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(() => api.intelligence.cloneSimulationScenario(String(r.id)), 'Cloned')}>Clone</button>
                  </div>
                ),
              },
            ]}
          />
          {simStanding.length > 0 && <div className="lx-muted" style={{ fontSize: 12 }}>Simulated {simStanding.length} teams (official standings untouched)</div>}
        </div>
      )}

      {tab === 'POLICY' && (
        <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
          <h3 style={{ margin: 0 }}>Dynamic Rules & Policy Engine ({policies.length})</h3>
          <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
            <input className="lx-input" style={{ maxWidth: 240 }} placeholder="Competition UUID" value={competitionId} onChange={(e) => setCompetitionId(e.target.value)} />
            <button type="button" className="lx-btn lx-btn-primary" onClick={() => void runAction(() => api.intelligence.createPolicy({ competitionId, name: 'League Tie-Break Policy' }), 'Policy created')}>Create Policy</button>
          </div>
          <DataTable
            rows={policies}
            keyExtractor={(r) => String(r.id)}
            columns={[
              { key: 'name', header: 'Policy', render: (r) => <strong>{String(r.name)}</strong> },
              { key: 'ver', header: 'Version', render: (r) => `v${String(r.active_version ?? 1)}` },
              { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.status)} /> },
              {
                key: 'act',
                header: 'Actions',
                render: (r) => (
                  <div style={{ display: 'flex', gap: 6 }}>
                    <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(() => api.intelligence.addPolicyRule(String(r.id), { ruleCode: 'POINTS', priority: 1, direction: 'DESC' }), 'Rule added')}>+ Rule</button>
                    <button type="button" className="lx-btn lx-btn-gold" onClick={() => void runAction(() => api.intelligence.createPolicyVersion(String(r.id)), 'Version activated')}>Activate Version</button>
                  </div>
                ),
              },
            ]}
          />
        </div>
      )}

      {tab === 'MARKET' && (
        <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
          <h3 style={{ margin: 0 }}>Athlete Career & Transfer Market Intelligence</h3>
          <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
            <input className="lx-input" style={{ maxWidth: 240 }} placeholder="Athlete UUID" value={athleteId} onChange={(e) => setAthleteId(e.target.value)} />
            <button type="button" className="lx-btn lx-btn-primary" onClick={() => void runAction(async () => setValuation(await api.intelligence.getAthleteValuation(athleteId)), 'Valuation computed')}>Get Valuation</button>
            <button type="button" className="lx-btn lx-btn-gold" onClick={() => void runAction(async () => setEligibility(await api.intelligence.checkTransferEligibility({ athleteId })), 'Eligibility checked')}>Check Transfer Eligibility</button>
          </div>
          {valuation && <div className="lx-muted" style={{ fontSize: 12 }}>Estimated Value: {String(valuation.estimated_value)} {String(valuation.currency)}</div>}
          {eligibility && <div className="lx-muted" style={{ fontSize: 12 }}>Transfer Eligible: {String(eligibility.eligible)}</div>}
        </div>
      )}
    </div>
  );
}
