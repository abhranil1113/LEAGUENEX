import React, { useEffect, useMemo, useState } from 'react';
import { useAuth } from '../auth/AuthContext';
import { ArrowDown, ArrowUp, BarChart3, Download, Play, Plus, Trash2, X } from 'lucide-react';

type DragPayload = { kind: 'dimension' | 'metric'; field: string };

export function ReportBuilderPage() {
  const { api } = useAuth();
  const [datasets, setDatasets] = useState<any[]>([]);
  const [reports, setReports] = useState<any[]>([]);
  const [selectedDataset, setSelectedDataset] = useState('COMPETITION_STANDINGS');
  const [fieldSearch, setFieldSearch] = useState('');
  const [selectedDimensions, setSelectedDimensions] = useState<string[]>([]);
  const [selectedMetrics, setSelectedMetrics] = useState<string[]>([]);
  const [filters, setFilters] = useState<Array<{ field: string; op: string; value: string }>>([]);
  const [formula, setFormula] = useState('');
  const [name, setName] = useState('');
  const [chartType, setChartType] = useState('TABLE');
  const [execution, setExecution] = useState<any | null>(null);
  const [venueId, setVenueId] = useState('');
  const [forecast, setForecast] = useState<any | null>(null);
  const [clubIdsInput, setClubIdsInput] = useState('');
  const [clubComparison, setClubComparison] = useState<any | null>(null);
  const [anomalyLeagueId, setAnomalyLeagueId] = useState('');
  const [anomalies, setAnomalies] = useState<any[] | null>(null);
  const [error, setError] = useState<string | null>(null);

  const load = () => {
    (api as any).reportBuilder?.listDatasets().then(setDatasets).catch(() => {});
    (api as any).reportBuilder?.listReports().then(setReports).catch(() => {});
  };

  useEffect(() => {
    load();
  }, []);

  const currentDataset = useMemo(
    () => datasets.find((d) => d.id === selectedDataset) || { dimensions: [], metrics: [] },
    [datasets, selectedDataset]
  );

  const availableDimensions: string[] = (currentDataset.dimensions || []).filter((f: string) =>
    f.toLowerCase().includes(fieldSearch.toLowerCase())
  );
  const availableMetrics: string[] = (currentDataset.metrics || []).filter((f: string) =>
    f.toLowerCase().includes(fieldSearch.toLowerCase())
  );

  const onDragStart = (e: React.DragEvent, payload: DragPayload) => {
    e.dataTransfer.setData('application/json', JSON.stringify(payload));
  };

  const onDropZone = (e: React.DragEvent, target: 'dimension' | 'metric') => {
    e.preventDefault();
    try {
      const payload = JSON.parse(e.dataTransfer.getData('application/json')) as DragPayload;
      if (target === 'dimension' && payload.kind === 'dimension') {
        setSelectedDimensions((prev) => (prev.includes(payload.field) ? prev : [...prev, payload.field]));
      } else if (target === 'metric' && payload.kind === 'metric') {
        setSelectedMetrics((prev) => (prev.includes(payload.field) ? prev : [...prev, payload.field]));
      }
    } catch {
      // ignore invalid drag payload
    }
  };

  const moveItem = (list: string[], setList: React.Dispatch<React.SetStateAction<string[]>>, idx: number, dir: -1 | 1) => {
    const next = [...list];
    const targetIdx = idx + dir;
    if (targetIdx < 0 || targetIdx >= next.length) return;
    [next[idx], next[targetIdx]] = [next[targetIdx], next[idx]];
    setList(next);
  };

  const create = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    try {
      await (api as any).reportBuilder.createReport({
        name,
        datasetId: selectedDataset,
        dimensions: selectedDimensions,
        metrics: selectedMetrics,
        filters,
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
          Drag dimensions and metrics onto the canvas, configure filters, preview, and export.
        </p>
      </div>

      {error && <div style={{ padding: 10, background: '#fee2e2', color: '#991b1b', borderRadius: 6 }}>{error}</div>}

      {/* Three-Panel Drag-and-Drop Builder */}
      <div style={{ display: 'grid', gridTemplateColumns: '260px 1fr 280px', gap: 16, alignItems: 'start' }}>
        {/* LEFT PANEL: DATA FIELDS */}
        <div style={{ background: '#fff', padding: 14, borderRadius: 10, border: '1px solid #e5e7eb', display: 'grid', gap: 12 }}>
          <select value={selectedDataset} onChange={(e) => { setSelectedDataset(e.target.value); setSelectedDimensions([]); setSelectedMetrics([]); }} style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }}>
            {(datasets.length > 0 ? datasets : [{ id: 'COMPETITION_STANDINGS', name: 'Competition Standings' }, { id: 'ATHLETE_RANKINGS', name: 'Athlete Rankings' }, { id: 'MATCH_RESULTS', name: 'Verified Match Results' }]).map((d) => (
              <option key={d.id} value={d.id}>{d.name}</option>
            ))}
          </select>
          <input value={fieldSearch} onChange={(e) => setFieldSearch(e.target.value)} placeholder="Search fields..." style={{ padding: 6, borderRadius: 6, border: '1px solid #d1d5db', fontSize: 13 }} />

          <div>
            <div style={{ fontSize: 12, fontWeight: 700, color: '#475569', marginBottom: 6 }}>DIMENSIONS (Drag)</div>
            <div style={{ display: 'grid', gap: 6 }}>
              {availableDimensions.map((dim) => (
                <div key={dim} draggable onDragStart={(e) => onDragStart(e, { kind: 'dimension', field: dim })} style={{ padding: '6px 10px', background: '#f1f5f9', borderRadius: 6, fontSize: 13, cursor: 'grab' }}>
                  {dim}
                </div>
              ))}
            </div>
          </div>

          <div>
            <div style={{ fontSize: 12, fontWeight: 700, color: '#475569', marginBottom: 6 }}>METRICS (Drag)</div>
            <div style={{ display: 'grid', gap: 6 }}>
              {availableMetrics.map((met) => (
                <div key={met} draggable onDragStart={(e) => onDragStart(e, { kind: 'metric', field: met })} style={{ padding: '6px 10px', background: '#eff6ff', borderRadius: 6, fontSize: 13, cursor: 'grab' }}>
                  {met}
                </div>
              ))}
            </div>
          </div>
        </div>

        {/* CENTER PANEL: REPORT CANVAS */}
        <div style={{ background: '#fff', padding: 16, borderRadius: 10, border: '1px solid #e5e7eb', display: 'grid', gap: 14 }}>
          <div onDragOver={(e) => e.preventDefault()} onDrop={(e) => onDropZone(e, 'dimension')} style={{ minHeight: 68, padding: 12, borderRadius: 8, border: '2px dashed #cbd5e1', background: '#f8fafc' }}>
            <div style={{ fontSize: 12, fontWeight: 700, color: '#475569', marginBottom: 6 }}>DIMENSIONS / ROWS DROP ZONE</div>
            <div style={{ display: 'flex', flexWrap: 'wrap', gap: 6 }}>
              {selectedDimensions.length === 0 ? <span style={{ fontSize: 12, color: '#94a3b8' }}>Drop dimensions here</span> : selectedDimensions.map((d, i) => (
                <span key={d} style={{ display: 'inline-flex', alignItems: 'center', gap: 4, padding: '4px 8px', background: '#e2e8f0', borderRadius: 6, fontSize: 12 }}>
                  {d}
                  <button type="button" onClick={() => moveItem(selectedDimensions, setSelectedDimensions, i, -1)} style={{ border: 'none', background: 'none', cursor: 'pointer', padding: 0 }}><ArrowUp size={12} /></button>
                  <button type="button" onClick={() => moveItem(selectedDimensions, setSelectedDimensions, i, 1)} style={{ border: 'none', background: 'none', cursor: 'pointer', padding: 0 }}><ArrowDown size={12} /></button>
                  <button type="button" onClick={() => setSelectedDimensions((p) => p.filter((x) => x !== d))} style={{ border: 'none', background: 'none', cursor: 'pointer', padding: 0 }}><X size={12} /></button>
                </span>
              ))}
            </div>
          </div>

          <div onDragOver={(e) => e.preventDefault()} onDrop={(e) => onDropZone(e, 'metric')} style={{ minHeight: 68, padding: 12, borderRadius: 8, border: '2px dashed #93c5fd', background: '#eff6ff' }}>
            <div style={{ fontSize: 12, fontWeight: 700, color: '#1e40af', marginBottom: 6 }}>METRICS / VALUES DROP ZONE</div>
            <div style={{ display: 'flex', flexWrap: 'wrap', gap: 6 }}>
              {selectedMetrics.length === 0 ? <span style={{ fontSize: 12, color: '#60a5fa' }}>Drop metrics here</span> : selectedMetrics.map((m, i) => (
                <span key={m} style={{ display: 'inline-flex', alignItems: 'center', gap: 4, padding: '4px 8px', background: '#dbeafe', borderRadius: 6, fontSize: 12 }}>
                  {m}
                  <button type="button" onClick={() => moveItem(selectedMetrics, setSelectedMetrics, i, -1)} style={{ border: 'none', background: 'none', cursor: 'pointer', padding: 0 }}><ArrowUp size={12} /></button>
                  <button type="button" onClick={() => moveItem(selectedMetrics, setSelectedMetrics, i, 1)} style={{ border: 'none', background: 'none', cursor: 'pointer', padding: 0 }}><ArrowDown size={12} /></button>
                  <button type="button" onClick={() => setSelectedMetrics((p) => p.filter((x) => x !== m))} style={{ border: 'none', background: 'none', cursor: 'pointer', padding: 0 }}><X size={12} /></button>
                </span>
              ))}
            </div>
          </div>

          {execution && (
            <div style={{ padding: 12, borderRadius: 8, border: '1px solid #e5e7eb', overflowX: 'auto' }}>
              <h4 style={{ margin: '0 0 8px' }}>Preview ({execution.rowCount} rows)</h4>
              <pre style={{ fontSize: 12, margin: 0 }}>{JSON.stringify(execution.rows?.slice(0, 20), null, 2)}</pre>
            </div>
          )}
        </div>

        {/* RIGHT PANEL: CONFIGURATION */}
        <form onSubmit={create} style={{ background: '#fff', padding: 14, borderRadius: 10, border: '1px solid #e5e7eb', display: 'grid', gap: 10 }}>
          <input value={name} onChange={(e) => setName(e.target.value)} placeholder="Report name" required style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }} />
          <select value={chartType} onChange={(e) => setChartType(e.target.value)} style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }}>
            <option value="TABLE">TABLE</option>
            <option value="BAR">BAR</option>
            <option value="LINE">LINE</option>
            <option value="PIE">PIE</option>
            <option value="AREA">AREA</option>
            <option value="KPI">KPI</option>
          </select>
          <input value={formula} onChange={(e) => setFormula(e.target.value)} placeholder="Formula e.g. (won / played) * 100" style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }} />
          <button type="button" onClick={() => setFilters((p) => [...p, { field: availableDimensions[0] || 'id', op: 'EQUALS', value: '' }])} style={{ padding: '6px 10px', borderRadius: 6, border: '1px solid #d1d5db', background: '#f8fafc', cursor: 'pointer', fontSize: 12 }}>
            + Add Filter
          </button>
          <button type="button" onClick={() => (api as any).reportBuilder?.previewDataset(selectedDataset).then((rows: any[]) => setExecution({ rowCount: rows.length, rows })).catch((err: any) => setError(err?.message || 'Preview failed'))} style={{ padding: '8px 12px', borderRadius: 6, border: '1px solid #2563eb', background: '#fff', color: '#2563eb', fontWeight: 600, cursor: 'pointer' }}>
            Preview Dataset
          </button>
          <button type="submit" style={{ padding: '8px 14px', borderRadius: 6, border: 'none', background: '#2563eb', color: '#fff', fontWeight: 600, cursor: 'pointer', display: 'inline-flex', alignItems: 'center', justifyContent: 'center', gap: 6 }}>
            <Plus size={14} /> Save Report
          </button>
        </form>
      </div>

      {/* ATTENDANCE FORECAST, CLUB COMPARISON & ANOMALY DETECTION */}
      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(300px, 1fr))', gap: 14 }}>
        <div style={{ background: '#fff', padding: 14, borderRadius: 10, border: '1px solid #e5e7eb', display: 'grid', gap: 8 }}>
          <div style={{ fontWeight: 700 }}>Attendance Forecast</div>
          <div style={{ display: 'flex', gap: 6 }}>
            <input value={venueId} onChange={(e) => setVenueId(e.target.value)} placeholder="Venue ID (UUID)" style={{ padding: 6, borderRadius: 6, border: '1px solid #d1d5db', flex: 1 }} />
            <button type="button" onClick={() => (api as any).http.get(`/api/v1/analytics/attendance/forecast?venueId=${encodeURIComponent(venueId.trim())}`).then((r: any) => setForecast(r.data?.data || null)).catch((e: any) => setError(e?.response?.data?.message || 'Forecast failed'))} style={{ padding: '6px 12px', borderRadius: 6, border: 'none', background: '#2563eb', color: '#fff', cursor: 'pointer' }}>Forecast</button>
          </div>
          {forecast && (
            <div style={{ fontSize: 13 }}>
              {forecast.insufficientData ? (
                <span style={{ color: '#b45309' }}>Insufficient historical data ({forecast.sampleSize} matches)</span>
              ) : (
                <span>Predicted: <strong>{forecast.predictedAttendance}</strong> ({forecast.sampleSize} matches, {forecast.method})</span>
              )}
            </div>
          )}
        </div>

        <div style={{ background: '#fff', padding: 14, borderRadius: 10, border: '1px solid #e5e7eb', display: 'grid', gap: 8 }}>
          <div style={{ fontWeight: 700 }}>Club Performance Comparison</div>
          <div style={{ display: 'flex', gap: 6 }}>
            <input value={clubIdsInput} onChange={(e) => setClubIdsInput(e.target.value)} placeholder="Club IDs (comma-separated UUIDs)" style={{ padding: 6, borderRadius: 6, border: '1px solid #d1d5db', flex: 1 }} />
            <button type="button" onClick={() => (api as any).http.post('/api/v1/analytics/comparisons/clubs', clubIdsInput.split(',').map((s) => s.trim()).filter(Boolean)).then((r: any) => setClubComparison(r.data?.data || null)).catch((e: any) => setError(e?.response?.data?.message || 'Comparison failed'))} style={{ padding: '6px 12px', borderRadius: 6, border: 'none', background: '#0f172a', color: '#fff', cursor: 'pointer' }}>Compare</button>
          </div>
          {clubComparison?.clubs && clubComparison.clubs.map((c: any) => (
            <div key={c.club_id} style={{ fontSize: 13 }}>
              <strong>{c.club_name}</strong>: {c.played}P {c.won}W {c.drawn}D {c.lost}L — <strong>{c.points} pts</strong>
            </div>
          ))}
        </div>

        <div style={{ background: '#fff', padding: 14, borderRadius: 10, border: '1px solid #e5e7eb', display: 'grid', gap: 8 }}>
          <div style={{ fontWeight: 700 }}>Anomaly Detection</div>
          <div style={{ display: 'flex', gap: 6 }}>
            <input value={anomalyLeagueId} onChange={(e) => setAnomalyLeagueId(e.target.value)} placeholder="League ID (UUID)" style={{ padding: 6, borderRadius: 6, border: '1px solid #d1d5db', flex: 1 }} />
            <button type="button" onClick={() => (api as any).http.get(`/api/v1/analytics/anomalies?leagueId=${encodeURIComponent(anomalyLeagueId.trim())}`).then((r: any) => setAnomalies(r.data?.data || [])).catch((e: any) => setError(e?.response?.data?.message || 'Anomaly check failed'))} style={{ padding: '6px 12px', borderRadius: 6, border: 'none', background: '#dc2626', color: '#fff', cursor: 'pointer' }}>Scan</button>
          </div>
          {anomalies !== null && (anomalies.length === 0 ? <span style={{ fontSize: 13, color: '#16a34a' }}>No anomalies detected.</span> : anomalies.map((a, i) => (
            <div key={i} style={{ fontSize: 13, color: '#991b1b' }}><strong>[{a.severity}]</strong> {a.type}: {a.description}</div>
          )))}
        </div>
      </div>

      {/* SAVED REPORTS */}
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
    </div>
  );
}
