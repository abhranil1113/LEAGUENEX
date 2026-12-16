import React, { useCallback, useEffect, useState } from 'react';
import { ApiClientError, DataTable, GenericRecord, StatusBadge, useAuth } from '@leaguenex/shared';

export function AthleteSelfServicePage() {
  const { api } = useAuth();
  const [profile, setProfile] = useState<GenericRecord | null>(null);
  const [displayName, setDisplayName] = useState('');
  const [phoneNumber, setPhoneNumber] = useState('');
  const [regs, setRegs] = useState<GenericRecord[]>([]);
  const [cases, setCases] = useState<GenericRecord[]>([]);
  const [msg, setMsg] = useState<string | null>(null);
  const [err, setErr] = useState<string | null>(null);

  const load = useCallback(async () => {
    try {
      const p = await api.athlete.getMyAthleteProfile();
      setProfile(p);
      setDisplayName(String(p.displayName || ''));
      setPhoneNumber(String(p.phoneNumber || ''));
      if (p?.id) {
        const [r, c] = await Promise.all([
          api.athlete.getAthleteRegistrations(String(p.id)),
          api.athlete.getAthleteDisciplinaryCases(String(p.id)),
        ]);
        setRegs(r || []);
        setCases(c || []);
      }
    } catch (error) {
      setErr(error instanceof ApiClientError ? error.message : 'Unable to load linked athlete details');
    }
  }, [api]);

  useEffect(() => {
    void load();
  }, [load]);

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 16 }}>
      {msg && <div className="lx-alert lx-alert-success">{msg}</div>}
      {err && <div className="lx-alert lx-alert-error">{err}</div>}

      <form
        className="lx-card"
        onSubmit={async (e) => {
          e.preventDefault();
          setErr(null);
          try {
            await api.athlete.updateMyAthleteProfile({ displayName, phoneNumber });
            setMsg('Athlete profile updated');
            await load();
          } catch (error) {
            setErr(error instanceof ApiClientError ? error.message : 'Profile update failed');
          }
        }}
        style={{ display: 'flex', flexDirection: 'column', gap: 12 }}
      >
        <h3 style={{ margin: 0 }}>My Athlete Identity ({String(profile?.firstName || '')} {String(profile?.lastName || '')})</h3>
        <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 10 }}>
          <div>
            <label className="lx-label">Display Name</label>
            <input className="lx-input" value={displayName} onChange={(e) => setDisplayName(e.target.value)} />
          </div>
          <div>
            <label className="lx-label">Phone Number</label>
            <input className="lx-input" value={phoneNumber} onChange={(e) => setPhoneNumber(e.target.value)} />
          </div>
        </div>
        <button type="submit" className="lx-btn lx-btn-primary" style={{ alignSelf: 'flex-start' }}>Save Athlete Profile</button>
      </form>

      <div className="lx-grid-2">
        <div className="lx-card">
          <h3 style={{ marginTop: 0 }}>My Registrations ({regs.length})</h3>
          <DataTable
            rows={regs}
            keyExtractor={(r, i) => `${r.id || i}`}
            columns={[
              { key: 'team', header: 'Team ID', render: (r) => String(r.teamId || '').slice(0, 8) },
              { key: 'jersey', header: 'Jersey', render: (r) => String(r.jerseyNumber ?? '—') },
              { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.status)} /> },
            ]}
          />
        </div>
        <div className="lx-card">
          <h3 style={{ marginTop: 0 }}>Disciplinary History ({cases.length})</h3>
          <DataTable
            rows={cases}
            keyExtractor={(r, i) => `${r.id || i}`}
            columns={[
              { key: 'title', header: 'Case', render: (r) => <strong>{String(r.title || r.caseNumber || '')}</strong> },
              { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.status)} /> },
            ]}
          />
        </div>
      </div>
    </div>
  );
}
