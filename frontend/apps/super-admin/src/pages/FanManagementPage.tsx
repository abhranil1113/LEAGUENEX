import React, { useEffect, useState } from 'react';
import { useAuth } from '@leaguenex/shared';
import { Download, RefreshCw, ShieldAlert, Users } from 'lucide-react';

export function FanManagementPage() {
  const { api } = useAuth();
  const [stats, setStats] = useState<Record<string, any> | null>(null);
  const [fans, setFans] = useState<any[]>([]);
  const [search, setSearch] = useState('');
  const [status, setStatus] = useState('');
  const [selected, setSelected] = useState<Record<string, any> | null>(null);
  const [auditLogs, setAuditLogs] = useState<any[]>([]);
  const [msg, setMsg] = useState<string | null>(null);

  const load = () => {
    api.fanPortal.adminGetFanStats().then(setStats).catch(() => {});
    api.fanPortal.adminListFans({ search: search || undefined, status: status || undefined, size: 50 })
      .then((r: any) => setFans((r.content as any[]) || []))
      .catch(() => setFans([]));
    api.fanPortal.adminListFanAuditLogs(30).then(setAuditLogs).catch(() => {});
  };

  useEffect(() => { load(); }, [status]);

  const openDetail = (userId: string) => {
    api.fanPortal.adminGetFanDetail(userId).then(setSelected).catch(() => {});
  };

  const updateStatus = async (userId: string, nextStatus: 'ACTIVE' | 'SUSPENDED' | 'DEACTIVATED') => {
    setMsg(null);
    await api.fanPortal.adminUpdateFanStatus(userId, { status: nextStatus, reason: `Updated via Super Admin` });
    setMsg(`Fan status updated to ${nextStatus}`);
    load();
    if (selected?.profile?.user_id === userId) openDetail(userId);
  };

  const exportCsv = async () => {
    const rows = await api.fanPortal.adminExportFansReport();
    const blob = new Blob([JSON.stringify(rows, null, 2)], { type: 'application/json' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = 'fans-report.json';
    a.click();
    URL.revokeObjectURL(url);
  };

  return (
    <div style={{ display: 'grid', gap: 20 }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
        <div>
          <h2 style={{ margin: 0, display: 'flex', alignItems: 'center', gap: 8 }}><Users size={20} /> Global Fan Management</h2>
          <p style={{ margin: '4px 0 0', color: '#6b7280' }}>Manage all registered fans, follows, voting history, account status, and audit logs.</p>
        </div>
        <div style={{ display: 'flex', gap: 8 }}>
          <button onClick={load} style={{ padding: '8px 12px', borderRadius: 6, border: '1px solid #d1d5db', background: '#fff', cursor: 'pointer', display: 'inline-flex', alignItems: 'center', gap: 6 }}>
            <RefreshCw size={14} /> Refresh
          </button>
          <button onClick={exportCsv} style={{ padding: '8px 12px', borderRadius: 6, border: 'none', background: '#f59e0b', color: '#fff', fontWeight: 600, cursor: 'pointer', display: 'inline-flex', alignItems: 'center', gap: 6 }}>
            <Download size={14} /> Export Report
          </button>
        </div>
      </div>

      {msg && <div style={{ padding: 10, background: '#ecfdf5', color: '#065f46', borderRadius: 8 }}>{msg}</div>}

      {stats && (
        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(150px, 1fr))', gap: 12 }}>
          <div style={{ padding: 14, background: '#fff', borderRadius: 8, border: '1px solid #e5e7eb' }}><div style={{ fontSize: 12, color: '#6b7280' }}>Total Fans</div><div style={{ fontSize: 22, fontWeight: 700 }}>{stats.total_fans ?? 0}</div></div>
          <div style={{ padding: 14, background: '#fff', borderRadius: 8, border: '1px solid #e5e7eb' }}><div style={{ fontSize: 12, color: '#6b7280' }}>Active</div><div style={{ fontSize: 22, fontWeight: 700 }}>{stats.active_fans ?? 0}</div></div>
          <div style={{ padding: 14, background: '#fff', borderRadius: 8, border: '1px solid #e5e7eb' }}><div style={{ fontSize: 12, color: '#6b7280' }}>Suspended</div><div style={{ fontSize: 22, fontWeight: 700 }}>{stats.suspended_fans ?? 0}</div></div>
          <div style={{ padding: 14, background: '#fff', borderRadius: 8, border: '1px solid #e5e7eb' }}><div style={{ fontSize: 12, color: '#6b7280' }}>Verified</div><div style={{ fontSize: 22, fontWeight: 700 }}>{stats.verified_fans ?? 0}</div></div>
          <div style={{ padding: 14, background: '#fff', borderRadius: 8, border: '1px solid #e5e7eb' }}><div style={{ fontSize: 12, color: '#6b7280' }}>Follows</div><div style={{ fontSize: 22, fontWeight: 700 }}>{stats.total_follows ?? 0}</div></div>
          <div style={{ padding: 14, background: '#fff', borderRadius: 8, border: '1px solid #e5e7eb' }}><div style={{ fontSize: 12, color: '#6b7280' }}>Poll Votes</div><div style={{ fontSize: 22, fontWeight: 700 }}>{stats.total_poll_votes ?? 0}</div></div>
        </div>
      )}

      <div style={{ display: 'flex', gap: 10 }}>
        <input placeholder="Search name, email, display name..." value={search} onChange={(e) => setSearch(e.target.value)} style={{ flex: 1, padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }} />
        <select value={status} onChange={(e) => setStatus(e.target.value)} style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }}>
          <option value="">All Statuses</option>
          <option value="ACTIVE">ACTIVE</option>
          <option value="SUSPENDED">SUSPENDED</option>
          <option value="INACTIVE">INACTIVE</option>
        </select>
        <button onClick={load} style={{ padding: '8px 14px', borderRadius: 6, border: 'none', background: '#111827', color: '#fff', cursor: 'pointer' }}>Search</button>
      </div>

      <div style={{ background: '#fff', borderRadius: 10, border: '1px solid #e5e7eb', overflowX: 'auto' }}>
        <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: 13 }}>
          <thead>
            <tr style={{ background: '#f9fafb', textAlign: 'left', borderBottom: '1px solid #e5e7eb' }}>
              <th style={{ padding: 10 }}>Name</th>
              <th style={{ padding: 10 }}>Email</th>
              <th style={{ padding: 10 }}>Display Name</th>
              <th style={{ padding: 10 }}>Status</th>
              <th style={{ padding: 10 }}>Verified</th>
              <th style={{ padding: 10 }}>Actions</th>
            </tr>
          </thead>
          <tbody>
            {fans.map((f) => (
              <tr key={f.user_id} style={{ borderBottom: '1px solid #f3f4f6' }}>
                <td style={{ padding: 10 }}>{f.first_name} {f.last_name}</td>
                <td style={{ padding: 10 }}>{f.email}</td>
                <td style={{ padding: 10 }}>{f.display_name}</td>
                <td style={{ padding: 10 }}>{f.account_status}</td>
                <td style={{ padding: 10 }}>{f.email_verified ? 'Yes' : 'No'}</td>
                <td style={{ padding: 10, display: 'flex', gap: 6 }}>
                  <button onClick={() => openDetail(f.user_id)} style={{ padding: '4px 8px', borderRadius: 4, border: '1px solid #d1d5db', background: '#fff', cursor: 'pointer' }}>Inspect</button>
                  {f.account_status !== 'ACTIVE' && (
                    <button onClick={() => updateStatus(f.user_id, 'ACTIVE')} style={{ padding: '4px 8px', borderRadius: 4, border: 'none', background: '#10b981', color: '#fff', cursor: 'pointer' }}>Activate</button>
                  )}
                  {f.account_status === 'ACTIVE' && (
                    <button onClick={() => updateStatus(f.user_id, 'SUSPENDED')} style={{ padding: '4px 8px', borderRadius: 4, border: 'none', background: '#ef4444', color: '#fff', cursor: 'pointer' }}>Suspend</button>
                  )}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      {selected && (
        <div style={{ padding: 16, background: '#f9fafb', borderRadius: 10, border: '1px solid #d1d5db' }}>
          <div style={{ display: 'flex', justifyContent: 'space-between' }}>
            <h3 style={{ marginTop: 0 }}>Fan Detail & Voting History</h3>
            <button onClick={() => setSelected(null)} style={{ border: 'none', background: 'transparent', cursor: 'pointer', fontWeight: 600 }}>Close</button>
          </div>
          <pre style={{ fontSize: 12, overflowX: 'auto' }}>{JSON.stringify(selected, null, 2)}</pre>
        </div>
      )}

      <div style={{ padding: 16, background: '#fff', borderRadius: 10, border: '1px solid #e5e7eb' }}>
        <h3 style={{ marginTop: 0, display: 'flex', alignItems: 'center', gap: 6 }}><ShieldAlert size={18} /> Fan Audit Logs</h3>
        {auditLogs.length === 0 ? <p style={{ color: '#6b7280' }}>No fan audit logs yet.</p> : (
          <pre style={{ fontSize: 12, overflowX: 'auto' }}>{JSON.stringify(auditLogs, null, 2)}</pre>
        )}
      </div>
    </div>
  );
}
