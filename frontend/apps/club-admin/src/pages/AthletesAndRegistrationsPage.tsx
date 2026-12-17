import React, { useCallback, useEffect, useState } from 'react';
import { ApiClientError, DataTable, GenericRecord, StatusBadge, useAuth } from '@leaguenex/shared';

export function AthletesAndRegistrationsPage() {
  const { api } = useAuth();
  const [athletes, setAthletes] = useState<GenericRecord[]>([]);
  const [registrations, setRegistrations] = useState<GenericRecord[]>([]);
  const [selectedAthleteId, setSelectedAthleteId] = useState('');
  const [athleteDetail, setAthleteDetail] = useState<GenericRecord | null>(null);
  const [athleteEditName, setAthleteEditName] = useState('');
  const [sportProfiles, setSportProfiles] = useState<GenericRecord[]>([]);
  const [selectedProfile, setSelectedProfile] = useState<GenericRecord | null>(null);
  const [documents, setDocuments] = useState<GenericRecord[]>([]);
  const [selectedDoc, setSelectedDoc] = useState<GenericRecord | null>(null);
  const [userLink, setUserLink] = useState<GenericRecord | null>(null);
  const [linkUserId, setLinkUserId] = useState('');
  const [athleteContracts, setAthleteContracts] = useState<GenericRecord[]>([]);
  const [athleteTransfers, setAthleteTransfers] = useState<GenericRecord[]>([]);
  const [athleteStats, setAthleteStats] = useState<GenericRecord[] | null>(null);
  const [athleteMatchStats, setAthleteMatchStats] = useState<GenericRecord[]>([]);
  const [athleteRankings, setAthleteRankings] = useState<GenericRecord[]>([]);
  const [athleteSuspensions, setAthleteSuspensions] = useState<GenericRecord[]>([]);

  const [profileForm, setProfileForm] = useState({ sportCode: 'FOOTBALL', primaryPosition: 'FORWARD', jerseyPreference: '10' });
  const [docForm, setDocForm] = useState({ documentType: 'PASSPORT', fileUploadId: '' });

  const [selectedRegId, setSelectedRegId] = useState('');
  const [regDetail, setRegDetail] = useState<GenericRecord | null>(null);
  const [regHistory, setRegHistory] = useState<GenericRecord[]>([]);
  const [regJerseyEdit, setRegJerseyEdit] = useState('');
  const [selectedRegIds, setSelectedRegIds] = useState<string[]>([]);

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

  const loadAthlete360 = useCallback(async (athleteId: string) => {
    if (!athleteId) return;
    const [detail, profiles, docs, link, contracts, transfers, stats, matchStats, rankings, suspensions] = await Promise.all([
      api.athlete.getAthlete(athleteId),
      api.athlete.listSportProfiles(athleteId).catch(() => []),
      api.athlete.listAthleteDocuments(athleteId).catch(() => []),
      api.athlete.getAthleteUserLink(athleteId).catch(() => null),
      api.athlete.getAthleteContracts(athleteId).catch(() => []),
      api.athlete.getAthleteTransfers(athleteId).catch(() => []),
      api.athlete.getAthleteStatistics(athleteId).catch(() => null),
      api.athlete.getAthleteMatchStatistics(athleteId).catch(() => []),
      api.athlete.getAthleteRankings(athleteId).catch(() => []),
      api.athlete.getAthleteSuspensions(athleteId).catch(() => []),
    ]);
    setAthleteDetail(detail);
    setAthleteEditName(String(detail.firstName || ''));
    setSportProfiles(Array.isArray(profiles) ? profiles : []);
    setDocuments(Array.isArray(docs) ? docs : []);
    setUserLink(link);
    setAthleteContracts(Array.isArray(contracts) ? contracts : []);
    setAthleteTransfers(Array.isArray(transfers) ? transfers : []);
    setAthleteStats(stats);
    setAthleteMatchStats(Array.isArray(matchStats) ? matchStats : []);
    setAthleteRankings(Array.isArray(rankings) ? rankings : []);
    setAthleteSuspensions(Array.isArray(suspensions) ? suspensions : []);
  }, [api]);

  const loadRegDetail = useCallback(async (regId: string) => {
    if (!regId) return;
    const [detail, hist] = await Promise.all([
      api.regContractTransfer.getRegistration(regId),
      api.regContractTransfer.getRegistrationHistory(regId).catch(() => []),
    ]);
    setRegDetail(detail);
    setRegJerseyEdit(String(detail.jerseyNumber ?? ''));
    setRegHistory(Array.isArray(hist) ? hist : []);
  }, [api]);

  useEffect(() => {
    void load();
  }, [load]);

  useEffect(() => {
    if (selectedAthleteId) void loadAthlete360(selectedAthleteId);
  }, [selectedAthleteId, loadAthlete360]);

  useEffect(() => {
    if (selectedRegId) void loadRegDetail(selectedRegId);
  }, [selectedRegId, loadRegDetail]);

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
              {
                key: 'name',
                header: 'Athlete',
                render: (r) => (
                  <button type="button" className="lx-btn lx-btn-outline" onClick={() => setSelectedAthleteId(String(r.id))}>
                    {String(r.firstName)} {String(r.lastName)}
                  </button>
                ),
              },
              { key: 'nat', header: 'Country', render: (r) => String(r.nationality || '—') },
              { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.status)} /> },
              {
                key: 'act',
                header: 'Actions',
                render: (r) => (
                  <div style={{ display: 'flex', gap: 6 }}>
                    <button type="button" className="lx-btn lx-btn-outline" onClick={() => void api.athlete.updateAthleteStatus(String(r.id), r.status === 'ACTIVE' ? 'INACTIVE' : 'ACTIVE').then(load)}>
                      Toggle
                    </button>
                    <button type="button" className="lx-btn lx-btn-danger" onClick={() => void api.athlete.retireAthlete(String(r.id)).then(load)}>
                      Retire
                    </button>
                  </div>
                ),
              },
            ]}
          />
        </div>

        <div className="lx-card">
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 8 }}>
            <h3 style={{ margin: 0 }}>Registrations ({registrations.length})</h3>
            {selectedRegIds.length > 0 && (
              <button
                type="button"
                className="lx-btn lx-btn-gold"
                onClick={async () => {
                  await api.regContractTransfer.bulkApproveRegistrations(selectedRegIds);
                  setSelectedRegIds([]);
                  setMsg('Bulk approved registrations');
                  await load();
                }}
              >
                Bulk Approve ({selectedRegIds.length})
              </button>
            )}
          </div>
          <DataTable
            rows={registrations}
            keyExtractor={(r) => String(r.id)}
            columns={[
              {
                key: 'sel',
                header: 'Sel',
                render: (r) => (
                  <input
                    type="checkbox"
                    checked={selectedRegIds.includes(String(r.id))}
                    onChange={(e) =>
                      setSelectedRegIds((prev) => (e.target.checked ? [...prev, String(r.id)] : prev.filter((id) => id !== String(r.id))))
                    }
                  />
                ),
              },
              {
                key: 'ath',
                header: 'Athlete',
                render: (r) => (
                  <button type="button" className="lx-btn lx-btn-outline" onClick={() => setSelectedRegId(String(r.id))}>
                    {String(r.athleteId).slice(0, 8)}
                  </button>
                ),
              },
              { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.status)} /> },
              {
                key: 'act',
                header: 'Review',
                render: (r) => (
                  <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
                    {r.status === 'PENDING' && (
                      <>
                        <button type="button" className="lx-btn lx-btn-gold" onClick={() => void api.regContractTransfer.approveRegistration(String(r.id)).then(load)}>Approve</button>
                        <button type="button" className="lx-btn lx-btn-outline" onClick={() => void api.regContractTransfer.requestRegistrationChanges(String(r.id), 'Need clearer ID scan').then(load)}>Req Changes</button>
                        <button type="button" className="lx-btn lx-btn-danger" onClick={() => void api.regContractTransfer.rejectRegistration(String(r.id), 'Rejected by club admin').then(load)}>Reject</button>
                      </>
                    )}
                    <button type="button" className="lx-btn lx-btn-outline" onClick={() => void api.regContractTransfer.withdrawRegistration(String(r.id), 'Withdrawn by club').then(load)}>
                      Withdraw
                    </button>
                  </div>
                ),
              },
            ]}
          />
        </div>
      </div>

      {selectedAthleteId && athleteDetail && (
        <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
          <h3 style={{ margin: 0 }}>Athlete 360: {String(athleteDetail.firstName)} {String(athleteDetail.lastName)}</h3>
          <form
            onSubmit={async (e) => {
              e.preventDefault();
              await api.athlete.updateAthlete(selectedAthleteId, { firstName: athleteEditName });
              setMsg('Athlete updated');
              await load();
              await loadAthlete360(selectedAthleteId);
            }}
            style={{ display: 'flex', gap: 8 }}
          >
            <input className="lx-input" value={athleteEditName} onChange={(e) => setAthleteEditName(e.target.value)} />
            <button type="submit" className="lx-btn lx-btn-primary">Update Name</button>
          </form>

          <div style={{ display: 'flex', gap: 8, alignItems: 'center', flexWrap: 'wrap' }}>
            <strong>User Account Link:</strong> {userLink ? JSON.stringify(userLink) : 'Unlinked'}
            <input className="lx-input" style={{ maxWidth: 260 }} placeholder="User UUID" value={linkUserId} onChange={(e) => setLinkUserId(e.target.value)} />
            <button type="button" className="lx-btn lx-btn-primary" onClick={() => void api.athlete.linkAthleteUser(selectedAthleteId, linkUserId).then(() => loadAthlete360(selectedAthleteId))}>Link User</button>
            <button type="button" className="lx-btn lx-btn-danger" onClick={() => void api.athlete.unlinkAthleteUser(selectedAthleteId).then(() => loadAthlete360(selectedAthleteId))}>Unlink</button>
          </div>

          <div className="lx-grid-2">
            <div>
              <h4 style={{ margin: '0 0 8px' }}>Sport Profiles ({sportProfiles.length})</h4>
              <form
                onSubmit={async (e) => {
                  e.preventDefault();
                  await api.athlete.createSportProfile(selectedAthleteId, profileForm);
                  setMsg('Sport profile added');
                  await loadAthlete360(selectedAthleteId);
                }}
                style={{ display: 'grid', gridTemplateColumns: '1fr 1fr 1fr auto', gap: 6, marginBottom: 8 }}
              >
                <input className="lx-input" placeholder="Sport Code" value={profileForm.sportCode} onChange={(e) => setProfileForm({ ...profileForm, sportCode: e.target.value })} required />
                <input className="lx-input" placeholder="Position" value={profileForm.primaryPosition} onChange={(e) => setProfileForm({ ...profileForm, primaryPosition: e.target.value })} />
                <input className="lx-input" placeholder="Jersey #" value={profileForm.jerseyPreference} onChange={(e) => setProfileForm({ ...profileForm, jerseyPreference: e.target.value })} />
                <button type="submit" className="lx-btn lx-btn-primary">Add</button>
              </form>
              {sportProfiles.map((p) => (
                <div key={String(p.sportCode)} style={{ display: 'flex', gap: 6, alignItems: 'center', marginBottom: 4 }}>
                  <span>{String(p.sportCode)} ({String(p.primaryPosition || '')})</span>
                  <button type="button" className="lx-btn lx-btn-outline" onClick={async () => setSelectedProfile(await api.athlete.getSportProfile(selectedAthleteId, String(p.sportCode)))}>Inspect</button>
                  <button type="button" className="lx-btn lx-btn-outline" onClick={() => void api.athlete.updateSportProfile(selectedAthleteId, String(p.sportCode), { primaryPosition: 'CAPTAIN' }).then(() => loadAthlete360(selectedAthleteId))}>Update</button>
                  <button type="button" className="lx-btn lx-btn-danger" onClick={() => void api.athlete.deleteSportProfile(selectedAthleteId, String(p.sportCode)).then(() => loadAthlete360(selectedAthleteId))}>Delete</button>
                </div>
              ))}
              {selectedProfile && <pre style={{ fontSize: 11 }}>{JSON.stringify(selectedProfile, null, 2)}</pre>}
            </div>

            <div>
              <h4 style={{ margin: '0 0 8px' }}>Documents ({documents.length})</h4>
              <form
                onSubmit={async (e) => {
                  e.preventDefault();
                  await api.athlete.addAthleteDocument(selectedAthleteId, docForm);
                  setMsg('Athlete document added');
                  await loadAthlete360(selectedAthleteId);
                }}
                style={{ display: 'grid', gridTemplateColumns: '1fr 1fr auto', gap: 6, marginBottom: 8 }}
              >
                <input className="lx-input" placeholder="Doc Type" value={docForm.documentType} onChange={(e) => setDocForm({ ...docForm, documentType: e.target.value })} required />
                <input className="lx-input" placeholder="File Upload UUID" value={docForm.fileUploadId} onChange={(e) => setDocForm({ ...docForm, fileUploadId: e.target.value })} required />
                <button type="submit" className="lx-btn lx-btn-primary">Add Doc</button>
              </form>
              {documents.map((d) => (
                <div key={String(d.id)} style={{ display: 'flex', gap: 6, alignItems: 'center', marginBottom: 4 }}>
                  <span>{String(d.documentType)} [{String(d.verificationStatus || 'PENDING')}]</span>
                  <button type="button" className="lx-btn lx-btn-outline" onClick={async () => setSelectedDoc(await api.athlete.getAthleteDocument(selectedAthleteId, String(d.id)))}>View</button>
                  <button type="button" className="lx-btn lx-btn-gold" onClick={() => void api.athlete.verifyAthleteDocument(selectedAthleteId, String(d.id), { verificationStatus: 'VERIFIED', note: 'Verified by admin' }).then(() => loadAthlete360(selectedAthleteId))}>Verify</button>
                  <button type="button" className="lx-btn lx-btn-danger" onClick={() => void api.athlete.deleteAthleteDocument(selectedAthleteId, String(d.id)).then(() => loadAthlete360(selectedAthleteId))}>Delete</button>
                </div>
              ))}
              {selectedDoc && <pre style={{ fontSize: 11 }}>{JSON.stringify(selectedDoc, null, 2)}</pre>}
            </div>
          </div>

          <div className="lx-muted" style={{ fontSize: 12 }}>
            Contracts: {athleteContracts.length} • Transfers: {athleteTransfers.length} • Match Stats: {athleteMatchStats.length} • Rankings: {athleteRankings.length} • Suspensions: {athleteSuspensions.length}
            <div>Aggregate Stats: {athleteStats ? JSON.stringify(athleteStats) : 'N/A'}</div>
          </div>
        </div>
      )}

      {selectedRegId && regDetail && (
        <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
          <h3 style={{ margin: 0 }}>Registration Detail: {String(regDetail.id).slice(0, 8)}</h3>
          <form
            onSubmit={async (e) => {
              e.preventDefault();
              await api.regContractTransfer.updateRegistrationJerseyNumber(selectedRegId, Number(regJerseyEdit));
              setMsg('Jersey number updated');
              await loadRegDetail(selectedRegId);
            }}
            style={{ display: 'flex', gap: 8 }}
          >
            <input type="number" className="lx-input" style={{ maxWidth: 160 }} placeholder="Jersey #" value={regJerseyEdit} onChange={(e) => setRegJerseyEdit(e.target.value)} required />
            <button type="submit" className="lx-btn lx-btn-primary">Update Jersey Number</button>
          </form>
          <div className="lx-muted" style={{ fontSize: 12 }}>History entries: {regHistory.length}</div>
        </div>
      )}
    </div>
  );
}
