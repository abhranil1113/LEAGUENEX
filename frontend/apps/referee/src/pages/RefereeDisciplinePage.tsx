import React, { useCallback, useEffect, useState } from 'react';
import { ApiClientError, DataTable, GenericRecord, StatusBadge, useAuth } from '@leaguenex/shared';

export function RefereeDisciplinePage() {
  const { api } = useAuth();
  const [cases, setCases] = useState<GenericRecord[]>([]);
  const [selectedCaseId, setSelectedCaseId] = useState('');
  const [caseDetail, setCaseDetail] = useState<GenericRecord | null>(null);
  const [caseEditTitle, setCaseEditTitle] = useState('');
  const [assignToUserId, setAssignToUserId] = useState('');
  const [actions, setActions] = useState<GenericRecord[]>([]);
  const [actionForm, setActionForm] = useState({ actionType: 'SUSPENSION', matchesCount: '1', fineAmount: '0', notes: '' });
  const [selectedActionId, setSelectedActionId] = useState('');
  const [suspensions, setSuspensions] = useState<GenericRecord[]>([]);
  const [serveMatchId, setServeMatchId] = useState('');
  const [appeals, setAppeals] = useState<GenericRecord[]>([]);

  const [reportForm, setReportForm] = useState({ matchId: '', reportType: 'POST_MATCH', summary: '' });
  const [caseForm, setCaseForm] = useState({ competitionId: '', subjectType: 'ATHLETE', subjectId: '', title: '', description: '' });
  const [reports, setReports] = useState<GenericRecord[]>([]);
  const [selectedReport, setSelectedReport] = useState<GenericRecord | null>(null);
  const [msg, setMsg] = useState<string | null>(null);
  const [err, setErr] = useState<string | null>(null);

  const load = useCallback(async () => {
    try {
      const res = await api.disciplineNotifyAnalytics.listDisciplinaryCases({ page: 0, size: 25 });
      setCases(res.content || []);
    } catch (error) {
      setErr(error instanceof ApiClientError ? error.message : 'Unable to load disciplinary cases');
    }
  }, [api]);

  const loadCaseDetails = useCallback(async (caseId: string) => {
    if (!caseId) return;
    const [detail, acts, apps] = await Promise.all([
      api.disciplineNotifyAnalytics.getDisciplinaryCase(caseId),
      api.disciplineNotifyAnalytics.listDisciplinaryActions(caseId).catch(() => []),
      api.disciplineNotifyAnalytics.listCaseAppeals(caseId).catch(() => []),
    ]);
    setCaseDetail(detail);
    setCaseEditTitle(String(detail.title || ''));
    setActions(Array.isArray(acts) ? acts : []);
    setAppeals(Array.isArray(apps) ? apps : []);
  }, [api]);

  useEffect(() => {
    void load();
  }, [load]);

  useEffect(() => {
    if (selectedCaseId) void loadCaseDetails(selectedCaseId);
  }, [selectedCaseId, loadCaseDetails]);

  useEffect(() => {
    if (!selectedActionId) return;
    void api.disciplineNotifyAnalytics.listSuspensionsForAction(selectedActionId).then((s) => setSuspensions(s || [])).catch(() => setSuspensions([]));
  }, [api, selectedActionId]);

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
              const created = await api.disciplineNotifyAnalytics.submitRefereeReport(reportForm.matchId.trim(), {
                reportType: reportForm.reportType,
                summary: reportForm.summary,
              });
              setReports((prev) => [created, ...prev]);
              setMsg('Referee report submitted');
            } catch (error) {
              setErr(error instanceof ApiClientError ? error.message : 'Report submission failed');
            }
          }}
          style={{ display: 'flex', flexDirection: 'column', gap: 10 }}
        >
          <h3 style={{ margin: 0 }}>Submit Match Referee Report</h3>
          <div style={{ display: 'grid', gridTemplateColumns: '2fr 1fr', gap: 8 }}>
            <input className="lx-input" placeholder="Match UUID" value={reportForm.matchId} onChange={(e) => setReportForm({ ...reportForm, matchId: e.target.value })} required />
            <select className="lx-select" value={reportForm.reportType} onChange={(e) => setReportForm({ ...reportForm, reportType: e.target.value })}>
              <option value="POST_MATCH">POST_MATCH</option>
              <option value="INCIDENT">INCIDENT</option>
              <option value="PRE_MATCH">PRE_MATCH</option>
              <option value="ABANDONMENT">ABANDONMENT</option>
            </select>
          </div>
          <textarea className="lx-textarea" rows={2} placeholder="Official match/incident summary..." value={reportForm.summary} onChange={(e) => setReportForm({ ...reportForm, summary: e.target.value })} required />
          <div style={{ display: 'flex', gap: 8 }}>
            <button type="submit" className="lx-btn lx-btn-primary">Submit Report</button>
            <button
              type="button"
              className="lx-btn lx-btn-outline"
              onClick={async () => {
                if (!reportForm.matchId.trim()) return;
                const list = await api.disciplineNotifyAnalytics.listMatchRefereeReports(reportForm.matchId.trim());
                setReports(list || []);
              }}
            >
              Load Match Reports
            </button>
          </div>
        </form>

        <form
          className="lx-card"
          onSubmit={async (e) => {
            e.preventDefault();
            setErr(null);
            try {
              await api.disciplineNotifyAnalytics.createDisciplinaryCase(caseForm);
              setMsg('Disciplinary case opened');
              setCaseForm({ competitionId: '', subjectType: 'ATHLETE', subjectId: '', title: '', description: '' });
              await load();
            } catch (error) {
              setErr(error instanceof ApiClientError ? error.message : 'Failed to create case');
            }
          }}
          style={{ display: 'flex', flexDirection: 'column', gap: 10 }}
        >
          <h3 style={{ margin: 0 }}>Open Disciplinary Case</h3>
          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 8 }}>
            <input className="lx-input" placeholder="Competition UUID" value={caseForm.competitionId} onChange={(e) => setCaseForm({ ...caseForm, competitionId: e.target.value })} required />
            <select className="lx-select" value={caseForm.subjectType} onChange={(e) => setCaseForm({ ...caseForm, subjectType: e.target.value })}>
              <option value="ATHLETE">ATHLETE</option>
              <option value="TEAM">TEAM</option>
              <option value="CLUB">CLUB</option>
            </select>
          </div>
          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 8 }}>
            <input className="lx-input" placeholder="Subject UUID" value={caseForm.subjectId} onChange={(e) => setCaseForm({ ...caseForm, subjectId: e.target.value })} required />
            <input className="lx-input" placeholder="Case Title" value={caseForm.title} onChange={(e) => setCaseForm({ ...caseForm, title: e.target.value })} required />
          </div>
          <input className="lx-input" placeholder="Description" value={caseForm.description} onChange={(e) => setCaseForm({ ...caseForm, description: e.target.value })} />
          <button type="submit" className="lx-btn lx-btn-primary">Open Case</button>
        </form>
      </div>

      {reports.length > 0 && (
        <div className="lx-card">
          <h3 style={{ marginTop: 0 }}>Loaded Referee Reports ({reports.length})</h3>
          <DataTable
            rows={reports}
            keyExtractor={(r) => String(r.id)}
            columns={[
              {
                key: 'type',
                header: 'Type',
                render: (r) => (
                  <button type="button" className="lx-btn lx-btn-outline" onClick={async () => setSelectedReport(await api.disciplineNotifyAnalytics.getRefereeReport(String(r.id)))}>
                    {String(r.reportType)}
                  </button>
                ),
              },
              { key: 'summary', header: 'Summary', render: (r) => String(r.summary || '') },
              {
                key: 'act',
                header: 'Escalate',
                render: (r) => (
                  <button type="button" className="lx-btn lx-btn-gold" onClick={() => void api.disciplineNotifyAnalytics.createCaseFromRefereeReport(String(r.id)).then(load)}>
                    Spawn Case
                  </button>
                ),
              },
            ]}
          />
          {selectedReport && <pre style={{ fontSize: 11, marginTop: 8 }}>{JSON.stringify(selectedReport, null, 2)}</pre>}
        </div>
      )}

      <div className="lx-card">
        <h3 style={{ marginTop: 0 }}>Disciplinary Cases ({cases.length})</h3>
        <DataTable
          rows={cases}
          keyExtractor={(r) => String(r.id)}
          columns={[
            {
              key: 'title',
              header: 'Title',
              render: (r) => (
                <button type="button" className="lx-btn lx-btn-outline" onClick={() => setSelectedCaseId(String(r.id))}>
                  {String(r.title || r.id)}
                </button>
              ),
            },
            { key: 'subj', header: 'Subject', render: (r) => `${String(r.subjectType)} (${String(r.subjectId).slice(0, 8)})` },
            { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.status)} /> },
            {
              key: 'act',
              header: 'Transition',
              render: (r) => r.status === 'OPEN' ? (
                <button type="button" className="lx-btn lx-btn-outline" onClick={() => void api.disciplineNotifyAnalytics.updateDisciplinaryCaseStatus(String(r.id), 'UNDER_INVESTIGATION').then(load)}>
                  Investigate
                </button>
              ) : r.status === 'UNDER_INVESTIGATION' ? (
                <button type="button" className="lx-btn lx-btn-gold" onClick={() => void api.disciplineNotifyAnalytics.updateDisciplinaryCaseStatus(String(r.id), 'DECIDED').then(load)}>
                  Mark Decided
                </button>
              ) : '—',
            },
          ]}
        />
      </div>

      {selectedCaseId && caseDetail && (
        <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
          <h3 style={{ margin: 0 }}>Case Console: {String(caseDetail.title || selectedCaseId.slice(0, 8))}</h3>
          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 8 }}>
            <form
              onSubmit={async (e) => {
                e.preventDefault();
                await api.disciplineNotifyAnalytics.updateDisciplinaryCase(selectedCaseId, { title: caseEditTitle });
                setMsg('Case updated');
                await load();
                await loadCaseDetails(selectedCaseId);
              }}
              style={{ display: 'flex', gap: 6 }}
            >
              <input className="lx-input" value={caseEditTitle} onChange={(e) => setCaseEditTitle(e.target.value)} />
              <button type="submit" className="lx-btn lx-btn-primary">Update Case</button>
            </form>
            <form
              onSubmit={async (e) => {
                e.preventDefault();
                await api.disciplineNotifyAnalytics.assignDisciplinaryCase(selectedCaseId, assignToUserId);
                setAssignToUserId('');
                setMsg('Case assigned');
                await loadCaseDetails(selectedCaseId);
              }}
              style={{ display: 'flex', gap: 6 }}
            >
              <input className="lx-input" placeholder="Assignee User UUID" value={assignToUserId} onChange={(e) => setAssignToUserId(e.target.value)} required />
              <button type="submit" className="lx-btn lx-btn-outline">Assign</button>
            </form>
          </div>

          <h4 style={{ margin: '4px 0 0' }}>Disciplinary Actions & Sanctions ({actions.length})</h4>
          <form
            onSubmit={async (e) => {
              e.preventDefault();
              await api.disciplineNotifyAnalytics.createDisciplinaryAction(selectedCaseId, {
                actionType: actionForm.actionType,
                matchesCount: Number(actionForm.matchesCount) || 1,
                fineAmount: Number(actionForm.fineAmount) || 0,
                notes: actionForm.notes,
              });
              setMsg('Action added');
              await loadCaseDetails(selectedCaseId);
            }}
            style={{ display: 'grid', gridTemplateColumns: '1fr 1fr 1fr 2fr auto', gap: 6 }}
          >
            <select className="lx-select" value={actionForm.actionType} onChange={(e) => setActionForm({ ...actionForm, actionType: e.target.value })}>
              <option value="SUSPENSION">SUSPENSION</option>
              <option value="FINE">FINE</option>
              <option value="WARNING">WARNING</option>
            </select>
            <input type="number" className="lx-input" placeholder="Matches" value={actionForm.matchesCount} onChange={(e) => setActionForm({ ...actionForm, matchesCount: e.target.value })} />
            <input type="number" className="lx-input" placeholder="Fine" value={actionForm.fineAmount} onChange={(e) => setActionForm({ ...actionForm, fineAmount: e.target.value })} />
            <input className="lx-input" placeholder="Notes" value={actionForm.notes} onChange={(e) => setActionForm({ ...actionForm, notes: e.target.value })} />
            <button type="submit" className="lx-btn lx-btn-primary">Add Action</button>
          </form>

          <DataTable
            rows={actions}
            keyExtractor={(r) => String(r.id)}
            columns={[
              { key: 'type', header: 'Type', render: (r) => String(r.actionType || '') },
              { key: 'notes', header: 'Notes', render: (r) => String(r.notes || '') },
              {
                key: 'act',
                header: 'Actions',
                render: (r) => (
                  <div style={{ display: 'flex', gap: 6 }}>
                    <button type="button" className="lx-btn lx-btn-outline" onClick={() => setSelectedActionId(String(r.id))}>Suspensions</button>
                    <button type="button" className="lx-btn lx-btn-outline" onClick={() => void api.disciplineNotifyAnalytics.updateDisciplinaryAction(String(r.id), { notes: 'Confirmed by referee panel' }).then(() => loadCaseDetails(selectedCaseId))}>Confirm</button>
                    <button type="button" className="lx-btn lx-btn-danger" onClick={() => void api.disciplineNotifyAnalytics.deleteDisciplinaryAction(String(r.id)).then(() => loadCaseDetails(selectedCaseId))}>Delete</button>
                  </div>
                ),
              },
            ]}
          />

          {selectedActionId && (
            <div style={{ background: '#f8fafc', padding: 10, borderRadius: 8 }}>
              <strong>Suspensions for Action {selectedActionId.slice(0, 8)} ({suspensions.length})</strong>
              <div style={{ display: 'flex', gap: 6, marginTop: 6 }}>
                <input className="lx-input" style={{ maxWidth: 260 }} placeholder="Match UUID served" value={serveMatchId} onChange={(e) => setServeMatchId(e.target.value)} />
                <button
                  type="button"
                  className="lx-btn lx-btn-gold"
                  onClick={async () => {
                    if (!serveMatchId) return;
                    await api.disciplineNotifyAnalytics.serveSuspension(selectedActionId, { matchId: serveMatchId, notes: 'Served in match' });
                    setServeMatchId('');
                    setMsg('Suspension match served');
                  }}
                >
                  Serve Suspension
                </button>
              </div>
            </div>
          )}

          <h4 style={{ margin: '4px 0 0' }}>Appeals ({appeals.length})</h4>
          <DataTable
            rows={appeals}
            keyExtractor={(r) => String(r.id)}
            columns={[
              { key: 'reason', header: 'Reason', render: (r) => String(r.reason || '') },
              { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.status || 'PENDING')} /> },
              {
                key: 'act',
                header: 'Decide',
                render: (r) => (
                  <div style={{ display: 'flex', gap: 6 }}>
                    <button type="button" className="lx-btn lx-btn-gold" onClick={() => void api.disciplineNotifyAnalytics.decideAppeal(String(r.id), { decision: 'UPHELD', decisionNotes: 'Sanction upheld' }).then(() => loadCaseDetails(selectedCaseId))}>Uphold</button>
                    <button type="button" className="lx-btn lx-btn-danger" onClick={() => void api.disciplineNotifyAnalytics.decideAppeal(String(r.id), { decision: 'OVERTURNED', decisionNotes: 'Appeal granted' }).then(() => loadCaseDetails(selectedCaseId))}>Overturn</button>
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
