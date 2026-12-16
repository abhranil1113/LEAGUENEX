import React, { useCallback, useEffect, useState } from 'react';
import { ApiClientError, DataTable, GenericRecord, StatusBadge, useAuth } from '@leaguenex/shared';

export function AthletesAndRegistrationsPage() {
  const { api } = useAuth();
  const [athletes, setAthletes] = useState<GenericRecord[]>([]);
  const [registrations, setRegistrations] = useState<GenericRecord[]>([]);
  const [athleteForm, setAthleteForm] = useState({ firstName: '', lastName: '', nationality: 'IN', gender: 'MALE' });
  const [regForm, setRegForm] = useState({ athleteId: '', seasonId: '', teamId: '', jerseyNumber: '' });
  const [msg, setMsg] = useState<string | null>(null);
  const [err, setErr] = useState<string | null>(null);

  const load = useCallback(async () => {
    try {
      const [a, r] = await Promise.all([
        api.athlete.listAthletes({ page: 0, size: 25 }),
        api.regContractTransfer.listRegistrations({ page: 0, size: 25 }),
      ]);
      setAthletes(a.content || []);
      setRegistrations(r.content || []);
    } catch (error) {
      setErr(error instanceof ApiClientError ? error.message : 'Unable to load athletes and registrations');
    }
  }, [api]);

  useEffect(() => {
    void load();
  }, [load]);

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 16 }}>
      {msg && <div className="lx-alert lx-alert-success">{msg}</div>}
      {err && <div className="lx-alert lx-alert-error">{err}</div>}

      <div className="lx-grid-2">
        <form
          className="lx-card"
          onSubmit={async (e) => {
            e.preventDefault();
            setErr(null);
            try {
              await api.athlete.createAthlete(athleteForm);
              setMsg('Athlete created');
              setAthleteForm({ firstName: '', lastName: '', nationality: 'IN', gender: 'MALE' });
              await load();
            } catch (error) {
              setErr(error instanceof ApiClientError ? error.message : 'Failed to create athlete');
            }
          }}
          style={{ display: 'flex', flexDirection: 'column', gap: 10 }}
        >
          <h3 style={{ margin: 0 }}>Register New Athlete Profile</h3>
          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 8 }}>
            <input className="lx-input" placeholder="First Name" value={athleteForm.firstName} onChange={(e) => setAthleteForm({ ...athleteForm, firstName: e.target.value })} required />
            <input className="lx-input" placeholder="Last Name" value={athleteForm.lastName} onChange={(e) => setAthleteForm({ ...athleteForm, lastName: e.target.value })} required />
          </div>
          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 8 }}>
            <input className="lx-input" placeholder="Nationality (ISO-2)" maxLength={2} value={athleteForm.nationality} onChange={(e) => setAthleteForm({ ...athleteForm, nationality: e.target.value.toUpperCase() })} />
            <select className="lx-select" value={athleteForm.gender} onChange={(e) => setAthleteForm({ ...athleteForm, gender: e.target.value })}>
              <option value="MALE">MALE</option>
              <option value="FEMALE">FEMALE</option>
              <option value="NON_BINARY">NON_BINARY</option>
            </select>
          </div>
          <button type="submit" className="lx-btn lx-btn-primary">Create Athlete</button>
        </form>

        <form
          className="lx-card"
          onSubmit={async (e) => {
            e.preventDefault();
            setErr(null);
            try {
              await api.regContractTransfer.createRegistration({
                athleteId: regForm.athleteId,
                seasonId: regForm.seasonId,
                teamId: regForm.teamId,
                jerseyNumber: regForm.jerseyNumber ? Number(regForm.jerseyNumber) : undefined,
              }, `reg-${Date.now()}`);
              setMsg('Registration submitted');
              await load();
            } catch (error) {
              setErr(error instanceof ApiClientError ? error.message : 'Registration submission failed');
            }
          }}
          style={{ display: 'flex', flexDirection: 'column', gap: 10 }}
        >
          <h3 style={{ margin: 0 }}>Submit Team Registration</h3>
          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 8 }}>
            <input className="lx-input" placeholder="Athlete UUID" value={regForm.athleteId} onChange={(e) => setRegForm({ ...regForm, athleteId: e.target.value })} required />
            <input className="lx-input" placeholder="Season UUID" value={regForm.seasonId} onChange={(e) => setRegForm({ ...regForm, seasonId: e.target.value })} required />
          </div>
          <div style={{ display: 'grid', gridTemplateColumns: '2fr 1fr', gap: 8 }}>
            <input className="lx-input" placeholder="Team UUID" value={regForm.teamId} onChange={(e) => setRegForm({ ...regForm, teamId: e.target.value })} required />
            <input className="lx-input" type="number" placeholder="Jersey #" value={regForm.jerseyNumber} onChange={(e) => setRegForm({ ...regForm, jerseyNumber: e.target.value })} />
          </div>
          <button type="submit" className="lx-btn lx-btn-primary">Submit Registration</button>
        </form>
      </div>

      <div className="lx-grid-2">
        <div className="lx-card">
          <h3 style={{ marginTop: 0 }}>Athletes ({athletes.length})</h3>
          <DataTable
            rows={athletes}
            keyExtractor={(r) => String(r.id)}
            columns={[
              { key: 'name', header: 'Athlete', render: (r) => <strong>{String(r.firstName)} {String(r.lastName)}</strong> },
              { key: 'nat', header: 'Country', render: (r) => String(r.nationality || '—') },
              { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.status)} /> },
            ]}
          />
        </div>

        <div className="lx-card">
          <h3 style={{ marginTop: 0 }}>Registrations ({registrations.length})</h3>
          <DataTable
            rows={registrations}
            keyExtractor={(r) => String(r.id)}
            columns={[
              { key: 'ath', header: 'Athlete', render: (r) => String(r.athleteId).slice(0, 8) },
              { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.status)} /> },
              {
                key: 'act',
                header: 'Review',
                render: (r) => r.status === 'PENDING' ? (
                  <div style={{ display: 'flex', gap: 6 }}>
                    <button type="button" className="lx-btn lx-btn-gold" onClick={() => void api.regContractTransfer.approveRegistration(String(r.id)).then(load)}>Approve</button>
                    <button type="button" className="lx-btn lx-btn-danger" onClick={() => void api.regContractTransfer.rejectRegistration(String(r.id), 'Rejected by club admin').then(load)}>Reject</button>
                  </div>
                ) : '—',
              },
            ]}
          />
        </div>
      </div>
    </div>
  );
}
