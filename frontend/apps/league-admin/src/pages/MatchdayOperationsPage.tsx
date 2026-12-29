import React, { useEffect, useState } from 'react';
import { useAuth } from '@leaguenex/shared';
import { Shield, UserPlus, UserX, CheckCircle } from 'lucide-react';

export function MatchdayOperationsPage() {
  const { api } = useAuth();
  const [leagueId, setLeagueId] = useState('');
  const [leagues, setLeagues] = useState<any[]>([]);
  const [personnel, setPersonnel] = useState<any[]>([]);
  const [incidents, setIncidents] = useState<any[]>([]);
  const [incidentDesc, setIncidentDesc] = useState('');
  const [incidentSeverity, setIncidentSeverity] = useState('MEDIUM');
  const [summary, setSummary] = useState<Record<string, any> | null>(null);
  const [code, setCode] = useState('');
  const [fullName, setFullName] = useState('');
  const [mobile, setMobile] = useState('');
  const [msg, setMsg] = useState<string | null>(null);

  useEffect(() => {
    api.league.listLeagues().then((r: any) => {
      const list = Array.isArray(r) ? r : r?.content || [];
      setLeagues(list);
      if (list.length > 0) setLeagueId(list[0].id);
    }).catch(() => {});
  }, []);

  const load = () => {
    if (!leagueId) return;
    (api as any).http?.get(`/api/v1/leagues/${leagueId}/matchday-ops/security-personnel`)
      .then((r: any) => setPersonnel(r.data?.data || []))
      .catch(() => {});
    (api as any).http?.get(`/api/v1/leagues/${leagueId}/matchday-ops/dashboard`)
      .then((r: any) => setSummary(r.data?.data || null))
      .catch(() => {});
    (api as any).http?.get(`/api/v1/leagues/${leagueId}/matchday-ops/incidents`)
      .then((r: any) => setIncidents(r.data?.data || []))
      .catch(() => {});
  };

  useEffect(() => { load(); }, [leagueId]);

  const register = async (e: React.FormEvent) => {
    e.preventDefault();
    setMsg(null);
    try {
      await (api as any).http.post(`/api/v1/leagues/${leagueId}/matchday-ops/security-personnel`, {
        personnelCode: code,
        fullName,
        mobileNumber: mobile,
      });
      setCode(''); setFullName(''); setMobile('');
      setMsg('Security personnel registered.');
      load();
    } catch (err: any) {
      setMsg(err?.response?.data?.message || err?.message || 'Registration failed');
    }
  };

  const suspend = async (id: string) => {
    const reason = window.prompt('Enter mandatory suspension reason:');
    if (!reason) return;
    try {
      await (api as any).http.patch(`/api/v1/leagues/${leagueId}/matchday-ops/security-personnel/${id}/suspend`, { reason });
      setMsg('Personnel suspended and active assignments flagged.');
      load();
    } catch (err: any) {
      setMsg(err?.response?.data?.message || 'Suspension failed');
    }
  };

  const reinstate = async (id: string) => {
    try {
      await (api as any).http.patch(`/api/v1/leagues/${leagueId}/matchday-ops/security-personnel/${id}/reinstate`, {});
      setMsg('Personnel reinstated.');
      load();
    } catch (err: any) {
      setMsg(err?.response?.data?.message || 'Reinstatement failed');
    }
  };

  return (
    <div style={{ display: 'grid', gap: 16 }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
        <h2 style={{ margin: 0, display: 'flex', alignItems: 'center', gap: 8 }}><Shield size={20} /> Stadium & Matchday Operations</h2>
        <select value={leagueId} onChange={(e) => setLeagueId(e.target.value)} style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }}>
          {leagues.map((l) => <option key={l.id} value={l.id}>{l.name}</option>)}
        </select>
      </div>

      {msg && <div style={{ padding: 10, background: '#eff6ff', color: '#1e40af', borderRadius: 8 }}>{msg}</div>}

      {summary && (
        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(160px, 1fr))', gap: 10 }}>
          <div style={{ padding: 12, background: '#fff', borderRadius: 8, border: '1px solid #e5e7eb' }}>Total Personnel: <strong>{summary.total_personnel ?? 0}</strong></div>
          <div style={{ padding: 12, background: '#fff', borderRadius: 8, border: '1px solid #e5e7eb' }}>Active: <strong>{summary.active_personnel ?? 0}</strong></div>
          <div style={{ padding: 12, background: '#fff', borderRadius: 8, border: '1px solid #e5e7eb' }}>Suspended: <strong>{summary.suspended_personnel ?? 0}</strong></div>
          <div style={{ padding: 12, background: '#fff', borderRadius: 8, border: '1px solid #e5e7eb' }}>Critical Incidents: <strong>{summary.open_critical_incidents ?? 0}</strong></div>
        </div>
      )}

      <form onSubmit={register} style={{ display: 'flex', gap: 8, flexWrap: 'wrap', background: '#fff', padding: 14, borderRadius: 10, border: '1px solid #e5e7eb' }}>
        <input value={code} onChange={(e) => setCode(e.target.value)} placeholder="Personnel ID (e.g. SEC-001)" required style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }} />
        <input value={fullName} onChange={(e) => setFullName(e.target.value)} placeholder="Full Name" required style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }} />
        <input value={mobile} onChange={(e) => setMobile(e.target.value)} placeholder="Mobile Number" required style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }} />
        <button type="submit" style={{ padding: '8px 14px', borderRadius: 6, border: 'none', background: '#2563eb', color: '#fff', fontWeight: 600, cursor: 'pointer', display: 'inline-flex', alignItems: 'center', gap: 6 }}>
          <UserPlus size={14} /> Register Guard
        </button>
      </form>

      <div style={{ display: 'grid', gap: 8 }}>
        {personnel.map((p) => (
          <div key={p.id} style={{ padding: 12, background: '#fff', borderRadius: 8, border: '1px solid #e5e7eb', display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <div>
              <div style={{ fontWeight: 600 }}>{p.full_name} ({p.personnel_code})</div>
              <div style={{ fontSize: 12, color: '#6b7280' }}>{p.designation} • {p.mobile_number} • Status: <strong>{p.status}</strong></div>
            </div>
            <div style={{ display: 'flex', gap: 8 }}>
              {p.status === 'ACTIVE' ? (
                <button onClick={() => suspend(p.id)} style={{ padding: '6px 10px', borderRadius: 6, border: '1px solid #fecaca', background: '#fff', color: '#dc2626', cursor: 'pointer', display: 'inline-flex', alignItems: 'center', gap: 4 }}>
                  <UserX size={13} /> Suspend
                </button>
              ) : (
                <button onClick={() => reinstate(p.id)} style={{ padding: '6px 10px', borderRadius: 6, border: '1px solid #bbf7d0', background: '#fff', color: '#15803d', cursor: 'pointer', display: 'inline-flex', alignItems: 'center', gap: 4 }}>
                  <CheckCircle size={13} /> Reinstate
                </button>
              )}
            </div>
          </div>
        ))}
      </div>

      <div style={{ background: '#fff', padding: 14, borderRadius: 10, border: '1px solid #e5e7eb', display: 'grid', gap: 10 }}>
        <div style={{ fontWeight: 700 }}>Matchday Incidents ({incidents.length})</div>
        {incidents.map((inc) => (
          <div key={inc.id} style={{ padding: 8, borderBottom: '1px solid #f1f5f9', fontSize: 13 }}>
            <strong>[{inc.severity}]</strong> {inc.category}: {inc.description} <span style={{ color: '#6b7280' }}>({inc.status})</span>
          </div>
        ))}
      </div>
    </div>
  );
}
