import React, { useCallback, useEffect, useState } from 'react';
import { Download, RefreshCw, ShieldCheck, Trash2, Upload, Radio } from 'lucide-react';
import { useAuth } from '../auth/AuthContext';
import { ApiClientError } from '../api/http';
import { DataTable, StatusBadge } from '../ui/components';
import type { GenericRecord } from '../types/common';

export function FileVaultPage({
  defaultOwnerType = 'GENERAL',
  canScan = false,
}: {
  defaultOwnerType?: string;
  canScan?: boolean;
}) {
  const { api } = useAuth();
  const [file, setFile] = useState<File | null>(null);
  const [ownerType, setOwnerType] = useState(defaultOwnerType);
  const [ownerId, setOwnerId] = useState('');
  const [lookupId, setLookupId] = useState('');
  const [uploadedFiles, setUploadedFiles] = useState<GenericRecord[]>([]);
  const [message, setMessage] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  const handleUpload = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    setMessage(null);
    if (!file) {
      setError('Select a file to upload');
      return;
    }
    try {
      const res = await api.ops.uploadFile(file, ownerType, ownerId.trim() || undefined, `upload-${Date.now()}`);
      setUploadedFiles((prev) => [res, ...prev]);
      setMessage(`Uploaded ${String(res.originalFilename)} (scan status: ${String(res.virusScanStatus)})`);
      setFile(null);
    } catch (err) {
      setError(err instanceof ApiClientError ? err.message : 'File upload failed');
    }
  };

  const inspectFile = async () => {
    if (!lookupId.trim()) return;
    setError(null);
    try {
      const meta = await api.ops.getFileMetadata(lookupId.trim());
      setUploadedFiles((prev) => [meta, ...prev.filter((f) => f.fileId !== meta.fileId)]);
    } catch (err) {
      setError(err instanceof ApiClientError ? err.message : 'Unable to fetch file metadata');
    }
  };

  const downloadFile = async (f: GenericRecord) => {
    setError(null);
    try {
      const blob = await api.ops.downloadFile(String(f.fileId));
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = String(f.originalFilename || 'download');
      a.click();
      URL.revokeObjectURL(url);
    } catch (err) {
      setError(err instanceof ApiClientError ? err.message : 'File download blocked or failed');
    }
  };

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 16 }}>
      {message && <div className="lx-alert lx-alert-success">{message}</div>}
      {error && <div className="lx-alert lx-alert-error">{error}</div>}

      <div className="lx-grid-2">
        <form className="lx-card" onSubmit={handleUpload} style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
          <h3 style={{ margin: 0 }}>Upload Secure File</h3>
          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 10 }}>
            <div>
              <label className="lx-label">Owner Type</label>
              <select className="lx-select" value={ownerType} onChange={(e) => setOwnerType(e.target.value)}>
                <option value="GENERAL">GENERAL</option>
                <option value="ATHLETE_DOCUMENT">ATHLETE_DOCUMENT</option>
                <option value="CLUB">CLUB</option>
                <option value="TEAM">TEAM</option>
                <option value="LEAGUE">LEAGUE</option>
                <option value="COMPETITION">COMPETITION</option>
                <option value="CONTRACT">CONTRACT</option>
              </select>
            </div>
            <div>
              <label className="lx-label">Owner UUID (if scoped)</label>
              <input className="lx-input" value={ownerId} onChange={(e) => setOwnerId(e.target.value)} placeholder="Optional for GENERAL" />
            </div>
          </div>
          <div>
            <label className="lx-label">File (pdf, png, jpg, webp, txt, csv — max 10MB)</label>
            <input type="file" className="lx-input" onChange={(e) => setFile(e.target.files?.[0] || null)} />
          </div>
          <button type="submit" className="lx-btn lx-btn-primary">
            <Upload size={15} /> Upload File
          </button>
        </form>

        <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
          <h3 style={{ margin: 0 }}>Inspect Existing File by UUID</h3>
          <p className="lx-muted" style={{ margin: 0 }}>
            Files remain <code>PENDING</code> until scanned by ClamAV (`CLAMAV_ENABLED=true`). Downloads are blocked until status is <code>CLEAN</code>.
          </p>
          <div style={{ display: 'flex', gap: 8 }}>
            <input className="lx-input" value={lookupId} onChange={(e) => setLookupId(e.target.value)} placeholder="File UUID" />
            <button type="button" className="lx-btn lx-btn-outline" onClick={() => void inspectFile()}>Lookup</button>
          </div>
        </div>
      </div>

      <div className="lx-card">
        <h3 style={{ marginTop: 0 }}>Session File Registry</h3>
        <DataTable
          rows={uploadedFiles}
          keyExtractor={(r) => String(r.fileId)}
          emptyText="Upload or lookup a file UUID to inspect scan status and actions"
          columns={[
            { key: 'name', header: 'Filename', render: (r) => <strong>{String(r.originalFilename || '')}</strong> },
            { key: 'owner', header: 'Owner Type', render: (r) => String(r.ownerType || '') },
            { key: 'size', header: 'Bytes', render: (r) => String(r.sizeBytes ?? 0) },
            { key: 'scan', header: 'Malware Scan', render: (r) => <StatusBadge status={String(r.virusScanStatus || 'PENDING')} /> },
            {
              key: 'actions',
              header: 'Actions',
              render: (r) => (
                <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
                  {canScan && (
                    <>
                      <button
                        type="button"
                        className="lx-btn lx-btn-outline"
                        onClick={async () => {
                          try {
                            const s = await api.ops.scanFile(String(r.fileId));
                            setUploadedFiles((prev) =>
                              prev.map((item) => (item.fileId === r.fileId ? { ...item, ...s } : item))
                            );
                          } catch (err) {
                            setError(err instanceof ApiClientError ? err.message : 'Scan failed');
                          }
                        }}
                      >
                        <ShieldCheck size={14} /> Scan
                      </button>
                      <button
                        type="button"
                        className="lx-btn lx-btn-outline"
                        onClick={async () => {
                          const s = await api.ops.getFileScanStatus(String(r.fileId));
                          setUploadedFiles((prev) =>
                            prev.map((item) => (item.fileId === r.fileId ? { ...item, ...s } : item))
                          );
                        }}
                      >
                        <RefreshCw size={14} /> Status
                      </button>
                    </>
                  )}
                  <button
                    type="button"
                    className="lx-btn lx-btn-gold"
                    disabled={r.virusScanStatus !== 'CLEAN'}
                    onClick={() => void downloadFile(r)}
                  >
                    <Download size={14} /> Download
                  </button>
                  <button
                    type="button"
                    className="lx-btn lx-btn-danger"
                    onClick={async () => {
                      await api.ops.deleteFile(String(r.fileId));
                      setUploadedFiles((prev) => prev.filter((item) => item.fileId !== r.fileId));
                    }}
                  >
                    <Trash2 size={14} />
                  </button>
                </div>
              ),
            },
          ]}
        />
      </div>
    </div>
  );
}

