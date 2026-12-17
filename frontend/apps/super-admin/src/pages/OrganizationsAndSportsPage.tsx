import React, { useCallback, useEffect, useState } from 'react';
import { ApiClientError, DataTable, GenericRecord, StatusBadge, useAuth } from '@leaguenex/shared';

export function OrganizationsAndSportsPage() {
  const { api } = useAuth();
  const [orgs, setOrgs] = useState<GenericRecord[]>([]);
  const [sports, setSports] = useState<GenericRecord[]>([]);
  const [selectedOrg, setSelectedOrg] = useState<GenericRecord | null>(null);
  const [orgMembers, setOrgMembers] = useState<GenericRecord[]>([]);
  const [memberUserId, setMemberUserId] = useState('');
  const [selectedSportCode, setSelectedSportCode] = useState('');
  const [rulesets, setRulesets] = useState<GenericRecord[]>([]);
  const [positions, setPositions] = useState<GenericRecord[]>([]);
  const [rulesetForm, setRulesetForm] = useState({ version: '2.0', name: 'Updated Ruleset', rulesConfig: '{"points_for_win":3}' });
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

  const inspectOrg = async (orgId: string) => {
    try {
      const [detail, mems] = await Promise.all([
        api.orgSport.getOrganization(orgId),
        api.orgSport.listOrganizationMembers(orgId),
      ]);
      setSelectedOrg(detail);
      setOrgMembers(mems || []);
    } catch (error) {
      setErr(error instanceof ApiClientError ? error.message : 'Unable to load organization details');
    }
  };

  const inspectSport = async (sportCode: string) => {
    setSelectedSportCode(sportCode);
    try {
      await api.orgSport.getSport(sportCode);
      const [rs, pos] = await Promise.all([
        api.orgSport.listRulesets(sportCode),
        api.orgSport.listSportPositions(sportCode),
      ]);
      setRulesets(rs || []);
      setPositions(pos || []);
      if (rs?.length) {
        await api.orgSport.getRuleset(sportCode, String(rs[0].id));
      }
    } catch (error) {
      setErr(error instanceof ApiClientError ? error.message : 'Unable to load sport rulesets');
    }
  };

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
              {
                key: 'name',
                header: 'Name',
                render: (r) => (
                  <button type="button" className="lx-btn lx-btn-outline" onClick={() => void inspectOrg(String(r.id))}>
                    {String(r.name)}
                  </button>
                ),
              },
              { key: 'slug', header: 'Slug', render: (r) => String(r.slug) },
              { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.status)} /> },
              {
                key: 'act',
                header: 'Toggle',
                render: (r) => (
                  <button
                    type="button"
                    className="lx-btn lx-btn-outline"
                    onClick={() => void api.orgSport.updateOrganizationStatus(String(r.id), r.status === 'ACTIVE' ? 'SUSPENDED' : 'ACTIVE').then(load)}
                  >
                    {r.status === 'ACTIVE' ? 'Suspend' : 'Activate'}
                  </button>
                ),
              },
            ]}
          />
        </div>
        <div className="lx-card">
          <h3 style={{ marginTop: 0 }}>Supported Sports ({sports.length})</h3>
          <DataTable
            rows={sports}
            keyExtractor={(r) => String(r.id || r.code)}
            columns={[
              {
                key: 'code',
                header: 'Code',
                render: (r) => (
                  <button type="button" className="lx-btn lx-btn-outline" onClick={() => void inspectSport(String(r.code))}>
                    {String(r.code)}
                  </button>
                ),
              },
              { key: 'name', header: 'Name', render: (r) => String(r.name) },
              {
                key: 'active',
                header: 'Toggle',
                render: (r) => (
                  <button
                    type="button"
                    className="lx-btn lx-btn-outline"
                    onClick={() => void api.orgSport.updateSport(String(r.code), { active: r.active === false }).then(load)}
                  >
                    {r.active === false ? 'Enable' : 'Disable'}
                  </button>
                ),
              },
            ]}
          />
        </div>
      </div>

      {selectedOrg && (
        <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <h3 style={{ margin: 0 }}>Organization Details: {String(selectedOrg.name)}</h3>
            <button
              type="button"
              className="lx-btn lx-btn-outline"
              onClick={async () => {
                await api.orgSport.updateOrganization(String(selectedOrg.id), { name: selectedOrg.name, timezone: 'UTC' });
                setMsg('Organization updated');
              }}
            >
              Sync UTC Timezone
            </button>
          </div>
          <div style={{ display: 'flex', gap: 8 }}>
            <input className="lx-input" style={{ maxWidth: 320 }} placeholder="User UUID to add member" value={memberUserId} onChange={(e) => setMemberUserId(e.target.value)} />
            <button
              type="button"
              className="lx-btn lx-btn-primary"
              onClick={async () => {
                await api.orgSport.addOrganizationMember(String(selectedOrg.id), { userId: memberUserId, membershipStatus: 'ACTIVE' });
                setMemberUserId('');
                await inspectOrg(String(selectedOrg.id));
              }}
            >
              Add Member
            </button>
          </div>
          <DataTable
            rows={orgMembers}
            keyExtractor={(r) => String(r.userId || r.id)}
            columns={[
              { key: 'user', header: 'User ID', render: (r) => String(r.userId).slice(0, 8) },
              { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.membershipStatus)} /> },
              {
                key: 'act',
                header: 'Actions',
                render: (r) => (
                  <div style={{ display: 'flex', gap: 6 }}>
                    <button type="button" className="lx-btn lx-btn-outline" onClick={() => void api.orgSport.updateOrganizationMember(String(selectedOrg.id), String(r.userId), 'SUSPENDED').then(() => inspectOrg(String(selectedOrg.id)))}>
                      Suspend
                    </button>
                    <button type="button" className="lx-btn lx-btn-danger" onClick={() => void api.orgSport.removeOrganizationMember(String(selectedOrg.id), String(r.userId)).then(() => inspectOrg(String(selectedOrg.id)))}>
                      Remove
                    </button>
                  </div>
                ),
              },
            ]}
          />
        </div>
      )}

      {selectedSportCode && (
        <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
          <h3 style={{ margin: 0 }}>{selectedSportCode} Rulesets ({rulesets.length}) & Positions ({positions.length})</h3>
          <form
            onSubmit={async (e) => {
              e.preventDefault();
              await api.orgSport.createRuleset(selectedSportCode, rulesetForm);
              setMsg('Ruleset created');
              await inspectSport(selectedSportCode);
            }}
            style={{ display: 'grid', gridTemplateColumns: '1fr 2fr 3fr auto', gap: 8 }}
          >
            <input className="lx-input" value={rulesetForm.version} onChange={(e) => setRulesetForm({ ...rulesetForm, version: e.target.value })} placeholder="Version" required />
            <input className="lx-input" value={rulesetForm.name} onChange={(e) => setRulesetForm({ ...rulesetForm, name: e.target.value })} placeholder="Name" required />
            <input className="lx-input" value={rulesetForm.rulesConfig} onChange={(e) => setRulesetForm({ ...rulesetForm, rulesConfig: e.target.value })} placeholder="JSON Config" required />
            <button type="submit" className="lx-btn lx-btn-primary">Create Ruleset</button>
          </form>
          <DataTable
            rows={rulesets}
            keyExtractor={(r) => String(r.id)}
            columns={[
              { key: 'ver', header: 'Version', render: (r) => <strong>{String(r.version)}</strong> },
              { key: 'name', header: 'Name', render: (r) => String(r.name) },
              { key: 'active', header: 'Status', render: (r) => <StatusBadge status={r.isActive ? 'ACTIVE' : 'INACTIVE'} /> },
              {
                key: 'act',
                header: 'Actions',
                render: (r) => (
                  <div style={{ display: 'flex', gap: 6 }}>
                    <button type="button" className="lx-btn lx-btn-gold" onClick={() => void api.orgSport.activateRuleset(selectedSportCode, String(r.id)).then(() => inspectSport(selectedSportCode))}>
                      Activate
                    </button>
                    <button type="button" className="lx-btn lx-btn-outline" onClick={() => void api.orgSport.updateRuleset(selectedSportCode, String(r.id), { name: r.name, rulesConfig: r.rulesConfig }).then(() => inspectSport(selectedSportCode))}>
                      Touch Update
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
