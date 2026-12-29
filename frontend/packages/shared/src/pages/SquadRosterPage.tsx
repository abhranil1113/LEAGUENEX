import React, { useState } from 'react';
import { useAuth } from '../auth/AuthContext';
import { CheckCircle2, ClipboardList, AlertTriangle, Send } from 'lucide-react';

export function SquadRosterPage() {
  const { api } = useAuth();
  const [teamId, setTeamId] = useState('');
  const [competitionId, setCompetitionId] = useState('');
  const [clubId, setClubId] = useState('');
  const [validation, setValidation] = useState<Record<string, any> | null>(null);
  const [expiring, setExpiring] = useState<any[]>([]);
  const [changes, setChanges] = useState<any[]>([]);
  const [athleteId, setAthleteId] = useState('');
  const [changeType, setChangeType] = useState<'ADD' | 'REMOVE' | 'POSITION_CHANGE'>('ADD');
  const [reason, setReason] = useState('');
  const [msg, setMsg] = useState<string | null>(null);

  const runValidation = async () => {
    setMsg(null);
    if (!teamId || !competitionId) return;
    try {
      const res = await (api as any).http.get(
        `/api/v1/squad-roster/teams/${teamId.trim()}/validate?competitionId=${encodeURIComponent(competitionId.trim())}`
      );
      setValidation(res.data?.data || null);
      const ch = await (api as any).http.get(`/api/v1/squad-roster/teams/${teamId.trim()}/changes`);
      setChanges(ch.data?.data || []);
    } catch (err: any) {
      setMsg(err?.response?.data?.message || err?.message || 'Validation failed');
    }
  };

  const loadExpiring = async () => {
    setMsg(null);
    if (!clubId) return;
    try {
      const res = await (api as any).http.get(`/api/v1/squad-roster/clubs/${clubId.trim()}/expiring-contracts?daysAhead=30`);
      setExpiring(res.data?.data || []);
    } catch (err: any) {
      setMsg(err?.response?.data?.message || err?.message || 'Failed to load expiring contracts');
    }
  };

  const submitChange = async (e: React.FormEvent) => {
    e.preventDefault();
    setMsg(null);
    try {
      await (api as any).http.post(`/api/v1/squad-roster/teams/${teamId.trim()}/changes`, {
        athleteId: athleteId.trim(),
        changeType,
        reason,
      });
      setAthleteId('');
      setReason('');
      setMsg('Roster change request submitted.');
      runValidation();
    } catch (err: any) {
      setMsg(err?.response?.data?.message || err?.message || 'Submission failed');
    }
  };

  return (
    <div style={{ display: 'grid', gap: 16 }}>
      <h2 style={{ margin: 0, display: 'flex', alignItems: 'center', gap: 8 }}>
        <ClipboardList size={20} /> Squad & Roster Management
      </h2>

      {msg && <div style={{ padding: 10, background: '#eff6ff', color: '#1e40af', borderRadius: 8 }}>{msg}</div>}

      <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap', background: '#fff', padding: 14, borderRadius: 10, border: '1px solid #e5e7eb' }}>
        <input value={teamId} onChange={(e) => setTeamId(e.target.value)} placeholder="Team ID (UUID)" style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db', minWidth: 220 }} />
        <input value={competitionId} onChange={(e) => setCompetitionId(e.target.value)} placeholder="Competition ID (UUID)" style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db', minWidth: 220 }} />
        <button type="button" onClick={runValidation} style={{ padding: '8px 14px', borderRadius: 6, border: 'none', background: '#2563eb', color: '#fff', fontWeight: 600, cursor: 'pointer' }}>
          Validate Squad
        </button>
      </div>

      {validation && (
        <div style={{ padding: 14, background: '#fff', borderRadius: 10, border: '1px solid #e5e7eb', display: 'flex', alignItems: 'center', gap: 10 }}>
          {validation.valid ? <CheckCircle2 color="#16a34a" size={18} /> : <AlertTriangle color="#dc2626" size={18} />}
          <span>
            Registered: <strong>{validation.registeredCount}</strong> (Allowed: {validation.minSquadSize}–{validation.maxSquadSize}) —{' '}
            <strong>{validation.valid ? 'VALID' : 'INVALID'}</strong>
          </span>
        </div>
      )}

      <form onSubmit={submitChange} style={{ display: 'flex', gap: 8, flexWrap: 'wrap', background: '#fff', padding: 14, borderRadius: 10, border: '1px solid #e5e7eb' }}>
        <input value={athleteId} onChange={(e) => setAthleteId(e.target.value)} placeholder="Athlete ID (UUID)" required style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }} />
        <select value={changeType} onChange={(e) => setChangeType(e.target.value as any)} style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }}>
          <option value="ADD">ADD</option>
          <option value="REMOVE">REMOVE</option>
          <option value="POSITION_CHANGE">POSITION_CHANGE</option>
        </select>
        <input value={reason} onChange={(e) => setReason(e.target.value)} placeholder="Reason" required style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db', minWidth: 200 }} />
        <button type="submit" style={{ padding: '8px 14px', borderRadius: 6, border: 'none', background: '#0f172a', color: '#fff', fontWeight: 600, cursor: 'pointer', display: 'inline-flex', alignItems: 'center', gap: 6 }}>
          <Send size={14} /> Submit Change
        </button>
      </form>

      {changes.length > 0 && (
        <div style={{ background: '#fff', padding: 14, borderRadius: 10, border: '1px solid #e5e7eb' }}>
          <div style={{ fontWeight: 700, marginBottom: 8 }}>Roster Change Requests ({changes.length})</div>
          {changes.map((c) => (
            <div key={c.id} style={{ padding: '6px 0', borderBottom: '1px solid #f1f5f9', fontSize: 13 }}>
              <strong>{c.change_type}</strong> • Athlete: {c.athlete_id} • {c.reason} — <strong>{c.status}</strong>
            </div>
          ))}
        </div>
      )}

      <div style={{ background: '#fff', padding: 14, borderRadius: 10, border: '1px solid #e5e7eb', display: 'grid', gap: 10 }}>
        <div style={{ display: 'flex', gap: 8 }}>
          <input value={clubId} onChange={(e) => setClubId(e.target.value)} placeholder="Club ID (UUID) for expiring contracts" style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db', minWidth: 260 }} />
          <button type="button" onClick={loadExpiring} style={{ padding: '8px 14px', borderRadius: 6, border: '1px solid #2563eb', background: '#fff', color: '#2563eb', fontWeight: 600, cursor: 'pointer' }}>
            Check Expiring Contracts (30d)
          </button>
        </div>
        {expiring.map((c) => (
          <div key={c.id} style={{ fontSize: 13, padding: '4px 0', borderBottom: '1px solid #f1f5f9' }}>
            Athlete {c.athlete_id} • Ends: <strong>{c.end_date}</strong> ({c.contract_status})
          </div>
        ))}
      </div>
    </div>
  );
}
