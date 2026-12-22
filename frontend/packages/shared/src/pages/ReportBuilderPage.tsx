import React, { useEffect, useState } from 'react';
import { useAuth } from '../auth/AuthContext';
import { BarChart3, Download, Play, Plus, Trash2 } from 'lucide-react';

export function ReportBuilderPage() {
  const { api } = useAuth();
  const [datasets, setDatasets] = useState<any[]>([]);
  const [reports, setReports] = useState<any[]>([]);
  const [selectedDataset, setSelectedDataset] = useState('COMPETITION_STANDINGS');
  const [selectedDimensions, setSelectedDimensions] = useState<string[]>([]);
  const [selectedMetrics, setSelectedMetrics] = useState<string[]>([]);
  const [formula, setFormula] = useState('');
  const [name, setName] = useState('');
  const [chartType, setChartType] = useState('TABLE');
  const [execution, setExecution] = useState<any | null>(null);
  const [error, setError] = useState<string | null>(null);

  const load = () => {
    (api as any).reportBuilder?.listDatasets().then(setDatasets).catch(() => {});
    (api as any).reportBuilder?.listReports().then(setReports).catch(() => {});
  };

  useEffect(() => {
    load();
  }, []);

  const create = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    try {
      await (api as any).reportBuilder.createReport({
        name,
        datasetId: selectedDataset,
        dimensions: selectedDimensions,
        metrics: selectedMetrics,
        chartType,
      });
      setName('');
      load();
    } catch (err: any) {
      setError(err?.message || 'Failed to create report');
    }
  };

  const runReport = async (reportId: string) => {
    setError(null);
    try {
      const res = await (api as any).reportBuilder.executeReport(reportId, 100);
      setExecution(res);
    } catch (err: any) {
      setError(err?.message || 'Execution failed');
    }
  };

  return (
    <div style={{ display: 'grid', gap: 20 }}>
      <div>
        <h2 style={{ margin: 0, display: 'flex', alignItems: 'center', gap: 8 }}>
          <BarChart3 size={20} /> Advanced BI & Custom Report Builder
        </h2>
        <p style={{ margin: '4px 0 0', color: '#6b7280' }}>
          Build, execute, and export allowlisted analytical reports.
        </p>
      </div>

      {error && <div style={{ padding: 10, background: '#fee2e2', color: '#991b1b', borderRadius: 6 }}>{error}</div>}

      <form onSubmit={create} style={{ display: 'flex', gap: 10, flexWrap: 'wrap', background: '#fff', padding: 16, borderRadius: 10, border: '1px solid #e5e7eb' }}>
        <input value={name} onChange={(e) => setName(e.target.value)} placeholder="Report name" required style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db', minWidth: 220 }} />
        <select value={selectedDataset} onChange={(e) => setSelectedDataset(e.target.value)} style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }}>
          {(datasets.length > 0 ? datasets : [{ id: 'COMPETITION_STANDINGS', name: 'Competition Standings' }, { id: 'ATHLETE_RANKINGS', name: 'Athlete Rankings' }, { id: 'MATCH_RESULTS', name: 'Verified Match Results' }]).map((d) => (
            <option key={d.id} value={d.id}>{d.name}</option>
          ))}
        </select>
        <select value={chartType} onChange={(e) => setChartType(e.target.value)} style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }}>
          <option value="TABLE">TABLE</option>
          <option value="BAR">BAR</option>
          <option value="LINE">LINE</option>
          <option value="PIE">PIE</option>
          <option value="AREA">AREA</option>
          <option value="KPI">KPI</option>
        </select>
        <input value={formula} onChange={(e) => setFormula(e.target.value)} placeholder="Formula e.g. (won / played) * 100" style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db', minWidth: 220 }} />
        <button type="button" onClick={() => (api as any).reportBuilder?.previewDataset(selectedDataset).then((rows: any[]) => setExecution({ rowCount: rows.length, rows })).catch((err: any) => setError(err?.message || 'Preview failed'))} style={{ padding: '8px 14px', borderRadius: 6, border: '1px solid #2563eb', background: '#fff', color: '#2563eb', fontWeight: 600, cursor: 'pointer' }}>
          Preview Dataset
        </button>
        <button type="submit" style={{ padding: '8px 14px', borderRadius: 6, border: 'none', background: '#2563eb', color: '#fff', fontWeight: 600, cursor: 'pointer', display: 'inline-flex', alignItems: 'center', gap: 6 }}>
          <Plus size={14} /> Create Report
        </button>
      </form>

      <div style={{ display: 'grid', gap: 10 }}>
        {reports.map((r) => (
          <div key={r.id} style={{ padding: 14, background: '#fff', borderRadius: 10, border: '1px solid #e5e7eb', display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <div>
              <div style={{ fontWeight: 600 }}>{r.name}</div>
              <div style={{ fontSize: 12, color: '#6b7280' }}>{r.dataset_id} • {r.chart_type}</div>
            </div>
            <div style={{ display: 'flex', gap: 8 }}>
              <button onClick={() => runReport(r.id)} style={{ padding: '6px 12px', borderRadius: 6, border: '1px solid #2563eb', background: '#fff', color: '#2563eb', cursor: 'pointer', display: 'inline-flex', alignItems: 'center', gap: 4 }}>
                <Play size={13} /> Run
              </button>
              <a href={`/api/v1/analytics/reports/${r.id}/export`} style={{ padding: '6px 12px', borderRadius: 6, border: '1px solid #d1d5db', color: '#111827', textDecoration: 'none', display: 'inline-flex', alignItems: 'center', gap: 4 }}>
                <Download size={13} /> CSV
              </a>
              <button onClick={() => (api as any).reportBuilder.deleteReport(r.id).then(load)} style={{ padding: '6px 10px', borderRadius: 6, border: '1px solid #fecaca', background: '#fff', color: '#dc2626', cursor: 'pointer' }}>
                <Trash2 size={13} />
              </button>
            </div>
          </div>
        ))}
      </div>

      {execution && (
        <div style={{ background: '#fff', padding: 16, borderRadius: 10, border: '1px solid #e5e7eb', overflowX: 'auto' }}>
          <h3 style={{ marginTop: 0 }}>Execution Result ({execution.rowCount} rows)</h3>
          <pre style={{ fontSize: 12, margin: 0 }}>{JSON.stringify(execution.rows?.slice(0, 20), null, 2)}</pre>
        </div>
      )}
    </div>
  );
}
