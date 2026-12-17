import React, { useCallback, useEffect, useState } from 'react';
import { ApiClientError, DataTable, GenericRecord, StatusBadge, useAuth } from '@leaguenex/shared';

export function LeaguesAndSeasonsPage() {
  const { api } = useAuth();
  const [leagues, setLeagues] = useState<GenericRecord[]>([]);
  const [orgs, setOrgs] = useState<GenericRecord[]>([]);
  const [sports, setSports] = useState<GenericRecord[]>([]);
  const [selectedLeagueId, setSelectedLeagueId] = useState('');
  const [leagueDetail, setLeagueDetail] = useState<GenericRecord | null>(null);
  const [leagueStats, setLeagueStats] = useState<GenericRecord | null>(null);
  const [leagueAnalytics, setLeagueAnalytics] = useState<GenericRecord | null>(null);
  const [members, setMembers] = useState<GenericRecord[]>([]);
  const [seasons, setSeasons] = useState<GenericRecord[]>([]);
  const [announcements, setAnnouncements] = useState<GenericRecord[]>([]);
  const [windows, setWindows] = useState<GenericRecord[]>([]);

  const [leagueForm, setLeagueForm] = useState({ organizationId: '', sportId: '', name: '', slug: '', countryCode: 'IN' });
  const [leagueEditForm, setLeagueEditForm] = useState({ name: '', countryCode: '' });
  const [memberForm, setMemberForm] = useState({ userId: '', memberType: 'MANAGER' });
  const [seasonForm, setSeasonForm] = useState({ name: '', startDate: '', endDate: '' });
  const [selectedSeason, setSelectedSeason] = useState<GenericRecord | null>(null);
  const [seasonEditForm, setSeasonEditForm] = useState({ name: '', status: 'ACTIVE' });
  const [annForm, setAnnForm] = useState({ title: '', body: '', priority: 'NORMAL' });
  const [selectedAnn, setSelectedAnn] = useState<GenericRecord | null>(null);
  const [annEditForm, setAnnEditForm] = useState({ title: '', body: '', priority: 'NORMAL' });
  const [windowForm, setWindowForm] = useState({ seasonId: '', name: '', windowType: 'PRIMARY', opensAt: '', closesAt: '' });
  const [selectedWindow, setSelectedWindow] = useState<GenericRecord | null>(null);
  const [windowEditName, setWindowEditName] = useState('');

  const [msg, setMsg] = useState<string | null>(null);
  const [err, setErr] = useState<string | null>(null);

  const loadLeagues = useCallback(async () => {
    try {
      const [l, o, s] = await Promise.all([
        api.league.listLeagues({ page: 0, size: 30 }),
        api.orgSport.listOrganizations({ page: 0, size: 30 }),
        api.orgSport.listSports(),
      ]);
      setLeagues(l.content || []);
      setOrgs(o.content || []);
      setSports(s || []);
      if (!selectedLeagueId && l.content?.length) {
        setSelectedLeagueId(String(l.content[0].id));
      }
    } catch (error) {
      setErr(error instanceof ApiClientError ? error.message : 'Unable to load leagues');
    }
  }, [api, selectedLeagueId]);

  const loadLeagueDetails = useCallback(async (leagueId: string) => {
    if (!leagueId) return;
    try {
      const [detail, stats, analytics, mems, se, an, tw] = await Promise.all([
        api.league.getLeague(leagueId),
        api.league.getLeagueStatistics(leagueId).catch(() => null),
        api.disciplineNotifyAnalytics.getLeagueAnalyticsOverview(leagueId).catch(() => null),
        api.league.listLeagueMembers(leagueId).catch(() => []),
        api.league.listSeasons(leagueId, { page: 0, size: 20 }),
        api.league.listAnnouncements(leagueId, { page: 0, size: 20 }),
        api.league.listTransferWindows(leagueId, { page: 0, size: 20 }),
      ]);
      setLeagueDetail(detail);
      setLeagueEditForm({ name: String(detail.name || ''), countryCode: String(detail.countryCode || 'IN') });
      setLeagueStats(stats);
      setLeagueAnalytics(analytics);
      setMembers(Array.isArray(mems) ? mems : []);
      setSeasons(se.content || []);
      setAnnouncements(an.content || []);
      setWindows(tw.content || []);
    } catch {
      // Ignore partial sub-resource failures
    }
  }, [api]);

  useEffect(() => {
    void loadLeagues();
  }, [loadLeagues]);

  useEffect(() => {
    if (selectedLeagueId) void loadLeagueDetails(selectedLeagueId);
  }, [selectedLeagueId, loadLeagueDetails]);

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
              await api.league.createLeague(leagueForm, `lg-${Date.now()}`);
              setMsg('League created');
              setLeagueForm({ organizationId: '', sportId: '', name: '', slug: '', countryCode: 'IN' });
              await loadLeagues();
            } catch (error) {
              setErr(error instanceof ApiClientError ? error.message : 'Create league failed');
            }
          }}
          style={{ display: 'flex', flexDirection: 'column', gap: 10 }}
        >
          <h3 style={{ margin: 0 }}>Create League</h3>
          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 8 }}>
            <select className="lx-select" value={leagueForm.organizationId} onChange={(e) => setLeagueForm({ ...leagueForm, organizationId: e.target.value })} required>
              <option value="">Organization...</option>
              {orgs.map((o) => <option key={String(o.id)} value={String(o.id)}>{String(o.name)}</option>)}
            </select>
            <select className="lx-select" value={leagueForm.sportId} onChange={(e) => setLeagueForm({ ...leagueForm, sportId: e.target.value })} required>
              <option value="">Sport...</option>
              {sports.map((s) => <option key={String(s.id)} value={String(s.id)}>{String(s.name)}</option>)}
            </select>
          </div>
          <div style={{ display: 'grid', gridTemplateColumns: '2fr 1fr', gap: 8 }}>
            <input className="lx-input" placeholder="League Name" value={leagueForm.name} onChange={(e) => setLeagueForm({ ...leagueForm, name: e.target.value })} required />
            <input className="lx-input" placeholder="Slug" value={leagueForm.slug} onChange={(e) => setLeagueForm({ ...leagueForm, slug: e.target.value })} required />
          </div>
          <button type="submit" className="lx-btn lx-btn-primary">Create League</button>
        </form>

        <div className="lx-card">
          <h3 style={{ marginTop: 0 }}>Leagues ({leagues.length})</h3>
          <DataTable
            rows={leagues}
            keyExtractor={(r) => String(r.id)}
            columns={[
              {
                key: 'name',
                header: 'League',
                render: (r) => (
                  <button type="button" className="lx-btn lx-btn-outline" onClick={() => setSelectedLeagueId(String(r.id))}>
                    {String(r.name)}
                  </button>
                ),
              },
              { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.status)} /> },
              {
                key: 'act',
                header: 'Actions',
                render: (r) => (
                  <div style={{ display: 'flex', gap: 6 }}>
                    {r.status === 'DRAFT' && (
                      <button type="button" className="lx-btn lx-btn-gold" onClick={() => void api.league.updateLeagueStatus(String(r.id), 'ACTIVE').then(loadLeagues)}>
                        Activate
                      </button>
                    )}
                    <button
                      type="button"
                      className="lx-btn lx-btn-danger"
                      onClick={async () => {
                        await api.league.archiveLeague(String(r.id));
                        setMsg(`Archived league ${String(r.name)}`);
                        await loadLeagues();
                      }}
                    >
                      Archive
                    </button>
                  </div>
                ),
              },
            ]}
          />
        </div>
      </div>

      {selectedLeagueId && (
        <>
          <div className="lx-grid-2">
            <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
              <h3 style={{ margin: 0 }}>League Settings & Analytics ({String(leagueDetail?.name || selectedLeagueId.slice(0, 8))})</h3>
              <form
                onSubmit={async (e) => {
                  e.preventDefault();
                  await api.league.updateLeague(selectedLeagueId, leagueEditForm);
                  setMsg('League updated');
                  await loadLeagues();
                  await loadLeagueDetails(selectedLeagueId);
                }}
                style={{ display: 'grid', gridTemplateColumns: '2fr 1fr auto', gap: 6 }}
              >
                <input className="lx-input" value={leagueEditForm.name} onChange={(e) => setLeagueEditForm({ ...leagueEditForm, name: e.target.value })} placeholder="League Name" required />
                <input className="lx-input" value={leagueEditForm.countryCode} onChange={(e) => setLeagueEditForm({ ...leagueEditForm, countryCode: e.target.value })} placeholder="Country" />
                <button type="submit" className="lx-btn lx-btn-primary">Save</button>
              </form>
              <div className="lx-muted" style={{ fontSize: 12 }}>
                Stats: {leagueStats ? JSON.stringify(leagueStats) : 'N/A'} | Analytics: {leagueAnalytics ? JSON.stringify(leagueAnalytics) : 'N/A'}
              </div>
            </div>

            <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
              <h3 style={{ margin: 0 }}>League Members ({members.length})</h3>
              <form
                onSubmit={async (e) => {
                  e.preventDefault();
                  await api.league.addLeagueMember(selectedLeagueId, memberForm);
                  setMemberForm({ userId: '', memberType: 'MANAGER' });
                  setMsg('League member added');
                  await loadLeagueDetails(selectedLeagueId);
                }}
                style={{ display: 'grid', gridTemplateColumns: '2fr 1fr auto', gap: 6 }}
              >
                <input className="lx-input" placeholder="User UUID" value={memberForm.userId} onChange={(e) => setMemberForm({ ...memberForm, userId: e.target.value })} required />
                <input className="lx-input" placeholder="Member Type" value={memberForm.memberType} onChange={(e) => setMemberForm({ ...memberForm, memberType: e.target.value })} />
                <button type="submit" className="lx-btn lx-btn-primary">Add</button>
              </form>
              <DataTable
                rows={members}
                keyExtractor={(r) => String(r.userId || r.id)}
                columns={[
                  { key: 'user', header: 'User', render: (r) => String(r.userEmail || r.userId) },
                  { key: 'type', header: 'Role', render: (r) => String(r.memberType || '') },
                  {
                    key: 'rm',
                    header: 'Remove',
                    render: (r) => (
                      <button type="button" className="lx-btn lx-btn-danger" onClick={() => void api.league.removeLeagueMember(selectedLeagueId, String(r.userId)).then(() => loadLeagueDetails(selectedLeagueId))}>
                        Remove
                      </button>
                    ),
                  },
                ]}
              />
            </div>
          </div>

          <div className="lx-grid-2">
            <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
              <h3 style={{ margin: 0 }}>Seasons</h3>
              <form
                onSubmit={async (e) => {
                  e.preventDefault();
                  await api.league.createSeason(selectedLeagueId, seasonForm);
                  setSeasonForm({ name: '', startDate: '', endDate: '' });
                  await loadLeagueDetails(selectedLeagueId);
                }}
                style={{ display: 'grid', gridTemplateColumns: '1fr 1fr 1fr auto', gap: 6 }}
              >
                <input className="lx-input" placeholder="2026 Season" value={seasonForm.name} onChange={(e) => setSeasonForm({ ...seasonForm, name: e.target.value })} required />
                <input type="date" className="lx-input" value={seasonForm.startDate} onChange={(e) => setSeasonForm({ ...seasonForm, startDate: e.target.value })} required />
                <input type="date" className="lx-input" value={seasonForm.endDate} onChange={(e) => setSeasonForm({ ...seasonForm, endDate: e.target.value })} required />
                <button type="submit" className="lx-btn lx-btn-primary">Add</button>
              </form>
              <DataTable
                rows={seasons}
                keyExtractor={(r) => String(r.id)}
                columns={[
                  {
                    key: 'name',
                    header: 'Season',
                    render: (r) => (
                      <button
                        type="button"
                        className="lx-btn lx-btn-outline"
                        onClick={async () => {
                          const s = await api.league.getSeason(selectedLeagueId, String(r.id));
                          setSelectedSeason(s);
                          setSeasonEditForm({ name: String(s.name || ''), status: String(s.status || 'ACTIVE') });
                        }}
                      >
                        {String(r.name)}
                      </button>
                    ),
                  },
                  { key: 'dates', header: 'Dates', render: (r) => `${String(r.startDate)} → ${String(r.endDate)}` },
                  { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.status)} /> },
                  {
                    key: 'actions',
                    header: 'Actions',
                    render: (r) => (
                      <div style={{ display: 'flex', gap: 6 }}>
                        <button type="button" className="lx-btn lx-btn-gold" onClick={() => void api.league.updateSeasonStatus(selectedLeagueId, String(r.id), 'ACTIVE').then(() => loadLeagueDetails(selectedLeagueId))}>
                          Activate
                        </button>
                        <button type="button" className="lx-btn lx-btn-danger" onClick={() => void api.league.cancelSeason(selectedLeagueId, String(r.id)).then(() => loadLeagueDetails(selectedLeagueId))}>
                          Cancel
                        </button>
                      </div>
                    ),
                  },
                ]}
              />
              {selectedSeason && (
                <form
                  onSubmit={async (e) => {
                    e.preventDefault();
                    await api.league.updateSeason(selectedLeagueId, String(selectedSeason.id), { name: seasonEditForm.name });
                    setMsg('Season updated');
                    await loadLeagueDetails(selectedLeagueId);
                  }}
                  style={{ display: 'flex', gap: 6 }}
                >
                  <input className="lx-input" value={seasonEditForm.name} onChange={(e) => setSeasonEditForm({ ...seasonEditForm, name: e.target.value })} />
                  <button type="submit" className="lx-btn lx-btn-primary">Update Season</button>
                </form>
              )}
            </div>

            <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
              <h3 style={{ margin: 0 }}>League Announcements</h3>
              <form
                onSubmit={async (e) => {
                  e.preventDefault();
                  await api.league.createAnnouncement(selectedLeagueId, annForm);
                  setAnnForm({ title: '', body: '', priority: 'NORMAL' });
                  await loadLeagueDetails(selectedLeagueId);
                }}
                style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}
              >
                <input className="lx-input" style={{ flex: 1 }} placeholder="Announcement Title" value={annForm.title} onChange={(e) => setAnnForm({ ...annForm, title: e.target.value })} required />
                <input className="lx-input" style={{ flex: 2 }} placeholder="Message body" value={annForm.body} onChange={(e) => setAnnForm({ ...annForm, body: e.target.value })} required />
                <button type="submit" className="lx-btn lx-btn-primary">Draft</button>
              </form>
              <DataTable
                rows={announcements}
                keyExtractor={(r) => String(r.id)}
                columns={[
                  {
                    key: 'title',
                    header: 'Title',
                    render: (r) => (
                      <button
                        type="button"
                        className="lx-btn lx-btn-outline"
                        onClick={async () => {
                          const a = await api.league.getAnnouncement(selectedLeagueId, String(r.id));
                          setSelectedAnn(a);
                          setAnnEditForm({ title: String(a.title || ''), body: String(a.body || ''), priority: String(a.priority || 'NORMAL') });
                        }}
                      >
                        {String(r.title)}
                      </button>
                    ),
                  },
                  { key: 'prio', header: 'Priority', render: (r) => <StatusBadge status={String(r.priority)} /> },
                  {
                    key: 'pub',
                    header: 'Actions',
                    render: (r) => (
                      <div style={{ display: 'flex', gap: 6 }}>
                        {!r.publishedAt && (
                          <button type="button" className="lx-btn lx-btn-gold" onClick={() => void api.league.publishAnnouncement(selectedLeagueId, String(r.id)).then(() => loadLeagueDetails(selectedLeagueId))}>
                            Publish
                          </button>
                        )}
                        <button type="button" className="lx-btn lx-btn-danger" onClick={() => void api.league.deleteAnnouncement(selectedLeagueId, String(r.id)).then(() => loadLeagueDetails(selectedLeagueId))}>
                          Delete
                        </button>
                      </div>
                    ),
                  },
                ]}
              />
              {selectedAnn && (
                <form
                  onSubmit={async (e) => {
                    e.preventDefault();
                    await api.league.updateAnnouncement(selectedLeagueId, String(selectedAnn.id), annEditForm);
                    setMsg('Announcement updated');
                    await loadLeagueDetails(selectedLeagueId);
                  }}
                  style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}
                >
                  <input className="lx-input" style={{ flex: 1 }} value={annEditForm.title} onChange={(e) => setAnnEditForm({ ...annEditForm, title: e.target.value })} />
                  <input className="lx-input" style={{ flex: 2 }} value={annEditForm.body} onChange={(e) => setAnnEditForm({ ...annEditForm, body: e.target.value })} />
                  <button type="submit" className="lx-btn lx-btn-primary">Update</button>
                </form>
              )}
            </div>
          </div>

          <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
            <h3 style={{ margin: 0 }}>Transfer Windows ({windows.length})</h3>
            <form
              onSubmit={async (e) => {
                e.preventDefault();
                await api.league.createTransferWindow(selectedLeagueId, {
                  seasonId: windowForm.seasonId || undefined,
                  name: windowForm.name,
                  windowType: windowForm.windowType,
                  opensAt: new Date(windowForm.opensAt).toISOString(),
                  closesAt: new Date(windowForm.closesAt).toISOString(),
                });
                setWindowForm({ seasonId: '', name: '', windowType: 'PRIMARY', opensAt: '', closesAt: '' });
                setMsg('Transfer window created');
                await loadLeagueDetails(selectedLeagueId);
              }}
              style={{ display: 'grid', gridTemplateColumns: '1fr 1fr 1fr 1fr 1fr auto', gap: 6 }}
            >
              <input className="lx-input" placeholder="Window Name" value={windowForm.name} onChange={(e) => setWindowForm({ ...windowForm, name: e.target.value })} required />
              <select className="lx-select" value={windowForm.windowType} onChange={(e) => setWindowForm({ ...windowForm, windowType: e.target.value })}>
                <option value="PRIMARY">PRIMARY</option>
                <option value="MID_SEASON">MID_SEASON</option>
                <option value="EMERGENCY">EMERGENCY</option>
              </select>
              <input className="lx-input" placeholder="Season UUID (opt)" value={windowForm.seasonId} onChange={(e) => setWindowForm({ ...windowForm, seasonId: e.target.value })} />
              <input type="datetime-local" className="lx-input" value={windowForm.opensAt} onChange={(e) => setWindowForm({ ...windowForm, opensAt: e.target.value })} required />
              <input type="datetime-local" className="lx-input" value={windowForm.closesAt} onChange={(e) => setWindowForm({ ...windowForm, closesAt: e.target.value })} required />
              <button type="submit" className="lx-btn lx-btn-primary">Create</button>
            </form>
            <DataTable
              rows={windows}
              keyExtractor={(r) => String(r.id)}
              columns={[
                {
                  key: 'name',
                  header: 'Window',
                  render: (r) => (
                    <button
                      type="button"
                      className="lx-btn lx-btn-outline"
                      onClick={async () => {
                        const w = await api.league.getTransferWindow(selectedLeagueId, String(r.id));
                        setSelectedWindow(w);
                        setWindowEditName(String(w.name || ''));
                      }}
                    >
                      {String(r.name)}
                    </button>
                  ),
                },
                { key: 'type', header: 'Type', render: (r) => String(r.windowType || '') },
                { key: 'status', header: 'Active', render: (r) => <StatusBadge status={r.active ? 'ACTIVE' : 'INACTIVE'} /> },
                {
                  key: 'actions',
                  header: 'Actions',
                  render: (r) => (
                    <div style={{ display: 'flex', gap: 6 }}>
                      <button type="button" className="lx-btn lx-btn-gold" onClick={() => void api.league.activateTransferWindow(selectedLeagueId, String(r.id)).then(() => loadLeagueDetails(selectedLeagueId))}>
                        Activate
                      </button>
                      <button type="button" className="lx-btn lx-btn-outline" onClick={() => void api.league.deactivateTransferWindow(selectedLeagueId, String(r.id)).then(() => loadLeagueDetails(selectedLeagueId))}>
                        Deactivate
                      </button>
                    </div>
                  ),
                },
              ]}
            />
            {selectedWindow && (
              <form
                onSubmit={async (e) => {
                  e.preventDefault();
                  await api.league.updateTransferWindow(selectedLeagueId, String(selectedWindow.id), { name: windowEditName });
                  setMsg('Transfer window updated');
                  await loadLeagueDetails(selectedLeagueId);
                }}
                style={{ display: 'flex', gap: 6 }}
              >
                <input className="lx-input" value={windowEditName} onChange={(e) => setWindowEditName(e.target.value)} />
                <button type="submit" className="lx-btn lx-btn-primary">Update Window</button>
              </form>
            )}
          </div>
        </>
      )}
    </div>
  );
}
