import React, { useCallback, useEffect, useState } from 'react';
import { ArrowLeftRight, FileText, Shield, UserCheck, Users } from 'lucide-react';
import {
  ApiClientError,
  BarTrendChart,
  DonutDistributionChart,
  StatCard,
  useAuth,
} from '@leaguenex/shared';

export function ClubAdminDashboard() {
  const { api } = useAuth();
  const [clubs, setClubs] = useState(0);
  const [athletes, setAthletes] = useState(0);
  const [regs, setRegs] = useState(0);
  const [contracts, setContracts] = useState(0);
  const [transfers, setTransfers] = useState(0);
  const [error, setError] = useState<string | null>(null);

  const load = useCallback(async () => {
    setError(null);
    try {
      const [c, a, r, ct, tr] = await Promise.all([
        api.clubTeam.listClubs({ page: 0, size: 1 }),
        api.athlete.listAthletes({ page: 0, size: 1 }),
        api.regContractTransfer.listRegistrations({ page: 0, size: 1 }),
        api.regContractTransfer.listContracts({ page: 0, size: 1 }),
        api.regContractTransfer.listTransfers({ page: 0, size: 1 }),
      ]);
      setClubs(c.totalElements ?? 0);
      setAthletes(a.totalElements ?? 0);
      setRegs(r.totalElements ?? 0);
      setContracts(ct.totalElements ?? 0);
      setTransfers(tr.totalElements ?? 0);
    } catch (err) {
      setError(err instanceof ApiClientError ? err.message : 'Unable to load club metrics');
    }
  }, [api]);

  useEffect(() => {
    void load();
  }, [load]);

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 18 }}>
      {error && <div className="lx-alert lx-alert-error">{error}</div>}

      <div className="lx-kpi-grid">
        <StatCard label="Managed Clubs" value={clubs} icon={<Shield size={18} />} tone="emerald" />
        <StatCard label="Club Athletes" value={athletes} icon={<Users size={18} />} tone="blue" />
        <StatCard label="Registrations" value={regs} icon={<UserCheck size={18} />} tone="amber" />
        <StatCard label="Player Contracts" value={contracts} icon={<FileText size={18} />} tone="cyan" />
        <StatCard label="Player Transfers" value={transfers} icon={<ArrowLeftRight size={18} />} tone="orange" />
      </div>

      <div className="lx-grid-2">
        <BarTrendChart
          title="Club Roster & Deal Pipeline"
          items={[
            { label: 'Clubs', value: clubs, color: '#16a34a' },
            { label: 'Athletes', value: athletes, color: '#2563eb' },
            { label: 'Regs', value: regs, color: '#d97706' },
            { label: 'Contracts', value: contracts, color: '#0891b2' },
            { label: 'Transfers', value: transfers, color: '#ea580c' },
          ]}
        />
        <DonutDistributionChart
          title="Squad Operations Mix"
          segments={[
            { label: 'Athletes', value: athletes, color: '#2563eb' },
            { label: 'Registrations', value: regs, color: '#f59e0b' },
            { label: 'Contracts', value: contracts, color: '#0891b2' },
            { label: 'Transfers', value: transfers, color: '#ea580c' },
          ]}
        />
      </div>
    </div>
  );
}
