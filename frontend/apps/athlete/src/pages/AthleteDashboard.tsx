import React, { useCallback, useEffect, useState } from 'react';
import { Award, FileText, ShieldAlert, TrendingUp, UserCheck } from 'lucide-react';
import {
  ApiClientError,
  BarTrendChart,
  DataTable,
  GenericRecord,
  StatCard,
  StatusBadge,
  useAuth,
} from '@leaguenex/shared';

export function AthleteDashboard() {
  const { api } = useAuth();
  const [profile, setProfile] = useState<GenericRecord | null>(null);
  const [stats, setStats] = useState<GenericRecord[]>([]);
  const [contracts, setContracts] = useState<GenericRecord[]>([]);
  const [suspensions, setSuspensions] = useState<GenericRecord[]>([]);
  const [error, setError] = useState<string | null>(null);

  const load = useCallback(async () => {
    setError(null);
    try {
      const [p, s, c] = await Promise.all([
        api.athlete.getMyAthleteProfile(),
        api.athlete.getMyAthleteStatistics(),
        api.athlete.getMyAthleteContracts(),
      ]);
      setProfile(p);
      setStats(s || []);
      setContracts(c || []);
      if (p?.id) {
        const susp = await api.disciplineNotifyAnalytics.getAthleteActiveSuspensions(String(p.id));
        setSuspensions(susp || []);
      }
    } catch (err) {
      setError(err instanceof ApiClientError ? err.message : 'Unable to load linked athlete record');
    }
  }, [api]);

  useEffect(() => {
    void load();
  }, [load]);

  const activeContracts = contracts.filter((c) => c.contractStatus === 'ACTIVE').length;

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 18 }}>
      {error && <div className="lx-alert lx-alert-error">{error}</div>}

      <div className="lx-kpi-grid">
        <StatCard label="Profile Status" value={String(profile?.status || 'UNLINKED')} icon={<UserCheck size={18} />} tone="emerald" />
        <StatCard label="Stat Seasons" value={stats.length} icon={<TrendingUp size={18} />} tone="blue" />
        <StatCard label="Active Contracts" value={activeContracts} icon={<FileText size={18} />} tone="amber" />
        <StatCard label="Active Suspensions" value={suspensions.length} icon={<ShieldAlert size={18} />} tone="rose" />
        <StatCard label="Total Contracts" value={contracts.length} icon={<Award size={18} />} tone="cyan" />
      </div>

      <div className="lx-grid-2">
        <BarTrendChart
          title="Season Stat Entries"
          items={stats.slice(0, 6).map((s, idx) => ({
            label: String(s.statType || `Stat ${idx + 1}`),
            value: Number(s.statValue ?? 0),
            color: '#0891b2',
          }))}
        />

        <div className="lx-card">
          <h3 style={{ marginTop: 0 }}>My Contracts</h3>
          <DataTable
            rows={contracts}
            keyExtractor={(r, i) => `${r.id || i}`}
            columns={[
              { key: 'num', header: 'Contract #', render: (r) => <strong>{String(r.contractNumber || '')}</strong> },
              { key: 'dates', header: 'Term', render: (r) => `${String(r.startDate || '')} → ${String(r.endDate || 'Open')}` },
              { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.contractStatus)} /> },
            ]}
          />
        </div>
      </div>
    </div>
  );
}
