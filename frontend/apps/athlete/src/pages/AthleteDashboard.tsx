import React, { useCallback, useEffect, useState } from 'react';
import { Award, Bell, FileText, Trophy } from 'lucide-react';
import {
  BarTrendChart,
  DonutDistributionChart,
  EnterpriseKpiCard,
  EnterprisePageHeader,
  EnterprisePanel,
  GenericRecord,
  useAuth,
} from '@leaguenex/shared';

export function AthleteDashboard() {
  const { user, api } = useAuth();
  const [matches, setMatches] = useState<GenericRecord[]>([]);
  const [notifications, setNotifications] = useState<GenericRecord[]>([]);
  const [rankings, setRankings] = useState<GenericRecord[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const [m, n, r] = await Promise.all([
        api.fanPortal.listPublicMatches({ page: 0, size: 10 }).then((res: any) => ({ content: res.content || [] })),
        api.fanPortal.listPublicAnnouncements({ page: 0, size: 10 }).then((res: any) => ({ content: res.content || [] })),
        api.fanPortal.listPublicCompetitions({ page: 0, size: 10 }).then((res: any) => ({ content: res.content || [] })),
      ]);
      setMatches(m.content || []);
      setNotifications(n.content || []);
      setRankings(r.content || []);
    } catch (e: any) {
      setError(e?.message || 'Failed to load athlete dashboard');
    } finally {
      setLoading(false);
    }
  }, [api]);

  useEffect(() => { load(); }, [load]);

  return (
    <div style={{ display: 'grid', gap: 20 }}>
      <EnterprisePageHeader
        eyebrow="ATHLETE PORTAL"
        title="Athlete Performance Overview"
        subtitle={`Welcome back${user?.email ? `, ${user.email}` : ''}`}
      />

      {error && <div style={{ padding: 12, background: '#fef2f2', color: '#991b1b', borderRadius: 8 }}>{error}</div>}
      {loading && <div style={{ color: '#64748b', fontSize: 13 }}>Loading personal metrics...</div>}

      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))', gap: 16 }}>
        <EnterpriseKpiCard label="Matches" value={matches.length} hint="Recent & upcoming" icon={<Trophy size={18} />} tone="blue" />
        <EnterpriseKpiCard label="Leaderboard Entries" value={rankings.length} hint="Competition rankings" icon={<Award size={18} />} tone="indigo" />
        <EnterpriseKpiCard label="Notifications" value={notifications.length} hint="Personal alerts" icon={<Bell size={18} />} tone="amber" />
        <EnterpriseKpiCard label="Account Status" value={user ? 'ACTIVE' : 'GUEST'} hint="Verified athlete" icon={<FileText size={18} />} tone="emerald" />
      </div>

      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(320px, 1fr))', gap: 16 }}>
        <EnterprisePanel title="Activity Overview">
          <BarTrendChart
            title="Summary"
            items={[
              { label: 'Matches', value: matches.length },
              { label: 'Rankings', value: rankings.length },
              { label: 'Alerts', value: notifications.length },
            ]}
          />
        </EnterprisePanel>

        <EnterprisePanel title="Notification Status">
          <DonutDistributionChart
            title="Alerts"
            segments={[
              { label: 'Unread', value: notifications.filter((x) => !x.isRead).length, color: '#2563eb' },
              { label: 'Read', value: notifications.filter((x) => Boolean(x.isRead)).length, color: '#94a3b8' },
            ]}
          />
        </EnterprisePanel>
      </div>

      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(320px, 1fr))', gap: 16 }}>
        <EnterprisePanel title="Recent Matches">
          {matches.length === 0 ? <p style={{ color: '#64748b', fontSize: 13 }}>No matches found.</p> : matches.slice(0, 6).map((m, i) => (
            <div key={String(m.id || i)} style={{ padding: '8px 0', borderBottom: '1px solid #f1f5f9', display: 'flex', justifyContent: 'space-between', fontSize: 13 }}>
              <span>{String(m.homeTeamName || 'Home')} vs {String(m.awayTeamName || 'Away')}</span>
              <strong style={{ color: '#2563eb' }}>{String(m.status || '')}</strong>
            </div>
          ))}
        </EnterprisePanel>

        <EnterprisePanel title="Personal Notifications">
          {notifications.length === 0 ? <p style={{ color: '#64748b', fontSize: 13 }}>No notifications.</p> : notifications.slice(0, 6).map((n, i) => (
            <div key={String(n.id || i)} style={{ padding: '8px 0', borderBottom: '1px solid #f1f5f9', fontSize: 13 }}>
              <strong>{String(n.title || 'Update')}</strong>
            </div>
          ))}
        </EnterprisePanel>
      </div>
    </div>
  );
}
