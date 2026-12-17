import React, { useCallback, useEffect, useState } from 'react';
import { ApiClientError, DataTable, GenericRecord, StatusBadge, useAuth } from '@leaguenex/shared';

export function VenuesAndFixturesPage() {
  const { api } = useAuth();
  const [venues, setVenues] = useState<GenericRecord[]>([]);
  const [fixtures, setFixtures] = useState<GenericRecord[]>([]);
  const [orgs, setOrgs] = useState<GenericRecord[]>([]);
  const [selectedVenueId, setSelectedVenueId] = useState('');
  const [venueDetail, setVenueDetail] = useState<GenericRecord | null>(null);
  const [venueEditName, setVenueEditName] = useState('');
  const [availabilities, setAvailabilities] = useState<GenericRecord[]>([]);
  const [venueSchedule, setVenueSchedule] = useState<GenericRecord[]>([]);
  const [availForm, setAvailForm] = useState({ startAt: '', endAt: '', isAvailable: true });

  const [selectedFixtureId, setSelectedFixtureId] = useState('');
  const [fixtureDetail, setFixtureDetail] = useState<GenericRecord | null>(null);
  const [fixtureEditNotes, setFixtureEditNotes] = useState('');
  const [officials, setOfficials] = useState<GenericRecord[]>([]);
  const [officialForm, setOfficialForm] = useState({ officialUserId: '', officialRole: 'REFEREE' });
  const [fixtureForm, setFixtureForm] = useState({ competitionId: '', homeTeamId: '', awayTeamId: '', venueId: '', scheduledStartAt: '' });
  const [generateCompId, setGenerateCompId] = useState('');
  const [conflictResult, setConflictResult] = useState<GenericRecord | null>(null);

  const [venueForm, setVenueForm] = useState({ organizationId: '', name: '', city: '', countryCode: 'IN', capacity: '25000' });
  const [msg, setMsg] = useState<string | null>(null);
  const [err, setErr] = useState<string | null>(null);

  const load = useCallback(async () => {
    try {
      const [v, f, o] = await Promise.all([
        api.compVenueFixture.listVenues({ page: 0, size: 25 }),
        api.compVenueFixture.listFixtures({ page: 0, size: 25 }),
        api.orgSport.listOrganizations({ page: 0, size: 25 }),
      ]);
      setVenues(v.content || []);
      setFixtures(f.content || []);
      setOrgs(o.content || []);
    } catch (error) {
      setErr(error instanceof ApiClientError ? error.message : 'Unable to load venues and fixtures');
    }
  }, [api]);

  const loadVenueSub = useCallback(async (venueId: string) => {
    if (!venueId) return;
    const [detail, avail, sched] = await Promise.all([
      api.compVenueFixture.getVenue(venueId),
      api.compVenueFixture.listVenueAvailability(venueId).catch(() => []),
      api.compVenueFixture.getVenueSchedule(venueId).catch(() => []),
    ]);
    setVenueDetail(detail);
    setVenueEditName(String(detail.name || ''));
    setAvailabilities(Array.isArray(avail) ? avail : []);
    setVenueSchedule(Array.isArray(sched) ? sched : []);
  }, [api]);

  const loadFixtureSub = useCallback(async (fixtureId: string) => {
    if (!fixtureId) return;
    const [detail, offs] = await Promise.all([
      api.compVenueFixture.getFixture(fixtureId),
      api.compVenueFixture.listFixtureOfficials(fixtureId).catch(() => []),
    ]);
    setFixtureDetail(detail);
    setFixtureEditNotes(String(detail.notes || ''));
    setOfficials(Array.isArray(offs) ? offs : []);
  }, [api]);

  useEffect(() => {
    void load();
  }, [load]);

  useEffect(() => {
    if (selectedVenueId) void loadVenueSub(selectedVenueId);
  }, [selectedVenueId, loadVenueSub]);

  useEffect(() => {
    if (selectedFixtureId) void loadFixtureSub(selectedFixtureId);
  }, [selectedFixtureId, loadFixtureSub]);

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
            await api.compVenueFixture.createVenue({
              ...venueForm,
              capacity: Number(venueForm.capacity) || 1000,
            });
            setMsg('Venue created');
            await load();
          } catch (error) {
            setErr(error instanceof ApiClientError ? error.message : 'Venue creation failed');
          }
        }}
        style={{ display: 'grid', gridTemplateColumns: '1fr 1fr 1fr 1fr auto', gap: 8, alignItems: 'end' }}
      >
        <div>
          <label className="lx-label">Organization</label>
          <select className="lx-select" value={venueForm.organizationId} onChange={(e) => setVenueForm({ ...venueForm, organizationId: e.target.value })} required>
            <option value="">Select Org...</option>
            {orgs.map((o) => <option key={String(o.id)} value={String(o.id)}>{String(o.name)}</option>)}
          </select>
        </div>
        <div>
          <label className="lx-label">Venue Name</label>
          <input className="lx-input" value={venueForm.name} onChange={(e) => setVenueForm({ ...venueForm, name: e.target.value })} required />
        </div>
        <div>
          <label className="lx-label">City</label>
          <input className="lx-input" value={venueForm.city} onChange={(e) => setVenueForm({ ...venueForm, city: e.target.value })} required />
        </div>
        <div>
          <label className="lx-label">Capacity</label>
          <input type="number" className="lx-input" value={venueForm.capacity} onChange={(e) => setVenueForm({ ...venueForm, capacity: e.target.value })} />
        </div>
        <button type="submit" className="lx-btn lx-btn-primary">Add Venue</button>
      </form>

      <div className="lx-grid-2">
        <div className="lx-card">
          <h3 style={{ marginTop: 0 }}>Venues ({venues.length})</h3>
          <DataTable
            rows={venues}
            keyExtractor={(r) => String(r.id)}
            columns={[
              {
                key: 'name',
                header: 'Venue',
                render: (r) => (
                  <button type="button" className="lx-btn lx-btn-outline" onClick={() => setSelectedVenueId(String(r.id))}>
                    {String(r.name)}
                  </button>
                ),
              },
              { key: 'city', header: 'City', render: (r) => String(r.city || '') },
              { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.status)} /> },
              {
                key: 'act',
                header: 'Toggle',
                render: (r) => (
                  <button
                    type="button"
                    className="lx-btn lx-btn-outline"
                    onClick={() => void api.compVenueFixture.updateVenueStatus(String(r.id), r.status === 'ACTIVE' ? 'MAINTENANCE' : 'ACTIVE').then(load)}
                  >
                    {r.status === 'ACTIVE' ? 'Maintenance' : 'Activate'}
                  </button>
                ),
              },
            ]}
          />
        </div>

        <div className="lx-card">
          <h3 style={{ marginTop: 0 }}>Fixtures ({fixtures.length})</h3>
          <DataTable
            rows={fixtures}
            keyExtractor={(r) => String(r.id)}
            columns={[
              {
                key: 'id',
                header: 'Fixture',
                render: (r) => (
                  <button type="button" className="lx-btn lx-btn-outline" onClick={() => setSelectedFixtureId(String(r.id))}>
                    {String(r.id).slice(0, 8)}
                  </button>
                ),
              },
              { key: 'kickoff', header: 'Start Time', render: (r) => r.scheduledStartAt ? new Date(String(r.scheduledStartAt)).toLocaleString() : 'TBD' },
              { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.status)} /> },
              {
                key: 'act',
                header: 'Actions',
                render: (r) => (
                  <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
                    {r.status === 'SCHEDULED' && (
                      <button type="button" className="lx-btn lx-btn-gold" onClick={() => void api.compVenueFixture.confirmFixture(String(r.id)).then(load)}>Confirm</button>
                    )}
                    <button type="button" className="lx-btn lx-btn-outline" onClick={() => void api.compVenueFixture.postponeFixture(String(r.id), 'Weather').then(load)}>Postpone</button>
                    <button type="button" className="lx-btn lx-btn-danger" onClick={() => void api.compVenueFixture.cancelFixture(String(r.id), 'Cancelled').then(load)}>Cancel</button>
                  </div>
                ),
              },
            ]}
          />
        </div>
      </div>

      <div className="lx-grid-2">
        <form
          className="lx-card"
          onSubmit={async (e) => {
            e.preventDefault();
            await api.compVenueFixture.createFixture(
              {
                competitionId: fixtureForm.competitionId,
                homeTeamId: fixtureForm.homeTeamId,
                awayTeamId: fixtureForm.awayTeamId,
                venueId: fixtureForm.venueId || undefined,
                scheduledStartAt: fixtureForm.scheduledStartAt ? new Date(fixtureForm.scheduledStartAt).toISOString() : undefined,
              },
              `fix-${Date.now()}`
            );
            setMsg('Fixture created');
            await load();
          }}
          style={{ display: 'flex', flexDirection: 'column', gap: 8 }}
        >
          <h3 style={{ margin: 0 }}>Create / Check Fixture</h3>
          <input className="lx-input" placeholder="Competition UUID" value={fixtureForm.competitionId} onChange={(e) => setFixtureForm({ ...fixtureForm, competitionId: e.target.value })} required />
          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 6 }}>
            <input className="lx-input" placeholder="Home Team UUID" value={fixtureForm.homeTeamId} onChange={(e) => setFixtureForm({ ...fixtureForm, homeTeamId: e.target.value })} required />
            <input className="lx-input" placeholder="Away Team UUID" value={fixtureForm.awayTeamId} onChange={(e) => setFixtureForm({ ...fixtureForm, awayTeamId: e.target.value })} required />
          </div>
          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 6 }}>
            <input className="lx-input" placeholder="Venue UUID (opt)" value={fixtureForm.venueId} onChange={(e) => setFixtureForm({ ...fixtureForm, venueId: e.target.value })} />
            <input type="datetime-local" className="lx-input" value={fixtureForm.scheduledStartAt} onChange={(e) => setFixtureForm({ ...fixtureForm, scheduledStartAt: e.target.value })} />
          </div>
          <div style={{ display: 'flex', gap: 8 }}>
            <button type="submit" className="lx-btn lx-btn-primary">Create Fixture</button>
            <button
              type="button"
              className="lx-btn lx-btn-outline"
              onClick={async () => {
                const res = await api.compVenueFixture.checkFixtureConflicts(fixtureForm);
                setConflictResult(res);
              }}
            >
              Check Conflicts
            </button>
          </div>
          {conflictResult && <pre style={{ fontSize: 11 }}>{JSON.stringify(conflictResult, null, 2)}</pre>}
        </form>

        <form
          className="lx-card"
          onSubmit={async (e) => {
            e.preventDefault();
            await api.compVenueFixture.generateFixtures({ competitionId: generateCompId });
            setMsg('Fixtures generated');
            await load();
          }}
          style={{ display: 'flex', flexDirection: 'column', gap: 8 }}
        >
          <h3 style={{ margin: 0 }}>Auto-Generate Round-Robin Fixtures</h3>
          <input className="lx-input" placeholder="Competition UUID" value={generateCompId} onChange={(e) => setGenerateCompId(e.target.value)} required />
          <button type="submit" className="lx-btn lx-btn-gold">Generate Fixtures</button>
        </form>
      </div>

      {selectedVenueId && venueDetail && (
        <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
          <h3 style={{ margin: 0 }}>Venue Detail & Availability: {String(venueDetail.name)}</h3>
          <form
            onSubmit={async (e) => {
              e.preventDefault();
              await api.compVenueFixture.updateVenue(selectedVenueId, { name: venueEditName });
              setMsg('Venue updated');
              await load();
              await loadVenueSub(selectedVenueId);
            }}
            style={{ display: 'flex', gap: 8 }}
          >
            <input className="lx-input" value={venueEditName} onChange={(e) => setVenueEditName(e.target.value)} />
            <button type="submit" className="lx-btn lx-btn-primary">Update Venue</button>
          </form>

          <form
            onSubmit={async (e) => {
              e.preventDefault();
              await api.compVenueFixture.createVenueAvailability(selectedVenueId, {
                startAt: new Date(availForm.startAt).toISOString(),
                endAt: new Date(availForm.endAt).toISOString(),
                available: availForm.isAvailable,
              });
              setMsg('Availability slot added');
              await loadVenueSub(selectedVenueId);
            }}
            style={{ display: 'grid', gridTemplateColumns: '1fr 1fr auto', gap: 8 }}
          >
            <input type="datetime-local" className="lx-input" value={availForm.startAt} onChange={(e) => setAvailForm({ ...availForm, startAt: e.target.value })} required />
            <input type="datetime-local" className="lx-input" value={availForm.endAt} onChange={(e) => setAvailForm({ ...availForm, endAt: e.target.value })} required />
            <button type="submit" className="lx-btn lx-btn-primary">Add Availability</button>
          </form>

          <DataTable
            rows={availabilities}
            keyExtractor={(r) => String(r.id)}
            columns={[
              { key: 'start', header: 'Start', render: (r) => String(r.startAt || '') },
              { key: 'end', header: 'End', render: (r) => String(r.endAt || '') },
              {
                key: 'act',
                header: 'Actions',
                render: (r) => (
                  <div style={{ display: 'flex', gap: 6 }}>
                    <button type="button" className="lx-btn lx-btn-outline" onClick={() => void api.compVenueFixture.updateVenueAvailability(selectedVenueId, String(r.id), { available: !r.available }).then(() => loadVenueSub(selectedVenueId))}>
                      Toggle
                    </button>
                    <button type="button" className="lx-btn lx-btn-danger" onClick={() => void api.compVenueFixture.deleteVenueAvailability(selectedVenueId, String(r.id)).then(() => loadVenueSub(selectedVenueId))}>
                      Delete
                    </button>
                  </div>
                ),
              },
            ]}
          />
          <div className="lx-muted" style={{ fontSize: 12 }}>Scheduled venue events: {venueSchedule.length}</div>
        </div>
      )}

      {selectedFixtureId && fixtureDetail && (
        <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
          <h3 style={{ margin: 0 }}>Fixture Detail & Officials: {String(fixtureDetail.id).slice(0, 8)}</h3>
          <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
            <input className="lx-input" style={{ flex: 1 }} placeholder="Fixture Notes" value={fixtureEditNotes} onChange={(e) => setFixtureEditNotes(e.target.value)} />
            <button type="button" className="lx-btn lx-btn-primary" onClick={() => void api.compVenueFixture.updateFixture(selectedFixtureId, { notes: fixtureEditNotes }).then(() => loadFixtureSub(selectedFixtureId))}>
              Save Notes
            </button>
            <button type="button" className="lx-btn lx-btn-outline" onClick={() => void api.compVenueFixture.scheduleFixture(selectedFixtureId, { scheduledStartAt: new Date(Date.now() + 86400000).toISOString() }).then(load)}>
              Schedule +1d
            </button>
            <button type="button" className="lx-btn lx-btn-outline" onClick={() => void api.compVenueFixture.rescheduleFixture(selectedFixtureId, { scheduledStartAt: new Date(Date.now() + 172800000).toISOString() }).then(load)}>
              Reschedule +2d
            </button>
          </div>

          <form
            onSubmit={async (e) => {
              e.preventDefault();
              await api.compVenueFixture.assignFixtureOfficial(selectedFixtureId, officialForm);
              setOfficialForm({ officialUserId: '', officialRole: 'REFEREE' });
              setMsg('Official assigned');
              await loadFixtureSub(selectedFixtureId);
            }}
            style={{ display: 'grid', gridTemplateColumns: '2fr 1fr auto', gap: 6 }}
          >
            <input className="lx-input" placeholder="Official User UUID" value={officialForm.officialUserId} onChange={(e) => setOfficialForm({ ...officialForm, officialUserId: e.target.value })} required />
            <select className="lx-select" value={officialForm.officialRole} onChange={(e) => setOfficialForm({ ...officialForm, officialRole: e.target.value })}>
              <option value="REFEREE">REFEREE</option>
              <option value="ASSISTANT_REFEREE">ASSISTANT_REFEREE</option>
              <option value="FOURTH_OFFICIAL">FOURTH_OFFICIAL</option>
            </select>
            <button type="submit" className="lx-btn lx-btn-primary">Assign Official</button>
          </form>

          <DataTable
            rows={officials}
            keyExtractor={(r) => String(r.id)}
            columns={[
              { key: 'user', header: 'Official', render: (r) => String(r.officialUserId || '') },
              { key: 'role', header: 'Role', render: (r) => String(r.officialRole || '') },
              { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.assignmentStatus || 'ASSIGNED')} /> },
              {
                key: 'act',
                header: 'Actions',
                render: (r) => (
                  <div style={{ display: 'flex', gap: 6 }}>
                    <button type="button" className="lx-btn lx-btn-gold" onClick={() => void api.compVenueFixture.updateFixtureOfficialStatus(selectedFixtureId, String(r.id), 'CONFIRMED').then(() => loadFixtureSub(selectedFixtureId))}>
                      Confirm
                    </button>
                    <button type="button" className="lx-btn lx-btn-danger" onClick={() => void api.compVenueFixture.removeFixtureOfficial(selectedFixtureId, String(r.id)).then(() => loadFixtureSub(selectedFixtureId))}>
                      Remove
                    </button>
                  </div>
                ),
              },
            ]}
          />
        </div>
      )}
    </div>
  );
}
