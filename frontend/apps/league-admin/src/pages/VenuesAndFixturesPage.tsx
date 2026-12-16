import React, { useCallback, useEffect, useState } from 'react';
import { ApiClientError, DataTable, GenericRecord, StatusBadge, useAuth } from '@leaguenex/shared';

export function VenuesAndFixturesPage() {
  const { api } = useAuth();
  const [venues, setVenues] = useState<GenericRecord[]>([]);
  const [fixtures, setFixtures] = useState<GenericRecord[]>([]);
  const [orgs, setOrgs] = useState<GenericRecord[]>([]);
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
              { key: 'name', header: 'Venue', render: (r) => <strong>{String(r.name)}</strong> },
              { key: 'city', header: 'City', render: (r) => String(r.city || '') },
              { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.status)} /> },
            ]}
          />
        </div>

        <div className="lx-card">
          <h3 style={{ marginTop: 0 }}>Fixtures ({fixtures.length})</h3>
          <DataTable
            rows={fixtures}
            keyExtractor={(r) => String(r.id)}
            columns={[
              { key: 'id', header: 'Fixture', render: (r) => String(r.id).slice(0, 8) },
              { key: 'kickoff', header: 'Start Time', render: (r) => r.scheduledStartAt ? new Date(String(r.scheduledStartAt)).toLocaleString() : 'TBD' },
              { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.status)} /> },
              {
                key: 'act',
                header: 'Confirm',
                render: (r) => r.status === 'SCHEDULED' ? (
                  <button type="button" className="lx-btn lx-btn-gold" onClick={() => void api.compVenueFixture.confirmFixture(String(r.id)).then(load)}>Confirm</button>
                ) : '—',
              },
            ]}
          />
        </div>
      </div>
    </div>
  );
}