export function StandingsRankingsPage({ canRecalculate = false }: { canRecalculate?: boolean }) {
  const { api, stomp } = useAuth();
  const [competitionId, setCompetitionId] = useState('');
  const [standings, setStandings] = useState<GenericRecord[]>([]);
  const [teamRankings, setTeamRankings] = useState<GenericRecord[]>([]);
  const [athleteRankings, setAthleteRankings] = useState<GenericRecord[]>([]);
  const [history, setHistory] = useState<GenericRecord[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [message, setMessage] = useState<string | null>(null);

  const loadStandings = useCallback(async () => {
    setError(null);
    try {
      const [st, tr, ar] = await Promise.all([
        competitionId.trim()
          ? api.matchStandings.getCompetitionStandings(competitionId.trim())
          : api.matchStandings.listStandings(),
        api.matchStandings.listTeamRankings({ competitionId: competitionId.trim() || undefined, page: 0, size: 10 }),
        api.matchStandings.listAthleteRankings({ competitionId: competitionId.trim() || undefined, page: 0, size: 10 }),
      ]);
      setStandings(st || []);
      setTeamRankings(tr.content || []);
      setAthleteRankings(ar.content || []);
    } catch (err) {
      setError(err instanceof ApiClientError ? err.message : 'Unable to load standings');
    }
  }, [api, competitionId]);

  useEffect(() => {
    void loadStandings();
  }, [loadStandings]);

  useEffect(() => {
    if (!competitionId.trim()) return undefined;
    const unsub = stomp.subscribeCompetitionStandings(competitionId.trim(), () => {
      void loadStandings();
    });
    return () => unsub();
  }, [stomp, competitionId, loadStandings]);

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 16 }}>
      {message && <div className="lx-alert lx-alert-success">{message}</div>}
      {error && <div className="lx-alert lx-alert-error">{error}</div>}

      <div className="lx-filter-bar">
        <span style={{ fontWeight: 700, fontSize: 13 }}>Competition ID:</span>
        <input
          className="lx-input"
          style={{ maxWidth: 320 }}
          value={competitionId}
          onChange={(e) => setCompetitionId(e.target.value)}
          placeholder="Optional competition UUID"
        />
        <button type="button" className="lx-btn lx-btn-outline" onClick={() => void loadStandings()}>
          Load Standings
        </button>
        {canRecalculate && competitionId.trim() && (
          <>
            <button
              type="button"
              className="lx-btn lx-btn-gold"
              onClick={async () => {
                try {
                  await api.matchStandings.recalculateStandings(competitionId.trim(), `recalc-${Date.now()}`);
                  setMessage('Standings recalculated and live update broadcast');
                  await loadStandings();
                } catch (err) {
                  setError(err instanceof ApiClientError ? err.message : 'Recalculation failed');
                }
              }}
            >
              Recalculate Standings
            </button>
            <button
              type="button"
              className="lx-btn lx-btn-outline"
              onClick={async () => {
                const h = await api.matchStandings.getStandingsHistory(competitionId.trim());
                setHistory(h || []);
              }}
            >
              Load Snapshot History
            </button>
          </>
        )}
      </div>

      <div className="lx-card">
        <h3 style={{ marginTop: 0 }}>Competition Standings</h3>
        <DataTable
          rows={standings}
          keyExtractor={(r, i) => `${r.teamId || i}`}
          columns={[
            { key: 'rank', header: '#', render: (r) => <strong>{String(r.rankPosition ?? '')}</strong> },
            { key: 'team', header: 'Team', render: (r) => String(r.teamName || r.teamId || '') },
            { key: 'played', header: 'P', render: (r) => String(r.played ?? 0) },
            { key: 'won', header: 'W', render: (r) => String(r.won ?? 0) },
            { key: 'drawn', header: 'D', render: (r) => String(r.drawn ?? 0) },
            { key: 'lost', header: 'L', render: (r) => String(r.lost ?? 0) },
            { key: 'diff', header: 'Diff', render: (r) => String(r.scoreDifference ?? 0) },
            { key: 'pts', header: 'Pts', render: (r) => <strong>{String(r.points ?? 0)}</strong> },
          ]}
        />
      </div>

      <div className="lx-grid-2">
        <div className="lx-card">
          <h3 style={{ marginTop: 0 }}>Top Team Rankings</h3>
          <DataTable
            rows={teamRankings}
            keyExtractor={(r, i) => `${r.id || r.teamId || i}`}
            columns={[
              { key: 'rank', header: '#', render: (r) => String(r.rankPosition ?? '') },
              { key: 'team', header: 'Team', render: (r) => String(r.teamName || r.teamId || '') },
              { key: 'type', header: 'Category', render: (r) => String(r.rankingType || '') },
              { key: 'val', header: 'Score', render: (r) => <strong>{String(r.metricValue ?? 0)}</strong> },
            ]}
          />
        </div>
        <div className="lx-card">
          <h3 style={{ marginTop: 0 }}>Top Athlete Rankings</h3>
          <DataTable
            rows={athleteRankings}
            keyExtractor={(r, i) => `${r.id || r.athleteId || i}`}
            columns={[
              { key: 'rank', header: '#', render: (r) => String(r.rankPosition ?? '') },
              { key: 'athlete', header: 'Athlete', render: (r) => String(r.athleteName || r.athleteId || '') },
              { key: 'type', header: 'Category', render: (r) => String(r.rankingType || '') },
              { key: 'val', header: 'Value', render: (r) => <strong>{String(r.metricValue ?? 0)}</strong> },
            ]}
          />
        </div>
      </div>

      {history.length > 0 && (
        <div className="lx-card">
          <h3 style={{ marginTop: 0 }}>Historical Standings Snapshot</h3>
          <DataTable
            rows={history}
            keyExtractor={(r, i) => `${r.teamId || i}-hist`}
            columns={[
              { key: 'rank', header: '#', render: (r) => String(r.rankPosition ?? '') },
              { key: 'team', header: 'Team', render: (r) => String(r.teamName || r.teamId || '') },
              { key: 'pts', header: 'Pts', render: (r) => String(r.points ?? 0) },
            ]}
          />
        </div>
      )}
    </div>
  );
}

