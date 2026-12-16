import React, { useCallback, useEffect, useState } from 'react';
import { ApiClientError, DataTable, GenericRecord, StatusBadge, useAuth } from '@leaguenex/shared';

export function OrganizationsAndSportsPage() {
  const { api } = useAuth();
  const [orgs, setOrgs] = useState<GenericRecord[]>([]);
  const [sports, setSports] = useState<GenericRecord[]>([]);
  const [orgForm, setOrgForm] = useState({ name: '', slug: '', organizationType: 'LEAGUE_OPERATOR', countryCode: 'IN', timezone: 'Asia/Kolkata' });
  const [sportForm, setSportForm] = useState({ code: '', name: '', description: '' });
  const [msg, setMsg] = useState<string | null>(null);
  const [err, setErr] = useState<string | null>(null);

  const load = useCallback(async () => {
    try {
      const [o, s] = await Promise.all([
        api.orgSport.listOrganizations({ page: 0, size: 30 }),
        api.orgSport.listSports(),
      ]);
      setOrgs(o.content || []);
      setSports(s || []);
    } catch (error) {
      setErr(error instanceof ApiClientError ? error.message : 'Failed to load organizations and sports');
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
              await api.orgSport.createOrganization(orgForm);
              setMsg('Organization created');
              setOrgForm({ name: '', slug: '', organizationType: 'LEAGUE_OPERATOR', countryCode: 'IN', timezone: 'Asia/Kolkata' });
              await load();
            } catch (error) {
              setErr(error instanceof ApiClientError ? error.message : 'Failed to create organization');
            }
          }}
          style={{ display: 'flex', flexDirection: 'column', gap: 10 }}
        >
          <h3 style={{ margin: 0 }}>Create Organization</h3>
          <input className="lx-input" placeholder="Organization Name" value={orgForm.name} onChange={(e) => setOrgForm({ ...orgForm, name: e.target.value })} required />
          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 8 }}>
            <input className="lx-input" placeholder="Slug (e.g. bcci)" value={orgForm.slug} onChange={(e) => setOrgForm({ ...orgForm, slug: e.target.value })} required />
            <input className="lx-input" placeholder="Country (ISO-2)" maxLength={2} value={orgForm.countryCode} onChange={(e) => setOrgForm({ ...orgForm, countryCode: e.target.value.toUpperCase() })} />
          </div>
          <button type="submit" className="lx-btn lx-btn-primary">Create Organization</button>
        </form>

        <form
          className="lx-card"
          onSubmit={async (e) => {
            e.preventDefault();
            setErr(null);
            try {
              await api.orgSport.createSport(sportForm);
              setMsg('Sport registered');
              setSportForm({ code: '', name: '', description: '' });
              await load();
            } catch (error) {
              setErr(error instanceof ApiClientError ? error.message : 'Failed to register sport');
            }
          }}
          style={{ display: 'flex', flexDirection: 'column', gap: 10 }}
        >
          <h3 style={{ margin: 0 }}>Create Sport</h3>
          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 8 }}>
            <input className="lx-input" placeholder="Code (e.g. HOCKEY)" value={sportForm.code} onChange={(e) => setSportForm({ ...sportForm, code: e.target.value.toUpperCase() })} required />
            <input className="lx-input" placeholder="Name" value={sportForm.name} onChange={(e) => setSportForm({ ...sportForm, name: e.target.value })} required />
          </div>
          <input className="lx-input" placeholder="Description" value={sportForm.description} onChange={(e) => setSportForm({ ...sportForm, description: e.target.value })} />
          <button type="submit" className="lx-btn lx-btn-primary">Register Sport</button>
        </form>
      </div>

      <div className="lx-grid-2">
        <div className="lx-card">
          <h3 style={{ marginTop: 0 }}>Organizations ({orgs.length})</h3>
          <DataTable
            rows={orgs}
            keyExtractor={(r) => String(r.id)}
            columns={[
              { key: 'name', header: 'Name', render: (r) => <strong>{String(r.name)}</strong> },
              { key: 'slug', header: 'Slug', render: (r) => String(r.slug) },
              { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.status)} /> },
            ]}
          />
        </div>
        <div className="lx-card">
          <h3 style={{ marginTop: 0 }}>Supported Sports ({sports.length})</h3>
          <DataTable
            rows={sports}
            keyExtractor={(r) => String(r.id || r.code)}
            columns={[
              { key: 'code', header: 'Code', render: (r) => <strong>{String(r.code)}</strong> },
              { key: 'name', header: 'Name', render: (r) => String(r.name) },
              { key: 'active', header: 'Status', render: (r) => <StatusBadge status={r.active === false ? 'INACTIVE' : 'ACTIVE'} /> },
            ]}
          />
        </div>
      </div>
    </div>
  );
}
