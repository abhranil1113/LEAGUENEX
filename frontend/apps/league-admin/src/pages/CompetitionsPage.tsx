import React, { useCallback, useEffect, useState } from 'react';
import { ApiClientError, DataTable, GenericRecord, StatusBadge, useAuth } from '@leaguenex/shared';

export function CompetitionsPage() {
  const { api } = useAuth();
  const [competitions, setCompetitions] = useState<GenericRecord[]>([]);
  const [formats, setFormats] = useState<GenericRecord[]>([]);
  const [leagues, setLeagues] = useState<GenericRecord[]>([]);
  const [selectedCompId, setSelectedCompId] = useState('');
  const [compDetail, setCompDetail] = useState<GenericRecord | null>(null);
  const [compAnalytics, setCompAnalytics] = useState<GenericRecord | null>(null);
  const [stages, setStages] = useState<GenericRecord[]>([]);
  const [selectedStageId, setSelectedStageId] = useState('');
  const [groups, setGroups] = useState<GenericRecord[]>([]);
  const [teams, setTeams] = useState<GenericRecord[]>([]);

  const [formatForm, setFormatForm] = useState({ name: '', formatType: 'ROUND_ROBIN', sportId: '' });
  const [selectedFormat, setSelectedFormat] = useState<GenericRecord | null>(null);
  const [formatEditName, setFormatEditName] = useState('');
  const [compForm, setCompForm] = useState({ leagueId: '', seasonId: '', name: '', competitionType: 'LEAGUE', format: 'ROUND_ROBIN' });
  const [compEditName, setCompEditName] = useState('');
  const [stageForm, setStageForm] = useState({ name: '', stageType: 'LEAGUE', sequenceOrder: '1' });
  const [stageEditName, setStageEditName] = useState('');
  const [groupForm, setGroupForm] = useState({ name: '', code: 'A' });
  const [groupEditName, setGroupEditName] = useState('');
  const [selectedGroupId, setSelectedGroupId] = useState('');
  const [enrollForm, setEnrollForm] = useState({ teamId: '', groupId: '', seedNumber: '1' });

  const [msg, setMsg] = useState<string | null>(null);
  const [err, setErr] = useState<string | null>(null);

  const load = useCallback(async () => {
    try {
      const [c, f, l] = await Promise.all([
        api.compVenueFixture.listCompetitions({ page: 0, size: 25 }),
        api.compVenueFixture.listCompetitionFormats({ page: 0, size: 25 }),
        api.league.listLeagues({ page: 0, size: 25 }),
      ]);
      setCompetitions(c.content || []);
      setFormats(f.content || []);
      setLeagues(l.content || []);
      if (!selectedCompId && c.content?.length) {
        setSelectedCompId(String(c.content[0].id));
      }
    } catch (error) {
      setErr(error instanceof ApiClientError ? error.message : 'Unable to load competitions');
    }
  }, [api, selectedCompId]);

  const loadSub = useCallback(async (compId: string) => {
    if (!compId) return;
    try {
      const [detail, analytics, st, tm] = await Promise.all([
        api.compVenueFixture.getCompetition(compId),
        api.disciplineNotifyAnalytics.getCompetitionAnalyticsOverview(compId).catch(() => null),
        api.compVenueFixture.listStages(compId),
        api.compVenueFixture.listCompetitionTeams(compId),
      ]);
      setCompDetail(detail);
      setCompEditName(String(detail.name || ''));
      setCompAnalytics(analytics);
      setStages(st || []);
      setTeams(tm || []);
      if (st?.length && !selectedStageId) {
        setSelectedStageId(String(st[0].id));
      }
    } catch {
      // Ignore empty sub-resources
    }
  }, [api, selectedStageId]);

  const loadGroupsForStage = useCallback(async (compId: string, stageId: string) => {
    if (!compId || !stageId) return;
    try {
      const gr = await api.compVenueFixture.listGroups(compId, stageId);
      setGroups(gr || []);
    } catch {
      setGroups([]);
    }
  }, [api]);

  useEffect(() => {
    void load();
  }, [load]);

  useEffect(() => {
    if (selectedCompId) void loadSub(selectedCompId);
  }, [selectedCompId, loadSub]);

  useEffect(() => {
    if (selectedCompId && selectedStageId) void loadGroupsForStage(selectedCompId, selectedStageId);
  }, [selectedCompId, selectedStageId, loadGroupsForStage]);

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
              await api.compVenueFixture.createCompetition(compForm, `comp-${Date.now()}`);
              setMsg('Competition created');
              await load();
            } catch (error) {
              setErr(error instanceof ApiClientError ? error.message : 'Competition creation failed');
            }
          }}
          style={{ display: 'flex', flexDirection: 'column', gap: 10 }}
        >
          <h3 style={{ margin: 0 }}>Create Competition</h3>
          <select className="lx-select" value={compForm.leagueId} onChange={(e) => setCompForm({ ...compForm, leagueId: e.target.value })} required>
            <option value="">Select League...</option>
            {leagues.map((l) => <option key={String(l.id)} value={String(l.id)}>{String(l.name)}</option>)}
          </select>
          <input className="lx-input" placeholder="Season UUID" value={compForm.seasonId} onChange={(e) => setCompForm({ ...compForm, seasonId: e.target.value })} required />
          <div style={{ display: 'grid', gridTemplateColumns: '2fr 1fr 1fr', gap: 8 }}>
            <input className="lx-input" placeholder="Competition Name" value={compForm.name} onChange={(e) => setCompForm({ ...compForm, name: e.target.value })} required />
            <select className="lx-select" value={compForm.competitionType} onChange={(e) => setCompForm({ ...compForm, competitionType: e.target.value })}>
              <option value="LEAGUE">LEAGUE</option>
              <option value="CUP">CUP</option>
              <option value="TOURNAMENT">TOURNAMENT</option>
            </select>
            <select className="lx-select" value={compForm.format} onChange={(e) => setCompForm({ ...compForm, format: e.target.value })}>
              <option value="ROUND_ROBIN">ROUND_ROBIN</option>
              <option value="KNOCKOUT">KNOCKOUT</option>
              <option value="GROUP_AND_KNOCKOUT">GROUP_AND_KNOCKOUT</option>
            </select>
          </div>
          <button type="submit" className="lx-btn lx-btn-primary">Create Competition</button>
        </form>

        <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
          <h3 style={{ margin: 0 }}>Competition Formats ({formats.length})</h3>
          <form
            onSubmit={async (e) => {
              e.preventDefault();
              await api.compVenueFixture.createCompetitionFormat(formatForm);
              setFormatForm({ name: '', formatType: 'ROUND_ROBIN', sportId: '' });
              setMsg('Format created');
              await load();
            }}
            style={{ display: 'grid', gridTemplateColumns: '1fr 1fr 1fr auto', gap: 6 }}
          >
            <input className="lx-input" placeholder="Format Name" value={formatForm.name} onChange={(e) => setFormatForm({ ...formatForm, name: e.target.value })} required />
            <input className="lx-input" placeholder="Format Type" value={formatForm.formatType} onChange={(e) => setFormatForm({ ...formatForm, formatType: e.target.value })} />
            <input className="lx-input" placeholder="Sport UUID (opt)" value={formatForm.sportId} onChange={(e) => setFormatForm({ ...formatForm, sportId: e.target.value })} />
            <button type="submit" className="lx-btn lx-btn-primary">Add</button>
          </form>
          <DataTable
            rows={formats}
            keyExtractor={(r) => String(r.id)}
            columns={[
              {
                key: 'name',
                header: 'Format',
                render: (r) => (
                  <button
                    type="button"
                    className="lx-btn lx-btn-outline"
                    onClick={async () => {
                      const f = await api.compVenueFixture.getCompetitionFormat(String(r.id));
                      setSelectedFormat(f);
                      setFormatEditName(String(f.name || ''));
                    }}
                  >
                    {String(r.name)}
                  </button>
                ),
              },
              { key: 'type', header: 'Type', render: (r) => String(r.formatType || '') },
              { key: 'status', header: 'Active', render: (r) => <StatusBadge status={r.active === false ? 'INACTIVE' : 'ACTIVE'} /> },
              {
                key: 'act',
                header: 'Deactivate',
                render: (r) => (
                  <button type="button" className="lx-btn lx-btn-danger" onClick={() => void api.compVenueFixture.deactivateCompetitionFormat(String(r.id)).then(load)}>
                    Deactivate
                  </button>
                ),
              },
            ]}
          />
          {selectedFormat && (
            <form
              onSubmit={async (e) => {
                e.preventDefault();
                await api.compVenueFixture.updateCompetitionFormat(String(selectedFormat.id), { name: formatEditName });
                setMsg('Format updated');
                await load();
              }}
              style={{ display: 'flex', gap: 6 }}
            >
              <input className="lx-input" value={formatEditName} onChange={(e) => setFormatEditName(e.target.value)} />
              <button type="submit" className="lx-btn lx-btn-primary">Update Format</button>
            </form>
          )}
        </div>
      </div>

      <div className="lx-card">
        <h3 style={{ marginTop: 0 }}>Competitions ({competitions.length})</h3>
        <DataTable
          rows={competitions}
          keyExtractor={(r) => String(r.id)}
          columns={[
            {
              key: 'name',
              header: 'Name',
              render: (r) => (
                <button type="button" className="lx-btn lx-btn-outline" onClick={() => setSelectedCompId(String(r.id))}>
                  {String(r.name)}
                </button>
              ),
            },
            { key: 'type', header: 'Type', render: (r) => String(r.competitionType || '') },
            { key: 'format', header: 'Format', render: (r) => String(r.format || '') },
            { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.status)} /> },
            {
              key: 'actions',
              header: 'Actions',
              render: (r) => (
                <div style={{ display: 'flex', gap: 6 }}>
                  <button type="button" className="lx-btn lx-btn-gold" onClick={() => void api.compVenueFixture.updateCompetitionStatus(String(r.id), 'ACTIVE').then(load)}>
                    Activate
                  </button>
                  <button type="button" className="lx-btn lx-btn-danger" onClick={() => void api.compVenueFixture.deleteCompetition(String(r.id)).then(load)}>
                    Delete
                  </button>
                </div>
              ),
            },
          ]}
        />
      </div>

      {selectedCompId && (
        <>
          <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
            <h3 style={{ margin: 0 }}>Selected Competition: {String(compDetail?.name || selectedCompId.slice(0, 8))}</h3>
            <form
              onSubmit={async (e) => {
                e.preventDefault();
                await api.compVenueFixture.updateCompetition(selectedCompId, { name: compEditName });
                setMsg('Competition updated');
                await load();
                await loadSub(selectedCompId);
              }}
              style={{ display: 'flex', gap: 8 }}
            >
              <input className="lx-input" value={compEditName} onChange={(e) => setCompEditName(e.target.value)} />
              <button type="submit" className="lx-btn lx-btn-primary">Update Competition</button>
            </form>
            <div className="lx-muted" style={{ fontSize: 12 }}>
              Analytics Overview: {compAnalytics ? JSON.stringify(compAnalytics) : 'N/A'}
            </div>
          </div>

          <div className="lx-grid-2">
            <div className="lx-card">
              <h3 style={{ marginTop: 0 }}>Stages & Groups</h3>
              <form
                onSubmit={async (e) => {
                  e.preventDefault();
                  await api.compVenueFixture.createStage(selectedCompId, {
                    name: stageForm.name,
                    stageType: stageForm.stageType,
                    sequenceOrder: Number(stageForm.sequenceOrder),
                  });
                  setStageForm({ name: '', stageType: 'LEAGUE', sequenceOrder: '1' });
                  await loadSub(selectedCompId);
                }}
                style={{ display: 'grid', gridTemplateColumns: '2fr 1fr auto', gap: 8, marginBottom: 12 }}
              >
                <input className="lx-input" placeholder="Stage Name" value={stageForm.name} onChange={(e) => setStageForm({ ...stageForm, name: e.target.value })} required />
                <select className="lx-select" value={stageForm.stageType} onChange={(e) => setStageForm({ ...stageForm, stageType: e.target.value })}>
                  <option value="LEAGUE">LEAGUE</option>
                  <option value="GROUP">GROUP</option>
                  <option value="SEMI_FINAL">SEMI_FINAL</option>
                  <option value="FINAL">FINAL</option>
                </select>
                <button type="submit" className="lx-btn lx-btn-primary">Add Stage</button>
              </form>
              <DataTable
                rows={stages}
                keyExtractor={(r) => String(r.id)}
                columns={[
                  {
                    key: 'name',
                    header: 'Name',
                    render: (r) => (
                      <button
                        type="button"
                        className="lx-btn lx-btn-outline"
                        onClick={() => {
                          setSelectedStageId(String(r.id));
                          setStageEditName(String(r.name || ''));
                        }}
                      >
                        {String(r.name)}
                      </button>
                    ),
                  },
                  { key: 'type', header: 'Type', render: (r) => String(r.stageType || '') },
                  { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.status)} /> },
                  {
                    key: 'act',
                    header: 'Actions',
                    render: (r) => (
                      <div style={{ display: 'flex', gap: 6 }}>
                        <button type="button" className="lx-btn lx-btn-gold" onClick={() => void api.compVenueFixture.updateStageStatus(selectedCompId, String(r.id), 'ACTIVE').then(() => loadSub(selectedCompId))}>
                          Activate
                        </button>
                        <button type="button" className="lx-btn lx-btn-danger" onClick={() => void api.compVenueFixture.deleteStage(selectedCompId, String(r.id)).then(() => loadSub(selectedCompId))}>
                          Delete
                        </button>
                      </div>
                    ),
                  },
                ]}
              />

              {selectedStageId && (
                <div style={{ marginTop: 12, display: 'flex', flexDirection: 'column', gap: 8 }}>
                  <form
                    onSubmit={async (e) => {
                      e.preventDefault();
                      await api.compVenueFixture.updateStage(selectedCompId, selectedStageId, { name: stageEditName });
                      setMsg('Stage updated');
                      await loadSub(selectedCompId);
                    }}
                    style={{ display: 'flex', gap: 6 }}
                  >
                    <input className="lx-input" placeholder="Rename selected stage" value={stageEditName} onChange={(e) => setStageEditName(e.target.value)} />
                    <button type="submit" className="lx-btn lx-btn-primary">Rename Stage</button>
                  </form>

                  <h4 style={{ margin: '6px 0 0' }}>Stage Groups ({groups.length})</h4>
                  <form
                    onSubmit={async (e) => {
                      e.preventDefault();
                      await api.compVenueFixture.createGroup(selectedCompId, selectedStageId, groupForm);
                      setGroupForm({ name: '', code: 'A' });
                      await loadGroupsForStage(selectedCompId, selectedStageId);
                    }}
                    style={{ display: 'grid', gridTemplateColumns: '2fr 1fr auto', gap: 6 }}
                  >
                    <input className="lx-input" placeholder="Group Name" value={groupForm.name} onChange={(e) => setGroupForm({ ...groupForm, name: e.target.value })} required />
                    <input className="lx-input" placeholder="Code" value={groupForm.code} onChange={(e) => setGroupForm({ ...groupForm, code: e.target.value })} />
                    <button type="submit" className="lx-btn lx-btn-primary">Add Group</button>
                  </form>
                  <DataTable
                    rows={groups}
                    keyExtractor={(r) => String(r.id)}
                    columns={[
                      {
                        key: 'name',
                        header: 'Group',
                        render: (r) => (
                          <button
                            type="button"
                            className="lx-btn lx-btn-outline"
                            onClick={() => {
                              setSelectedGroupId(String(r.id));
                              setGroupEditName(String(r.name || ''));
                            }}
                          >
                            {String(r.name)}
                          </button>
                        ),
                      },
                      {
                        key: 'del',
                        header: 'Delete',
                        render: (r) => (
                          <button type="button" className="lx-btn lx-btn-danger" onClick={() => void api.compVenueFixture.deleteGroup(selectedCompId, selectedStageId, String(r.id)).then(() => loadGroupsForStage(selectedCompId, selectedStageId))}>
                            Delete
                          </button>
                        ),
                      },
                    ]}
                  />
                  {selectedGroupId && (
                    <form
                      onSubmit={async (e) => {
                        e.preventDefault();
                        await api.compVenueFixture.updateGroup(selectedCompId, selectedStageId, selectedGroupId, { name: groupEditName });
                        setMsg('Group updated');
                        await loadGroupsForStage(selectedCompId, selectedStageId);
                      }}
                      style={{ display: 'flex', gap: 6 }}
                    >
                      <input className="lx-input" value={groupEditName} onChange={(e) => setGroupEditName(e.target.value)} />
                      <button type="submit" className="lx-btn lx-btn-primary">Update Group</button>
                    </form>
                  )}
                </div>
              )}
            </div>

            <div className="lx-card">
              <h3 style={{ marginTop: 0 }}>Enrolled Competition Teams ({teams.length})</h3>
              <form
                onSubmit={async (e) => {
                  e.preventDefault();
                  await api.compVenueFixture.enrollCompetitionTeam(selectedCompId, {
                    teamId: enrollForm.teamId,
                    groupId: enrollForm.groupId || undefined,
                    seedNumber: enrollForm.seedNumber ? Number(enrollForm.seedNumber) : undefined,
                  });
                  setEnrollForm({ teamId: '', groupId: '', seedNumber: '1' });
                  setMsg('Team enrolled');
                  await loadSub(selectedCompId);
                }}
                style={{ display: 'grid', gridTemplateColumns: '2fr 1fr 1fr auto', gap: 6, marginBottom: 10 }}
              >
                <input className="lx-input" placeholder="Team UUID" value={enrollForm.teamId} onChange={(e) => setEnrollForm({ ...enrollForm, teamId: e.target.value })} required />
                <input className="lx-input" placeholder="Group UUID (opt)" value={enrollForm.groupId} onChange={(e) => setEnrollForm({ ...enrollForm, groupId: e.target.value })} />
                <input type="number" className="lx-input" placeholder="Seed" value={enrollForm.seedNumber} onChange={(e) => setEnrollForm({ ...enrollForm, seedNumber: e.target.value })} />
                <button type="submit" className="lx-btn lx-btn-primary">Enroll</button>
              </form>
              <DataTable
                rows={teams}
                keyExtractor={(r) => String(r.teamId || r.id)}
                columns={[
                  { key: 'team', header: 'Team', render: (r) => String(r.teamName || r.teamId) },
                  { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.registrationStatus)} /> },
                  {
                    key: 'act',
                    header: 'Actions',
                    render: (r) => (
                      <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
                        {r.registrationStatus === 'PENDING' && (
                          <>
                            <button type="button" className="lx-btn lx-btn-gold" onClick={() => void api.compVenueFixture.approveCompetitionTeam(selectedCompId, String(r.teamId)).then(() => loadSub(selectedCompId))}>Approve</button>
                            <button type="button" className="lx-btn lx-btn-danger" onClick={() => void api.compVenueFixture.rejectCompetitionTeam(selectedCompId, String(r.teamId), 'Ineligible').then(() => loadSub(selectedCompId))}>Reject</button>
                          </>
                        )}
                        <button type="button" className="lx-btn lx-btn-outline" onClick={() => void api.compVenueFixture.seedCompetitionTeam(selectedCompId, String(r.teamId), 1).then(() => loadSub(selectedCompId))}>
                          Seed #1
                        </button>
                        {selectedGroupId && (
                          <button type="button" className="lx-btn lx-btn-outline" onClick={() => void api.compVenueFixture.assignCompetitionTeamGroup(selectedCompId, String(r.teamId), selectedGroupId).then(() => loadSub(selectedCompId))}>
                            Assign Group
                          </button>
                        )}
                        <button type="button" className="lx-btn lx-btn-danger" onClick={() => void api.compVenueFixture.withdrawCompetitionTeam(selectedCompId, String(r.teamId)).then(() => loadSub(selectedCompId))}>
                          Withdraw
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
    </div>
  );
}
