import React, { useCallback, useEffect, useState } from 'react';
import { ApiClientError, DataTable, GenericRecord, StatusBadge, useAuth } from '@leaguenex/shared';

export function ClubsAndTeamsPage() {
  const { api } = useAuth();
  const [clubs, setClubs] = useState<GenericRecord[]>([]);
  const [selectedClubId, setSelectedClubId] = useState('');
  const [teams, setTeams] = useState<GenericRecord[]>([]);
  const [members, setMembers] = useState<GenericRecord[]>([]);
  const [sports, setSports] = useState<GenericRecord[]>([]);
  const [clubForm, setClubForm] = useState({ organizationId: '', name: '', slug: '', shortName: '', countryCode: 'IN' });
  const [teamForm, setTeamForm] = useState({ sportId: '', name: '', ageCategory: 'SENIOR', genderCategory: 'OPEN' });
  const [msg, setMsg] = useState<string | null>(null);
  const [err, setErr] = useState<string | null>(null);

  const loadClubs = useCallback(async () => {
    try {
      const [c, s] = await Promise.all([
        api.clubTeam.listClubs({ page: 0, size: 25 }),
        api.orgSport.listSports(),
      ]);
      setClubs(c.content || []);
      setSports(s || []);
      if (!selectedClubId && c.content?.length) {
        setSelectedClubId(String(c.content[0].id));
      }
    } catch (error) {
      setErr(error instanceof ApiClientError ? error.message : 'Unable to load clubs');
    }
  }, [api, selectedClubId]);

  const loadClubDetails = useCallback(async (clubId: string) => {
    if (!clubId) return;
    try {
      const [t, m] = await Promise.all([
        api.clubTeam.listClubTeams(clubId, { page: 0, size: 25 }),
        api.clubTeam.listClubMembers(clubId),
      ]);
      setTeams(t.content || []);
      setMembers(m || []);
    } catch {
      // Ignore empty club details
    }
  }, [api]);

  useEffect(() => {
    void loadClubs();
  }, [loadClubs]);

  useEffect(() => {
    if (selectedClubId) void loadClubDetails(selectedClubId);
  }, [selectedClubId, loadClubDetails]);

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
              await api.clubTeam.createClub(clubForm, `clb-${Date.now()}`);
              setMsg('Club created');
              await loadClubs();
            } catch (error) {
              setErr(error instanceof ApiClientError ? error.message : 'Club creation failed');
            }
          }}
          style={{ display: 'flex', flexDirection: 'column', gap: 10 }}
        >
          <h3 style={{ margin: 0 }}>Create Club</h3>
          <input className="lx-input" placeholder="Organization UUID" value={clubForm.organizationId} onChange={(e) => setClubForm({ ...clubForm, organizationId: e.target.value })} required />
          <div style={{ display: 'grid', gridTemplateColumns: '2fr 1fr 1fr', gap: 8 }}>
            <input className="lx-input" placeholder="Club Name" value={clubForm.name} onChange={(e) => setClubForm({ ...clubForm, name: e.target.value })} required />
            <input className="lx-input" placeholder="Slug" value={clubForm.slug} onChange={(e) => setClubForm({ ...clubForm, slug: e.target.value })} required />
            <input className="lx-input" placeholder="Short" value={clubForm.shortName} onChange={(e) => setClubForm({ ...clubForm, shortName: e.target.value })} />
          </div>
          <button type="submit" className="lx-btn lx-btn-primary">Create Club</button>
        </form>

        <div className="lx-card">
          <h3 style={{ marginTop: 0 }}>Clubs ({clubs.length})</h3>
          <DataTable
            rows={clubs}
            keyExtractor={(r) => String(r.id)}
            columns={[
              {
                key: 'name',
                header: 'Club',
                render: (r) => (
                  <button type="button" className="lx-btn lx-btn-outline" onClick={() => setSelectedClubId(String(r.id))}>
                    {String(r.name)}
                  </button>
                ),
              },
              { key: 'slug', header: 'Slug', render: (r) => String(r.slug || '') },
              { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.status)} /> },
            ]}
          />
        </div>
      </div>

      {selectedClubId && (
        <div className="lx-grid-2">
          <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
            <h3 style={{ margin: 0 }}>Club Teams ({teams.length})</h3>
            <form
              onSubmit={async (e) => {
                e.preventDefault();
                await api.clubTeam.createTeam(selectedClubId, teamForm);
                setTeamForm({ ...teamForm, name: '' });
                await loadClubDetails(selectedClubId);
              }}
              style={{ display: 'grid', gridTemplateColumns: '1fr 1fr auto', gap: 8 }}
            >
              <select className="lx-select" value={teamForm.sportId} onChange={(e) => setTeamForm({ ...teamForm, sportId: e.target.value })} required>
                <option value="">Sport...</option>
                {sports.map((s) => <option key={String(s.id)} value={String(s.id)}>{String(s.name)}</option>)}
              </select>
              <input className="lx-input" placeholder="Team Name" value={teamForm.name} onChange={(e) => setTeamForm({ ...teamForm, name: e.target.value })} required />
              <button type="submit" className="lx-btn lx-btn-primary">Add Team</button>
            </form>
            <DataTable
              rows={teams}
              keyExtractor={(r) => String(r.id)}
              columns={[
                { key: 'name', header: 'Team', render: (r) => <strong>{String(r.name)}</strong> },
                { key: 'age', header: 'Category', render: (r) => String(r.ageCategory || '') },
                { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.status)} /> },
              ]}
            />
          </div>

          <div className="lx-card">
            <h3 style={{ marginTop: 0 }}>Club Staff Members ({members.length})</h3>
            <DataTable
              rows={members}
              keyExtractor={(r) => String(r.userId || r.id)}
              columns={[
                { key: 'user', header: 'User ID', render: (r) => String(r.userId || '').slice(0, 8) },
                { key: 'type', header: 'Role', render: (r) => String(r.membershipType || '') },
                { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.status)} /> },
              ]}
            />
          </div>
        </div>
      )}
    </div>
  );
}
