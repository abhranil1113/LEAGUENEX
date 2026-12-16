import React, { useCallback, useEffect, useState } from 'react';
import { ApiClientError, DataTable, GenericRecord, StatusBadge, useAuth } from '@leaguenex/shared';

export function CompetitionsPage() {
  const { api } = useAuth();
  const [competitions, setCompetitions] = useState<GenericRecord[]>([]);
  const [formats, setFormats] = useState<GenericRecord[]>([]);
  const [leagues, setLeagues] = useState<GenericRecord[]>([]);
  const [selectedCompId, setSelectedCompId] = useState('');
  const [stages, setStages] = useState<GenericRecord[]>([]);
  const [teams, setTeams] = useState<GenericRecord[]>([]);
  const [compForm, setCompForm] = useState({ leagueId: '', seasonId: '', name: '', competitionType: 'LEAGUE', format: 'ROUND_ROBIN' });
  const [stageForm, setStageForm] = useState({ name: '', stageType: 'LEAGUE', sequenceOrder: '1' });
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
      const [st, tm] = await Promise.all([
        api.compVenueFixture.listStages(compId),
        api.compVenueFixture.listCompetitionTeams(compId),
      ]);
      setStages(st || []);
      setTeams(tm || []);
    } catch {
      // Ignore empty sub-resources
    }
  }, [api]);

  useEffect(() => {
    void load();
  }, [load]);

  useEffect(() => {
    if (selectedCompId) void loadSub(selectedCompId);
  }, [selectedCompId, loadSub]);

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

        <div className="lx-card">
          <h3 style={{ marginTop: 0 }}>Competition Formats ({formats.length})</h3>
          <DataTable
            rows={formats}
            keyExtractor={(r) => String(r.id)}
            columns={[
              { key: 'name', header: 'Format', render: (r) => <strong>{String(r.name)}</strong> },
              { key: 'type', header: 'Type', render: (r) => String(r.formatType || '') },
              { key: 'status', header: 'Active', render: (r) => <StatusBadge status={r.active === false ? 'INACTIVE' : 'ACTIVE'} /> },
            ]}
          />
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
          ]}
        />
      </div>

      {selectedCompId && (
        <div className="lx-grid-2">
          <div className="lx-card">
            <h3 style={{ marginTop: 0 }}>Stages</h3>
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
                { key: 'name', header: 'Name', render: (r) => <strong>{String(r.name)}</strong> },
                { key: 'type', header: 'Type', render: (r) => String(r.stageType || '') },
                { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.status)} /> },
              ]}
            />
          </div>

          <div className="lx-card">
            <h3 style={{ marginTop: 0 }}>Enrolled Competition Teams ({teams.length})</h3>
            <DataTable
              rows={teams}
              keyExtractor={(r) => String(r.teamId || r.id)}
              columns={[
                { key: 'team', header: 'Team', render: (r) => String(r.teamName || r.teamId) },
                { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.registrationStatus)} /> },
                {
                  key: 'act',
                  header: 'Actions',
                  render: (r) => r.registrationStatus === 'PENDING' ? (
                    <div style={{ display: 'flex', gap: 6 }}>
                      <button type="button" className="lx-btn lx-btn-gold" onClick={() => void api.compVenueFixture.approveCompetitionTeam(selectedCompId, String(r.teamId)).then(() => loadSub(selectedCompId))}>Approve</button>
                      <button type="button" className="lx-btn lx-btn-danger" onClick={() => void api.compVenueFixture.rejectCompetitionTeam(selectedCompId, String(r.teamId), 'Ineligible').then(() => loadSub(selectedCompId))}>Reject</button>
                    </div>
                  ) : '—',
                },
              ]}
            />
          </div>
        </div>
      )}
    </div>
  );
}
