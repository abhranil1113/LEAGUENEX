import React, { useCallback, useEffect, useState } from 'react';
import { AlertTriangle, CheckCircle, ClipboardList, Radio, ShieldAlert } from 'lucide-react';
import {
  ApiClientError,
  BarTrendChart,
  DataTable,
  DonutDistributionChart,
  GenericRecord,
  StatCard,
  StatusBadge,
  useAuth,
} from '@leaguenex/shared';

export function RefereeDashboard() {
  const { api } = useAuth();
  const [cases, setCases] = useState<GenericRecord[]>([]);
  const [matches, setMatches] = useState<GenericRecord[]>([]);
  const [error, setError] = useState<string | null>(null);

  const load = useCallback(async () => {
    setError(null);
    try {
      const [c, m] = await Promise.all([
        api.disciplineNotifyAnalytics.listDisciplinaryCases({ page: 0, size: 10 }),
        api.matchStandings.listMatches({ page: 0, size: 10 }),
      ]);
      setCases(c.content || []);
      setMatches(m.content || []);
    } catch (err) {
      setError(err instanceof ApiClientError ? err.message : 'Unable to load official dashboard');
    }
  }, [api]);

  useEffect(() => {
    void load();
  }, [load]);

  const openCases = cases.filter((c) => c.status === 'OPEN' || c.status === 'UNDER_INVESTIGATION').length;
  const decidedCases = cases.filter((c) => c.status === 'DECIDED' || c.status === 'CLOSED').length;
  const liveMatches = matches.filter((m) => m.status === 'IN_PROGRESS' || m.status === 'HALFTIME').length;

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 18 }}>
      {error && <div className="lx-alert lx-alert-error">{error}</div>}

      <div className="lx-kpi-grid">
        <StatCard label="Live Matches" value={liveMatches} icon={<Radio size={18} />} tone="emerald" />
        <StatCard label="Total Matches" value={matches.length} icon={<ClipboardList size={18} />} tone="blue" />
        <StatCard label="Open Discipline Cases" value={openCases} icon={<AlertTriangle size={18} />} tone="rose" />
        <StatCard label="Decided Cases" value={decidedCases} icon={<CheckCircle size={18} />} tone="amber" />
        <StatCard label="Total Cases Reviewed" value={cases.length} icon={<ShieldAlert size={18} />} tone="violet" />
      </div>

      <div className="lx-grid-2">
        <BarTrendChart
          title="Officiating & Disciplinary Workload"
          items={[
            { label: 'Live', value: liveMatches, color: '#16a34a' },
            { label: 'Matches', value: matches.length, color: '#2563eb' },
            { label: 'Open Cases', value: openCases, color: '#ef4444' },
            { label: 'Decided', value: decidedCases, color: '#d97706' },
          ]}
        />
        <DonutDistributionChart
          title="Case Resolution Split"
          segments={[
            { label: 'Open / Investigating', value: openCases, color: '#ef4444' },
            { label: 'Decided / Closed', value: decidedCases, color: '#16a34a' },
          ]}
        />
      </div>

      <div className="lx-card">
        <h3 style={{ marginTop: 0 }}>Recent Disciplinary Cases</h3>
        <DataTable
          rows={cases}
          keyExtractor={(r) => String(r.id)}
          columns={[
            { key: 'title', header: 'Case', render: (r) => <strong>{String(r.title || r.caseNumber || r.id)}</strong> },
            { key: 'subj', header: 'Subject', render: (r) => String(r.subjectType || '') },
            { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.status)} /> },
          ]}
        />
      </div>
    </div>
  );
}
