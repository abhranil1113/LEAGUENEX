import React, { useCallback, useEffect, useState } from 'react';
import { Calendar, CheckCircle2, ClipboardCheck, ShieldAlert } from 'lucide-react';
import {
  BarTrendChart,
  DonutDistributionChart,
  EnterpriseKpiCard,
  EnterprisePageHeader,
  EnterprisePanel,
  GenericRecord,
  useAuth,
} from '@leaguenex/shared';

export function RefereeDashboard() {
  const { user, api } = useAuth();
  const [matches, setMatches] = useState<GenericRecord[]>([]);
  const [cases, setCases] = useState<GenericRecord[]>([]);
  const [availability, setAvailability] = useState<GenericRecord[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const [m, c, a] = await Promise.all([
        api.fanPortal.listPublicMatches({ page: 0, size: 15 }).then((res: any) => ({ content: res.content || [] })),
        api.fanPortal.listPublicAnnouncements({ page: 0, size: 15 }).then((res: any) => ({ content: res.content || [] })),
        api.ops11.myRefereeAvailability().catch(() => []),
      ]);
      setMatches(m.content || []);
      setCases(c.content || []);
      setAvailability(a || []);
    } catch (e: any) {
      setError(e?.message || 'Failed to load referee dashboard');
    } finally {
      setLoading(false);
    }
  }, [api]);

  useEffect(() => { load(); }, [load]);

  const completed = matches.filter((m) => String(m.status || '').toUpperCase() === 'COMPLETED');
  const upcoming = matches.filter((m) => String(m.status || '').toUpperCase() !== 'COMPLETED');

  return (
    <div style={{ display: 'grid', gap: 20 }}>
      <EnterprisePageHeader
        eyebrow="REFEREE PORTAL"
        title="Officiating Operations Overview"
        subtitle={`Welcome back${user?.email ? `, ${user.email}` : ''}`}
      />

      {error && <div style={{ padding: 12, background: '#fef2f2', color: '#991b1b', borderRadius: 8 }}>{error}</div>}
      {loading && <div style={{ color: '#64748b', fontSize: 13 }}>Loading officiating schedule...</div>}

      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))', gap: 16 }}>
        <EnterpriseKpiCard label="Assigned Matches" value={matches.length} hint="Total assignments" icon={<ClipboardCheck size={18} />} tone="blue" />
        <EnterpriseKpiCard label="Upcoming Matches" value={upcoming.length} hint="Scheduled officiating" icon={<Calendar size={18} />} tone="indigo" />
        <EnterpriseKpiCard label="Completed Matches" value={completed.length} hint="Reports & results" icon={<CheckCircle2 size={18} />} tone="emerald" />
        <EnterpriseKpiCard label="Disciplinary Cases" value={cases.length} hint={`${availability.length} availability slots`} icon={<ShieldAlert size={18} />} tone="rose" />
      </div>

      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(320px, 1fr))', gap: 16 }}>
        <EnterprisePanel title="Officiating Workload">
          <BarTrendChart
            title="Summary"
            items={[
              { label: 'Upcoming', value: upcoming.length },
              { label: 'Completed', value: completed.length },
              { label: 'Cases', value: cases.length },
              { label: 'Slots', value: availability.length },
            ]}
          />
        </EnterprisePanel>

        <EnterprisePanel title="Match Status Distribution">
          <DonutDistributionChart
            title="Matches"
            segments={[
              { label: 'Upcoming', value: upcoming.length, color: '#2563eb' },
              { label: 'Completed', value: completed.length, color: '#059669' },
            ]}
          />
        </EnterprisePanel>
      </div>

      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(320px, 1fr))', gap: 16 }}>
        <EnterprisePanel title="Upcoming Officiating Schedule">
          {upcoming.length === 0 ? <p style={{ color: '#64748b', fontSize: 13 }}>No upcoming matches.</p> : upcoming.slice(0, 6).map((m, i) => (
            <div key={String(m.id || i)} style={{ padding: '8px 0', borderBottom: '1px solid #f1f5f9', display: 'flex', justifyContent: 'space-between', fontSize: 13 }}>
              <span>{String(m.homeTeamName || 'Home')} vs {String(m.awayTeamName || 'Away')}</span>
              <strong style={{ color: '#2563eb' }}>{String(m.status || 'SCHEDULED')}</strong>
            </div>
          ))}
        </EnterprisePanel>

        <EnterprisePanel title="Open Disciplinary Cases">
          {cases.length === 0 ? <p style={{ color: '#64748b', fontSize: 13 }}>No open cases.</p> : cases.slice(0, 6).map((c, i) => (
            <div key={String(c.id || i)} style={{ padding: '8px 0', borderBottom: '1px solid #f1f5f9', display: 'flex', justifyContent: 'space-between', fontSize: 13 }}>
              <span>{String(c.caseType || c.reason || 'Case')}</span>
              <span style={{ color: '#e11d48' }}>{String(c.status || 'OPEN')}</span>
            </div>
          ))}
        </EnterprisePanel>
      </div>
    </div>
  );
}