export function MatchLiveConsolePage({ canVerify = false }: { canVerify?: boolean }) {
  const { api, stomp } = useAuth();
  const [matches, setMatches] = useState<GenericRecord[]>([]);
  const [selectedMatchId, setSelectedMatchId] = useState('');
  const [events, setEvents] = useState<GenericRecord[]>([]);
  const [lineups, setLineups] = useState<GenericRecord[]>([]);
  const [eventType, setEventType] = useState('GOAL');
  const [elapsedSeconds, setElapsedSeconds] = useState('60');
  const [periodLabel, setPeriodLabel] = useState('1H');
  const [homeScore, setHomeScore] = useState('0');
  const [awayScore, setAwayScore] = useState('0');
  const [resultType, setResultType] = useState('HOME_WIN');
  const [liveLog, setLiveLog] = useState<string[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [message, setMessage] = useState<string | null>(null);

  const loadMatches = useCallback(async () => {
    try {
      const res = await api.matchStandings.listMatches({ page: 0, size: 20 });
      setMatches(res.content || []);
      if (!selectedMatchId && res.content?.length) {
        setSelectedMatchId(String(res.content[0].id));
      }
    } catch (err) {
      setError(err instanceof ApiClientError ? err.message : 'Unable to load matches');
    }
  }, [api, selectedMatchId]);

  const loadMatchDetails = useCallback(async (matchId: string) => {
    if (!matchId) return;
    try {
      const [ev, lu] = await Promise.all([
        api.matchStandings.listMatchEvents(matchId),
        api.matchStandings.listMatchLineups(matchId),
      ]);
      setEvents(ev || []);
      setLineups(lu || []);
    } catch {
      // Ignore detail errors on empty matches
    }
  }, [api]);

  useEffect(() => {
    void loadMatches();
  }, [loadMatches]);

  useEffect(() => {
    if (!selectedMatchId) return undefined;
    void loadMatchDetails(selectedMatchId);
    const unsub = stomp.subscribeMatch(selectedMatchId, (payload) => {
      setLiveLog((prev) => [`[${new Date().toLocaleTimeString()}] ${String(payload.updateType || 'UPDATE')}`, ...prev.slice(0, 9)]);
      void loadMatchDetails(selectedMatchId);
    });
    return () => unsub();
  }, [selectedMatchId, stomp, loadMatchDetails]);

  const sendLiveEvent = async (viaWs: boolean) => {
    if (!selectedMatchId) return;
    setError(null);
    setMessage(null);
    try {
      if (viaWs) {
        stomp.publishMatchEvent(selectedMatchId, {
          eventType,
          periodLabel,
          elapsedSeconds: Number(elapsedSeconds) || 0,
          idempotencyKey: `ws-${Date.now()}`,
        });
        stomp.publishMatchPing(selectedMatchId);
        setMessage('Published live event via STOMP /app/matches/{matchId}/events');
      } else {
        await api.matchStandings.recordMatchEvent(selectedMatchId, {
          eventType,
          periodLabel,
          elapsedSeconds: Number(elapsedSeconds) || 0,
        }, `rest-${Date.now()}`);
        setMessage('Recorded match event via REST API');
        await loadMatchDetails(selectedMatchId);
      }
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to record event');
    }
  };

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 16 }}>
      {message && <div className="lx-alert lx-alert-success">{message}</div>}
      {error && <div className="lx-alert lx-alert-error">{error}</div>}

      <div className="lx-filter-bar">
        <span style={{ fontWeight: 700, fontSize: 13 }}>Select Match:</span>
        <select className="lx-select" style={{ maxWidth: 340 }} value={selectedMatchId} onChange={(e) => setSelectedMatchId(e.target.value)}>
          <option value="">-- Select a match --</option>
          {matches.map((m) => (
            <option key={String(m.id)} value={String(m.id)}>
              {String(m.id).slice(0, 8)} — {String(m.status)}
            </option>
          ))}
        </select>
        {selectedMatchId && (
          <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
            <button type="button" className="lx-btn lx-btn-outline" onClick={() => void api.matchStandings.startMatch(selectedMatchId).then(loadMatches)}>Start</button>
            <button type="button" className="lx-btn lx-btn-outline" onClick={() => void api.matchStandings.halftimeMatch(selectedMatchId).then(loadMatches)}>Halftime</button>
            <button type="button" className="lx-btn lx-btn-outline" onClick={() => void api.matchStandings.resumeMatch(selectedMatchId).then(loadMatches)}>Resume</button>
            <button type="button" className="lx-btn lx-btn-gold" onClick={() => void api.matchStandings.completeMatch(selectedMatchId, `comp-${Date.now()}`).then(loadMatches)}>Complete</button>
            {canVerify && (
              <button type="button" className="lx-btn lx-btn-primary" onClick={() => void api.matchStandings.verifyMatchResult(selectedMatchId, `ver-${Date.now()}`).then(loadMatches)}>Verify Result</button>
            )}
          </div>
        )}
      </div>

      <div className="lx-grid-2">
        <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
          <h3 style={{ margin: 0 }}>Record Live Event</h3>
          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr 1fr', gap: 8 }}>
            <input className="lx-input" value={eventType} onChange={(e) => setEventType(e.target.value)} placeholder="GOAL / RUN / FOUL" />
            <input className="lx-input" value={periodLabel} onChange={(e) => setPeriodLabel(e.target.value)} placeholder="1H" />
            <input className="lx-input" type="number" value={elapsedSeconds} onChange={(e) => setElapsedSeconds(e.target.value)} placeholder="Seconds" />
          </div>
          <div style={{ display: 'flex', gap: 8 }}>
            <button type="button" className="lx-btn lx-btn-primary" onClick={() => void sendLiveEvent(false)}>Record via REST</button>
            <button type="button" className="lx-btn lx-btn-gold" onClick={() => void sendLiveEvent(true)}>
              <Radio size={14} /> Stream via STOMP
            </button>
          </div>
          {liveLog.length > 0 && (
            <div style={{ background: '#f8fafc', padding: 10, borderRadius: 8, fontSize: 12 }}>
              <strong>Live WebSocket Feed (/topic/matches/{selectedMatchId.slice(0, 8)}):</strong>
              {liveLog.map((entry, idx) => <div key={idx}>{entry}</div>)}
            </div>
          )}
        </div>

        <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
          <h3 style={{ margin: 0 }}>Submit Match Result</h3>
          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr 1fr', gap: 8 }}>
            <input className="lx-input" type="number" value={homeScore} onChange={(e) => setHomeScore(e.target.value)} placeholder="Home Score" />
            <input className="lx-input" type="number" value={awayScore} onChange={(e) => setAwayScore(e.target.value)} placeholder="Away Score" />
            <select className="lx-select" value={resultType} onChange={(e) => setResultType(e.target.value)}>
              <option value="HOME_WIN">HOME_WIN</option>
              <option value="AWAY_WIN">AWAY_WIN</option>
              <option value="DRAW">DRAW</option>
              <option value="TIE">TIE</option>
              <option value="NO_RESULT">NO_RESULT</option>
            </select>
          </div>
          <button
            type="button"
            className="lx-btn lx-btn-primary"
            onClick={async () => {
              if (!selectedMatchId) return;
              try {
                await api.matchStandings.submitMatchResult(selectedMatchId, {
                  homeScore: Number(homeScore),
                  awayScore: Number(awayScore),
                  resultType,
                }, `res-${Date.now()}`);
                setMessage('Match result submitted');
              } catch (err) {
                setError(err instanceof ApiClientError ? err.message : 'Submit failed');
              }
            }}
          >
            Submit Result
          </button>
        </div>
      </div>

      <div className="lx-grid-2">
        <div className="lx-card">
          <h3 style={{ marginTop: 0 }}>Match Events ({events.length})</h3>
          <DataTable
            rows={events}
            keyExtractor={(r, i) => `${r.id || i}`}
            columns={[
              { key: 'seq', header: '#', render: (r) => String(r.sequence_number ?? '') },
              { key: 'type', header: 'Event', render: (r) => <strong>{String(r.event_type || '')}</strong> },
              { key: 'period', header: 'Period', render: (r) => String(r.period_label || '') },
              { key: 'sec', header: 'Sec', render: (r) => String(r.elapsed_seconds ?? 0) },
            ]}
          />
        </div>
        <div className="lx-card">
          <h3 style={{ marginTop: 0 }}>Submitted Lineups ({lineups.length})</h3>
          <DataTable
            rows={lineups}
            keyExtractor={(r, i) => `${r.id || i}`}
            columns={[
              { key: 'athlete', header: 'Athlete ID', render: (r) => String(r.athlete_id || '').slice(0, 8) },
              { key: 'jersey', header: 'Jersey', render: (r) => String(r.jersey_number ?? '') },
              { key: 'role', header: 'Role', render: (r) => <StatusBadge status={String(r.lineup_role || '')} /> },
            ]}
          />
        </div>
      </div>
    </div>
  );
}
