import React, { useCallback, useEffect, useState } from 'react';
import { ApiClientError, DataTable, GenericRecord, StatusBadge, useAuth } from '@leaguenex/shared';

export function LeaguesAndSeasonsPage() {
  const { api } = useAuth();
  const [leagues, setLeagues] = useState<GenericRecord[]>([]);
  const [orgs, setOrgs] = useState<GenericRecord[]>([]);
  const [sports, setSports] = useState<GenericRecord[]>([]);
  const [selectedLeagueId, setSelectedLeagueId] = useState('');
  const [seasons, setSeasons] = useState<GenericRecord[]>([]);
  const [announcements, setAnnouncements] = useState<GenericRecord[]>([]);
  const [windows, setWindows] = useState<GenericRecord[]>([]);
  const [leagueForm, setLeagueForm] = useState({ organizationId: '', sportId: '', name: '', slug: '', countryCode: 'IN' });
  const [seasonForm, setSeasonForm] = useState({ name: '', startDate: '', endDate: '' });
  const [annForm, setAnnForm] = useState({ title: '', body: '', priority: 'NORMAL' });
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
      const [se, an, tw] = await Promise.all([
        api.league.listSeasons(leagueId, { page: 0, size: 20 }),
        api.league.listAnnouncements(leagueId, { page: 0, size: 20 }),
        api.league.listTransferWindows(leagueId, { page: 0, size: 20 }),
      ]);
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
                header: 'Activate',
                render: (r) => r.status === 'DRAFT' ? (
                  <button type="button" className="lx-btn lx-btn-gold" onClick={() => void api.league.updateLeagueStatus(String(r.id), 'ACTIVE').then(loadLeagues)}>
                    Activate
                  </button>
                ) : '—',
              },
            ]}
          />
        </div>
      </div>

      {selectedLeagueId && (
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
                { key: 'name', header: 'Season', render: (r) => <strong>{String(r.name)}</strong> },
                { key: 'dates', header: 'Dates', render: (r) => `${String(r.startDate)} → ${String(r.endDate)}` },
                { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.status)} /> },
              ]}
            />
          </div>

          <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
            <h3 style={{ margin: 0 }}>League Announcements & Transfer Windows ({windows.length})</h3>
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
                { key: 'title', header: 'Title', render: (r) => <strong>{String(r.title)}</strong> },
                { key: 'prio', header: 'Priority', render: (r) => <StatusBadge status={String(r.priority)} /> },
                {
                  key: 'pub',
                  header: 'Publish',
                  render: (r) => !r.publishedAt ? (
                    <button type="button" className="lx-btn lx-btn-gold" onClick={() => void api.league.publishAnnouncement(selectedLeagueId, String(r.id)).then(() => loadLeagueDetails(selectedLeagueId))}>
                      Publish
                    </button>
                  ) : <StatusBadge status="PUBLISHED" />,
                },
              ]}
            />
          </div>
        </div>
      )}
    </div>
  );
}
