import React, { useCallback, useEffect, useState } from 'react';
import { ApiClientError, DataTable, GenericRecord, StatusBadge, useAuth } from '@leaguenex/shared';

export function ClubsAndTeamsPage() {
  const { api } = useAuth();
  const [clubs, setClubs] = useState<GenericRecord[]>([]);
  const [selectedClubId, setSelectedClubId] = useState('');
  const [clubDetail, setClubDetail] = useState<GenericRecord | null>(null);
  const [clubStats, setClubStats] = useState<GenericRecord | null>(null);
  const [clubPerf, setClubPerf] = useState<GenericRecord | null>(null);
  const [clubEditName, setClubEditName] = useState('');
  const [teams, setTeams] = useState<GenericRecord[]>([]);
  const [selectedTeamId, setSelectedTeamId] = useState('');
  const [teamDetail, setTeamDetail] = useState<GenericRecord | null>(null);
  const [teamStats, setTeamStats] = useState<GenericRecord | null>(null);
  const [teamEditName, setTeamEditName] = useState('');
  const [teamMembers, setTeamMembers] = useState<GenericRecord[]>([]);
  const [members, setMembers] = useState<GenericRecord[]>([]);
  const [sports, setSports] = useState<GenericRecord[]>([]);
  const [clubForm, setClubForm] = useState({ organizationId: '', name: '', slug: '', shortName: '', countryCode: 'IN' });
  const [teamForm, setTeamForm] = useState({ sportId: '', name: '', ageCategory: 'SENIOR', genderCategory: 'OPEN' });
  const [clubMemberForm, setClubMemberForm] = useState({ userId: '', membershipType: 'MANAGER' });
  const [teamMemberForm, setTeamMemberForm] = useState({ userId: '', role: 'COACH' });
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
      const [detail, stats, perf, t, m] = await Promise.all([
        api.clubTeam.getClub(clubId),
        api.clubTeam.getClubStatistics(clubId).catch(() => null),
        api.disciplineNotifyAnalytics.getClubPerformanceAnalytics(clubId).catch(() => null),
        api.clubTeam.listClubTeams(clubId, { page: 0, size: 25 }),
        api.clubTeam.listClubMembers(clubId),
      ]);
      setClubDetail(detail);
      setClubEditName(String(detail.name || ''));
      setClubStats(stats);
      setClubPerf(perf);
      setTeams(t.content || []);
      setMembers(m || []);
    } catch {
      // Ignore empty club details
    }
  }, [api]);

  const loadTeamDetails = useCallback(async (teamId: string) => {
    if (!teamId) return;
    try {
      const [detail, stats, tm] = await Promise.all([
        api.clubTeam.getTeam(teamId),
        api.clubTeam.getTeamStatistics(teamId).catch(() => null),
        api.clubTeam.listTeamMembers(teamId).catch(() => []),
      ]);
      setTeamDetail(detail);
      setTeamEditName(String(detail.name || ''));
      setTeamStats(stats);
      setTeamMembers(Array.isArray(tm) ? tm : []);
    } catch {
      // Ignore empty team details
    }
  }, [api]);

  useEffect(() => {
    void loadClubs();
  }, [loadClubs]);

  useEffect(() => {
    if (selectedClubId) void loadClubDetails(selectedClubId);
  }, [selectedClubId, loadClubDetails]);

  useEffect(() => {
    if (selectedTeamId) void loadTeamDetails(selectedTeamId);
  }, [selectedTeamId, loadTeamDetails]);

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
              {
                key: 'act',
                header: 'Toggle',
                render: (r) => (
                  <button type="button" className="lx-btn lx-btn-outline" onClick={() => void api.clubTeam.updateClubStatus(String(r.id), r.status === 'ACTIVE' ? 'SUSPENDED' : 'ACTIVE').then(loadClubs)}>
                    {r.status === 'ACTIVE' ? 'Suspend' : 'Activate'}
                  </button>
                ),
              },
            ]}
          />
        </div>
      </div>

      {selectedClubId && (
        <>
          <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
            <h3 style={{ margin: 0 }}>Selected Club: {String(clubDetail?.name || selectedClubId.slice(0, 8))}</h3>
            <form
              onSubmit={async (e) => {
                e.preventDefault();
                await api.clubTeam.updateClub(selectedClubId, { name: clubEditName });
                setMsg('Club updated');
                await loadClubs();
                await loadClubDetails(selectedClubId);
              }}
              style={{ display: 'flex', gap: 8 }}
            >
              <input className="lx-input" value={clubEditName} onChange={(e) => setClubEditName(e.target.value)} />
              <button type="submit" className="lx-btn lx-btn-primary">Update Club</button>
            </form>
            <div className="lx-muted" style={{ fontSize: 12 }}>
              Club Stats: {clubStats ? JSON.stringify(clubStats) : 'N/A'} | Performance: {clubPerf ? JSON.stringify(clubPerf) : 'N/A'}
            </div>
          </div>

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
                  {
                    key: 'name',
                    header: 'Team',
                    render: (r) => (
                      <button type="button" className="lx-btn lx-btn-outline" onClick={() => setSelectedTeamId(String(r.id))}>
                        {String(r.name)}
                      </button>
                    ),
                  },
                  { key: 'age', header: 'Category', render: (r) => String(r.ageCategory || '') },
                  { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.status)} /> },
                  {
                    key: 'act',
                    header: 'Toggle',
                    render: (r) => (
                      <button type="button" className="lx-btn lx-btn-outline" onClick={() => void api.clubTeam.updateTeamStatus(String(r.id), r.status === 'ACTIVE' ? 'INACTIVE' : 'ACTIVE').then(() => loadClubDetails(selectedClubId))}>
                        {r.status === 'ACTIVE' ? 'Deactivate' : 'Activate'}
                      </button>
                    ),
                  },
                ]}
              />
            </div>

            <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
              <h3 style={{ margin: 0 }}>Club Staff Members ({members.length})</h3>
              <form
                onSubmit={async (e) => {
                  e.preventDefault();
                  await api.clubTeam.addClubMember(selectedClubId, clubMemberForm);
                  setClubMemberForm({ userId: '', membershipType: 'MANAGER' });
                  setMsg('Club member added');
                  await loadClubDetails(selectedClubId);
                }}
                style={{ display: 'grid', gridTemplateColumns: '2fr 1fr auto', gap: 6 }}
              >
                <input className="lx-input" placeholder="User UUID" value={clubMemberForm.userId} onChange={(e) => setClubMemberForm({ ...clubMemberForm, userId: e.target.value })} required />
                <input className="lx-input" placeholder="Role" value={clubMemberForm.membershipType} onChange={(e) => setClubMemberForm({ ...clubMemberForm, membershipType: e.target.value })} />
                <button type="submit" className="lx-btn lx-btn-primary">Add</button>
              </form>
              <DataTable
                rows={members}
                keyExtractor={(r) => String(r.userId || r.id)}
                columns={[
                  { key: 'user', header: 'User ID', render: (r) => String(r.userId || '').slice(0, 8) },
                  { key: 'type', header: 'Role', render: (r) => String(r.membershipType || '') },
                  { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.status)} /> },
                  {
                    key: 'act',
                    header: 'Actions',
                    render: (r) => (
                      <div style={{ display: 'flex', gap: 6 }}>
                        <button type="button" className="lx-btn lx-btn-outline" onClick={() => void api.clubTeam.updateClubMember(selectedClubId, String(r.userId), { membershipType: 'DIRECTOR' }).then(() => loadClubDetails(selectedClubId))}>
                          Promote
                        </button>
                        <button type="button" className="lx-btn lx-btn-danger" onClick={() => void api.clubTeam.removeClubMember(selectedClubId, String(r.userId)).then(() => loadClubDetails(selectedClubId))}>
                          Remove
                        </button>
                      </div>
                    ),
                  },
                ]}
              />
            </div>
          </div>
        </>
      )}

      {selectedTeamId && teamDetail && (
        <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
          <h3 style={{ margin: 0 }}>Team Management: {String(teamDetail.name)}</h3>
          <form
            onSubmit={async (e) => {
              e.preventDefault();
              await api.clubTeam.updateTeam(selectedTeamId, { name: teamEditName });
              setMsg('Team updated');
              await loadTeamDetails(selectedTeamId);
              if (selectedClubId) await loadClubDetails(selectedClubId);
            }}
            style={{ display: 'flex', gap: 8 }}
          >
            <input className="lx-input" value={teamEditName} onChange={(e) => setTeamEditName(e.target.value)} />
            <button type="submit" className="lx-btn lx-btn-primary">Update Team</button>
          </form>
          <div className="lx-muted" style={{ fontSize: 12 }}>Team Stats: {teamStats ? JSON.stringify(teamStats) : 'N/A'}</div>
          <form
            onSubmit={async (e) => {
              e.preventDefault();
              await api.clubTeam.addTeamMember(selectedTeamId, teamMemberForm);
              setTeamMemberForm({ userId: '', role: 'COACH' });
              setMsg('Team member added');
              await loadTeamDetails(selectedTeamId);
            }}
            style={{ display: 'grid', gridTemplateColumns: '2fr 1fr auto', gap: 6 }}
          >
            <input className="lx-input" placeholder="Staff User UUID" value={teamMemberForm.userId} onChange={(e) => setTeamMemberForm({ ...teamMemberForm, userId: e.target.value })} required />
            <input className="lx-input" placeholder="Role (COACH/PHYSIO)" value={teamMemberForm.role} onChange={(e) => setTeamMemberForm({ ...teamMemberForm, role: e.target.value })} />
            <button type="submit" className="lx-btn lx-btn-primary">Assign Staff</button>
          </form>
          <DataTable
            rows={teamMembers}
            keyExtractor={(r) => String(r.userId || r.id)}
            columns={[
              { key: 'user', header: 'User', render: (r) => String(r.userId || '') },
              { key: 'role', header: 'Role', render: (r) => String(r.role || r.memberRole || '') },
              {
                key: 'act',
                header: 'Actions',
                render: (r) => (
                  <div style={{ display: 'flex', gap: 6 }}>
                    <button type="button" className="lx-btn lx-btn-outline" onClick={() => void api.clubTeam.updateTeamMember(selectedTeamId, String(r.userId), { membershipType: 'HEAD_COACH' }).then(() => loadTeamDetails(selectedTeamId))}>
                      Head Coach
                    </button>
                    <button type="button" className="lx-btn lx-btn-danger" onClick={() => void api.clubTeam.removeTeamMember(selectedTeamId, String(r.userId)).then(() => loadTeamDetails(selectedTeamId))}>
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
