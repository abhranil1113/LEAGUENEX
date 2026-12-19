import React, { useCallback, useEffect, useState } from 'react';
import { ApiClientError, DataTable, GenericRecord, StatusBadge, useAuth } from '@leaguenex/shared';

export function AthleteSelfServicePage() {
  const { api } = useAuth();
  const [profile, setProfile] = useState<GenericRecord | null>(null);
  const [displayName, setDisplayName] = useState('');
  const [phoneNumber, setPhoneNumber] = useState('');
  const [regs, setRegs] = useState<GenericRecord[]>([]);
  const [cases, setCases] = useState<GenericRecord[]>([]);
  const [documents, setDocuments] = useState<GenericRecord[]>([]);
  const [contracts, setContracts] = useState<GenericRecord[]>([]);
  const [transfers, setTransfers] = useState<GenericRecord[]>([]);
  const [stats, setStats] = useState<GenericRecord[] | null>(null);
  const [matchStats, setMatchStats] = useState<GenericRecord[]>([]);
  const [rankings, setRankings] = useState<GenericRecord[]>([]);
  const [perfAnalytics, setPerfAnalytics] = useState<GenericRecord | null>(null);
  const [suspensions, setSuspensions] = useState<GenericRecord[]>([]);
  const [selectedCaseId, setSelectedCaseId] = useState('');
  const [caseAppeals, setCaseAppeals] = useState<GenericRecord[]>([]);
  const [appealReason, setAppealReason] = useState('');
  const [docType, setDocType] = useState('ID_CARD');
  const [docFile, setDocFile] = useState<File | null>(null);
  const [docBusy, setDocBusy] = useState(false);
  const [msg, setMsg] = useState<string | null>(null);
  const [err, setErr] = useState<string | null>(null);

  const load = useCallback(async () => {
    try {
      const p = await api.athlete.getMyAthleteProfile();
      setProfile(p);
      setDisplayName(String(p.displayName || ''));
      setPhoneNumber(String(p.phoneNumber || ''));
      if (p?.id) {
        const id = String(p.id);
        const [r, c, docs, cnt, trf, st, ms, rnk, perf, susp] = await Promise.all([
          api.athlete.getAthleteRegistrations(id),
          api.athlete.getAthleteDisciplinaryCases(id),
          api.athlete.listAthleteDocuments(id).catch(() => []),
          api.athlete.getAthleteContracts(id).catch(() => []),
          api.athlete.getAthleteTransfers(id).catch(() => []),
          api.athlete.getAthleteStatistics(id).catch(() => null),
          api.athlete.getAthleteMatchStatistics(id).catch(() => []),
          api.athlete.getAthleteRankings(id).catch(() => []),
          api.disciplineNotifyAnalytics.getAthletePerformanceAnalytics(id).catch(() => null),
          api.athlete.getAthleteSuspensions(id).catch(() => []),
        ]);
        setRegs(r || []);
        setCases(c || []);
        setDocuments(Array.isArray(docs) ? docs : []);
        setContracts(Array.isArray(cnt) ? cnt : []);
        setTransfers(Array.isArray(trf) ? trf : []);
        setStats(st);
        setMatchStats(Array.isArray(ms) ? ms : []);
        setRankings(Array.isArray(rnk) ? rnk : []);
        setPerfAnalytics(perf);
        setSuspensions(Array.isArray(susp) ? susp : []);
      }
    } catch (error) {
      setErr(error instanceof ApiClientError ? error.message : 'Unable to load linked athlete details');
    }
  }, [api]);

  useEffect(() => {
    void load();
  }, [load]);

  useEffect(() => {
    if (!selectedCaseId) return;
    void api.disciplineNotifyAnalytics.listCaseAppeals(selectedCaseId).then((a) => setCaseAppeals(a || [])).catch(() => setCaseAppeals([]));
  }, [api, selectedCaseId]);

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

      <div className="lx-card">
        <h3 style={{ marginTop: 0 }}>My Performance & Career Summary</h3>
        <div className="lx-muted" style={{ fontSize: 12 }}>
          Contracts: {contracts.length} • Transfers: {transfers.length} • Match Stats: {matchStats.length} • Rankings: {rankings.length} • Suspensions: {suspensions.length}
        </div>
        <div className="lx-muted" style={{ fontSize: 12, marginTop: 4 }}>
          Stats: {stats ? JSON.stringify(stats) : 'N/A'} | Performance: {perfAnalytics ? JSON.stringify(perfAnalytics) : 'N/A'}
        </div>
      </div>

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

        <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
          <h3 style={{ margin: 0 }}>My Documents ({documents.length})</h3>
          {Boolean(profile?.id) && (
            <form
              onSubmit={async (e) => {
                e.preventDefault();
                if (!docFile) { setErr('Please select a document file'); return; }
                setDocBusy(true); setErr(null); setMsg(null);
                try {
                  const fd = new FormData();
                  fd.append('file', docFile);
                  fd.append('documentType', docType);
                  await api.athlete.addAthleteDocument(String(profile?.id), fd);
                  setDocFile(null);
                  setMsg('Document uploaded');
                  await load();
                } catch (error: any) {
                  setErr(error?.message || 'Document upload failed');
                } finally {
                  setDocBusy(false);
                }
              }}
              style={{ display: 'grid', gridTemplateColumns: '1fr 1fr auto', gap: 6 }}
            >
              <input className="lx-input" placeholder="Document Type" value={docType} onChange={(e) => setDocType(e.target.value)} required />
              <input type="file" accept=".jpg,.jpeg,.png,.webp,.pdf" onChange={(e) => setDocFile(e.target.files?.[0] || null)} required />
              <button disabled={docBusy} type="submit" className="lx-btn lx-btn-primary">{docBusy ? 'Uploading...' : 'Upload'}</button>
            </form>
          )}
          <DataTable
            rows={documents}
            keyExtractor={(r, i) => `${r.id || i}`}
            columns={[
              { key: 'type', header: 'Type', render: (r) => String(r.documentType || '') },
              { key: 'status', header: 'Verification', render: (r) => <StatusBadge status={String(r.verificationStatus || 'PENDING')} /> },
            ]}
          />
        </div>
      </div>

      <div className="lx-card">
        <h3 style={{ marginTop: 0 }}>Disciplinary History & Appeals ({cases.length})</h3>
        <DataTable
          rows={cases}
          keyExtractor={(r, i) => `${r.id || i}`}
          columns={[
            {
              key: 'title',
              header: 'Case',
              render: (r) => (
                <button type="button" className="lx-btn lx-btn-outline" onClick={() => setSelectedCaseId(String(r.id))}>
                  {String(r.title || r.caseNumber || r.id)}
                </button>
              ),
            },
            { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.status)} /> },
          ]}
        />
        {selectedCaseId && (
          <div style={{ marginTop: 12, display: 'flex', flexDirection: 'column', gap: 8 }}>
            <h4 style={{ margin: 0 }}>Appeals for Case {selectedCaseId.slice(0, 8)} ({caseAppeals.length})</h4>
            <form
              onSubmit={async (e) => {
                e.preventDefault();
                await api.disciplineNotifyAnalytics.createAppeal(selectedCaseId, { reason: appealReason });
                setAppealReason('');
                setMsg('Appeal submitted');
                const updated = await api.disciplineNotifyAnalytics.listCaseAppeals(selectedCaseId);
                setCaseAppeals(updated || []);
              }}
              style={{ display: 'flex', gap: 8 }}
            >
              <input className="lx-input" placeholder="Appeal grounds / reason" value={appealReason} onChange={(e) => setAppealReason(e.target.value)} required />
              <button type="submit" className="lx-btn lx-btn-gold">Submit Appeal</button>
            </form>
          </div>
        )}
      </div>
    </div>
  );
}
