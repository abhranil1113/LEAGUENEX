import React, { useEffect, useState } from 'react';
import { useAuth } from '@leaguenex/shared';
import { BarChart3, TrendingUp } from 'lucide-react';

export function WinPredictorPage() {
  const { api } = useAuth();
  const [stage, setStage] = useState<'UPCOMING' | 'LIVE' | 'COMPLETED'>('LIVE');
  const [matches, setMatches] = useState<any[]>([]);
  const [detail, setDetail] = useState<Record<string, any> | null>(null);
  const [intelligence, setIntelligence] = useState<Record<string, any> | null>(null);

  useEffect(() => {
    api.fanPortal.getWinPredictorMatches(stage).then(setMatches).catch(() => setMatches([]));
  }, [stage]);

  const openDetail = (matchId: string) => {
    setIntelligence(null);
    api.fanPortal.getWinPredictorMatch(matchId).then(setDetail).catch(() => {});
    api.fanPortal.getWinPredictorIntelligence(matchId).then(setIntelligence).catch(() => {});
  };

  return (
    <div style={{ display: 'grid', gap: 20 }}>
      <div>
        <h2 style={{ margin: 0, display: 'flex', alignItems: 'center', gap: 8 }}><TrendingUp size={20} /> Match Win Predictor</h2>
        <p style={{ margin: '4px 0 0', color: '#6b7280' }}>Pre-match, live, and post-match win probabilities powered by baseline-logistic-v1.</p>
      </div>

      <div style={{ display: 'flex', gap: 8 }}>
        {(['LIVE', 'UPCOMING', 'COMPLETED'] as const).map((t) => (
          <button key={t} onClick={() => setStage(t)} style={{ padding: '8px 14px', borderRadius: 8, border: '1px solid #d1d5db', background: stage === t ? '#7c3aed' : '#fff', color: stage === t ? '#fff' : '#111827', cursor: 'pointer', fontWeight: 600 }}>
            {t}
          </button>
        ))}
      </div>

      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(300px, 1fr))', gap: 14 }}>
        {matches.length === 0 ? (
          <p style={{ color: '#6b7280' }}>No {stage.toLowerCase()} matches found.</p>
        ) : matches.map((m) => {
          const homeP = Number(m.home_win_prob ?? 40);
          const drawP = Number(m.draw_prob ?? 20);
          const awayP = Number(m.away_win_prob ?? 40);
          return (
            <div key={m.match_id} style={{ padding: 16, background: '#fff', borderRadius: 10, border: '1px solid #e5e7eb', display: 'grid', gap: 10 }}>
              <div style={{ fontSize: 12, color: '#6b7280' }}>{m.competition_name || 'League'} • {m.venue_name || 'Venue TBD'}</div>
              <div style={{ fontWeight: 700, fontSize: 15 }}>{m.home_team_name || 'Home'} vs {m.away_team_name || 'Away'}</div>
              <div style={{ display: 'flex', height: 12, borderRadius: 999, overflow: 'hidden', background: '#e5e7eb' }}>
                <div style={{ width: `${homeP}%`, background: '#7c3aed', transition: 'width 0.4s ease' }} />
                <div style={{ width: `${drawP}%`, background: '#94a3b8', transition: 'width 0.4s ease' }} />
                <div style={{ width: `${awayP}%`, background: '#0ea5e9', transition: 'width 0.4s ease' }} />
              </div>
              <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: 13 }}>
                <span>Home {homeP}%</span>
                <span>Draw {drawP}%</span>
                <span>Away {awayP}%</span>
              </div>
              <div style={{ fontSize: 12, color: '#6b7280' }}>Confidence: {m.confidence_score ?? 0}% • {m.model_version || 'predictx'}</div>
              <button onClick={() => openDetail(m.match_id)} style={{ padding: '8px 12px', borderRadius: 6, border: '1px solid #7c3aed', background: '#fff', color: '#7c3aed', fontWeight: 600, cursor: 'pointer', display: 'inline-flex', alignItems: 'center', justifyContent: 'center', gap: 6 }}>
                <BarChart3 size={14} /> View Prediction Details
              </button>
            </div>
          );
        })}
      </div>

      {detail && (
        <div style={{ padding: 16, background: '#f9fafb', borderRadius: 10, border: '1px solid #d1d5db', display: 'grid', gap: 10 }}>
          <div style={{ display: 'flex', justifyContent: 'space-between' }}>
            <h3 style={{ margin: 0 }}>{detail.homeTeamName} ({detail.homeWinProb}%) vs {detail.awayTeamName} ({detail.awayWinProb}%)</h3>
            <button onClick={() => setDetail(null)} style={{ border: 'none', background: 'transparent', cursor: 'pointer', fontWeight: 600 }}>Close</button>
          </div>
          <div style={{ fontSize: 13, color: '#4b5563' }}>Stage: <strong>{detail.stage}</strong> • Model: <strong>{detail.modelVersion}</strong> • Confidence: <strong>{detail.confidenceScore}%</strong></div>
          <div>
            <strong>Key Factors:</strong>
            <ul style={{ margin: '4px 0', paddingLeft: 18 }}>
              {((detail.factors as string[]) || []).map((f, i) => <li key={i} style={{ fontSize: 13 }}>{f}</li>)}
            </ul>
          </div>
          <div style={{ fontSize: 12, color: '#6b7280' }}>History Snapshots: {((detail.history as any[]) || []).length}</div>
        </div>
      )}
    </div>
  );
}
