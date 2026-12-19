import React, { useCallback, useEffect, useState } from 'react';
import { Award, FileText, Shield, Users } from 'lucide-react';
import {
  BarTrendChart,
  DonutDistributionChart,
  EnterpriseKpiCard,
  EnterprisePageHeader,
  EnterprisePanel,
  GenericRecord,
  useAuth,
} from '@leaguenex/shared';

export function ClubAdminDashboard() {
  const { user, api } = useAuth();
  const [clubs, setClubs] = useState<GenericRecord[]>([]);
  const [teams, setTeams] = useState<GenericRecord[]>([]);
  const [athletes, setAthletes] = useState<GenericRecord[]>([]);
  const [contracts, setContracts] = useState<GenericRecord[]>([]);
  const [registrations, setRegistrations] = useState<GenericRecord[]>([]);
  const [fixtures, setFixtures] = useState<GenericRecord[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const [c, a, ct, r, f] = await Promise.all([
        api.clubTeam.listClubs({ page: 0, size: 10 }),
        api.athlete.listAthletes({ page: 0, size: 20 }),
        api.regContractTransfer.listContracts({ page: 0, size: 20 }),
        api.regContractTransfer.listRegistrations({ page: 0, size: 20 }),
        api.compVenueFixture.listFixtures({ page: 0, size: 10 }),
      ]);
      const clubList = c.content || [];
      setClubs(clubList);
      if (clubList[0]?.id) {
        const t = await api.clubTeam.listClubTeams(String(clubList[0].id), { page: 0, size: 20 });
        setTeams(t.content || []);
      } else {
        setTeams([]);
      }
      setAthletes(a.content || []);
      setContracts(ct.content || []);
      setRegistrations(r.content || []);
      setFixtures(f.content || []);
    } catch (e: any) {
      setError(e?.message || 'Failed to load club dashboard');
    } finally {
      setLoading(false);
    }
  }, [api]);

  useEffect(() => { load(); }, [load]);

  const pendingRegs = registrations.filter((r) => String(r.status || '').toUpperCase() === 'PENDING');
  const activeContracts = contracts.filter((c) => String(c.status || '').toUpperCase() === 'ACTIVE');

  return (
    <div style={{ display: 'grid', gap: 20 }}>
      <EnterprisePageHeader
        eyebrow="CLUB ADMIN"
        title="Club Operations Overview"
        subtitle={`Welcome back${user?.email ? `, ${user.email}` : ''} • ${clubs[0]?.name || 'Managed Club'}`}
      />

      {error && <div style={{ padding: 12, background: '#fef2f2', color: '#991b1b', borderRadius: 8 }}>{error}</div>}
      {loading && <div style={{ color: '#64748b', fontSize: 13 }}>Loading club metrics...</div>}

      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))', gap: 16 }}>
        <EnterpriseKpiCard label="Managed Teams" value={teams.length} hint="Active club squads" icon={<Shield size={18} />} tone="blue" />
        <EnterpriseKpiCard label="Registered Athletes" value={athletes.length} hint="Club roster" icon={<Users size={18} />} tone="indigo" />
        <EnterpriseKpiCard label="Active Contracts" value={activeContracts.length} hint={`${contracts.length} total contracts`} icon={<FileText size={18} />} tone="emerald" />
        <EnterpriseKpiCard label="Pending Registrations" value={pendingRegs.length} hint="Awaiting review" icon={<Award size={18} />} tone="amber" />
      </div>

      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(320px, 1fr))', gap: 16 }}>
        <EnterprisePanel title="Squad & Contract Overview">
          <BarTrendChart
            title="Club Counts"
            items={[
              { label: 'Teams', value: teams.length },
              { label: 'Athletes', value: athletes.length },
              { label: 'Contracts', value: activeContracts.length },
              { label: 'Pending', value: pendingRegs.length },
            ]}
          />
        </EnterprisePanel>

        <EnterprisePanel title="Registration Breakdown">
          <DonutDistributionChart
            title="Registrations"
            segments={[
              { label: 'Pending', value: pendingRegs.length, color: '#f59e0b' },
              { label: 'Processed', value: Math.max(0, registrations.length - pendingRegs.length), color: '#2563eb' },
            ]}
          />
        </EnterprisePanel>
      </div>

      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(320px, 1fr))', gap: 16 }}>
        <EnterprisePanel title={`Pending Registrations (${pendingRegs.length})`}>
          {pendingRegs.length === 0 ? <p style={{ color: '#64748b', fontSize: 13 }}>No pending registrations.</p> : pendingRegs.slice(0, 6).map((r, i) => (
            <div key={String(r.id || i)} style={{ padding: '8px 0', borderBottom: '1px solid #f1f5f9', display: 'flex', justifyContent: 'space-between', fontSize: 13 }}>
              <span>{String(r.athleteName || r.athleteId || 'Athlete')}</span>
              <strong style={{ color: '#d97706' }}>{String(r.status || 'PENDING')}</strong>
            </div>
          ))}
        </EnterprisePanel>

        <EnterprisePanel title="Upcoming Team Fixtures">
          {fixtures.length === 0 ? <p style={{ color: '#64748b', fontSize: 13 }}>No upcoming fixtures.</p> : fixtures.slice(0, 6).map((f, i) => (
            <div key={String(f.id || i)} style={{ padding: '8px 0', borderBottom: '1px solid #f1f5f9', display: 'flex', justifyContent: 'space-between', fontSize: 13 }}>
              <span>{String(f.homeTeamName || 'Home')} vs {String(f.awayTeamName || 'Away')}</span>
              <span style={{ color: '#64748b' }}>{String(f.status || 'SCHEDULED')}</span>
            </div>
          ))}
        </EnterprisePanel>
      </div>
    </div>
  );
}
