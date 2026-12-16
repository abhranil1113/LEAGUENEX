import React, { useCallback, useEffect, useState } from 'react';
import { ApiClientError, DataTable, GenericRecord, StatusBadge, useAuth } from '@leaguenex/shared';

export function RefereeDisciplinePage() {
  const { api } = useAuth();
  const [cases, setCases] = useState<GenericRecord[]>([]);
  const [reportForm, setReportForm] = useState({ matchId: '', reportType: 'POST_MATCH', summary: '' });
  const [caseForm, setCaseForm] = useState({ competitionId: '', subjectType: 'ATHLETE', subjectId: '', title: '', description: '' });
  const [reports, setReports] = useState<GenericRecord[]>([]);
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
              { key: 'type', header: 'Type', render: (r) => <StatusBadge status={String(r.reportType)} /> },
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
        </div>
      )}

      <div className="lx-card">
        <h3 style={{ marginTop: 0 }}>Disciplinary Cases ({cases.length})</h3>
        <DataTable
          rows={cases}
          keyExtractor={(r) => String(r.id)}
          columns={[
            { key: 'title', header: 'Title', render: (r) => <strong>{String(r.title || r.id)}</strong> },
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
    </div>
  );
}
