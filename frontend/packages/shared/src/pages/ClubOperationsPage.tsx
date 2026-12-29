import React, { useState } from 'react';
import { useAuth } from '../auth/AuthContext';
import { Building2, FileCheck2, Users } from 'lucide-react';

export function ClubOperationsPage({ mode = 'CLUB_ADMIN' }: { mode?: 'CLUB_ADMIN' | 'LEAGUE_ADMIN' }) {
  const { api } = useAuth();
  const [clubId, setClubId] = useState('');
  const [staff, setStaff] = useState<any[]>([]);
  const [docs, setDocs] = useState<any[]>([]);
  const [finance, setFinance] = useState<Record<string, any> | null>(null);
  const [fullName, setFullName] = useState('');
  const [designation, setDesignation] = useState('');
  const [docTitle, setDocTitle] = useState('');
  const [msg, setMsg] = useState<string | null>(null);

  const loadAll = async () => {
    if (!clubId) return;
    setMsg(null);
    try {
      const d = await (api as any).http.get(`/api/v1/clubs/${clubId.trim()}/operations/compliance-documents`);
      setDocs(d.data?.data || []);
      if (mode === 'CLUB_ADMIN') {
        const [s, f] = await Promise.all([
          (api as any).http.get(`/api/v1/clubs/${clubId.trim()}/operations/staff`),
          (api as any).http.get(`/api/v1/clubs/${clubId.trim()}/operations/financial-summary`),
        ]);
        setStaff(s.data?.data || []);
        setFinance(f.data?.data || null);
      }
    } catch (err: any) {
      setMsg(err?.response?.data?.message || err?.message || 'Failed to load club operations');
    }
  };

  const addStaff = async (e: React.FormEvent) => {
    e.preventDefault();
    setMsg(null);
    try {
      await (api as any).http.post(`/api/v1/clubs/${clubId.trim()}/operations/staff`, { fullName, designation });
      setFullName('');
      setDesignation('');
      setMsg('Staff member added.');
      loadAll();
    } catch (err: any) {
      setMsg(err?.response?.data?.message || err?.message || 'Failed to add staff');
    }
  };

  const submitDoc = async (e: React.FormEvent) => {
    e.preventDefault();
    setMsg(null);
    try {
      await (api as any).http.post(`/api/v1/clubs/${clubId.trim()}/operations/compliance-documents`, { documentTitle: docTitle });
      setDocTitle('');
      setMsg('Compliance document submitted.');
      loadAll();
    } catch (err: any) {
      setMsg(err?.response?.data?.message || err?.message || 'Failed to submit document');
    }
  };

  return (
    <div style={{ display: 'grid', gap: 16 }}>
      <h2 style={{ margin: 0, display: 'flex', alignItems: 'center', gap: 8 }}>
        <Building2 size={20} /> Club Operations & Compliance
      </h2>
      {msg && <div style={{ padding: 10, background: '#eff6ff', color: '#1e40af', borderRadius: 8 }}>{msg}</div>}

      <div style={{ display: 'flex', gap: 8, background: '#fff', padding: 14, borderRadius: 10, border: '1px solid #e5e7eb' }}>
        <input value={clubId} onChange={(e) => setClubId(e.target.value)} placeholder="Club ID (UUID)" style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db', minWidth: 260 }} />
        <button type="button" onClick={loadAll} style={{ padding: '8px 14px', borderRadius: 6, border: 'none', background: '#2563eb', color: '#fff', fontWeight: 600, cursor: 'pointer' }}>
          Load Club Data
        </button>
      </div>

      {finance && mode === 'CLUB_ADMIN' && (
        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(160px, 1fr))', gap: 10 }}>
          <div style={{ padding: 12, background: '#fff', borderRadius: 8, border: '1px solid #e5e7eb' }}>Income: <strong>{finance.total_income ?? 0}</strong></div>
          <div style={{ padding: 12, background: '#fff', borderRadius: 8, border: '1px solid #e5e7eb' }}>Expenses: <strong>{finance.total_expenses ?? 0}</strong></div>
          <div style={{ padding: 12, background: '#fff', borderRadius: 8, border: '1px solid #e5e7eb' }}>Ledger Entries: <strong>{finance.total_entries ?? 0}</strong></div>
        </div>
      )}

      {mode === 'CLUB_ADMIN' && (
        <>
          <form onSubmit={addStaff} style={{ display: 'flex', gap: 8, flexWrap: 'wrap', background: '#fff', padding: 14, borderRadius: 10, border: '1px solid #e5e7eb' }}>
            <input value={fullName} onChange={(e) => setFullName(e.target.value)} placeholder="Staff Full Name" required style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }} />
            <input value={designation} onChange={(e) => setDesignation(e.target.value)} placeholder="Designation" required style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }} />
            <button type="submit" style={{ padding: '8px 14px', borderRadius: 6, border: 'none', background: '#0f172a', color: '#fff', fontWeight: 600, cursor: 'pointer', display: 'inline-flex', alignItems: 'center', gap: 6 }}>
              <Users size={14} /> Add Staff
            </button>
          </form>

          <form onSubmit={submitDoc} style={{ display: 'flex', gap: 8, flexWrap: 'wrap', background: '#fff', padding: 14, borderRadius: 10, border: '1px solid #e5e7eb' }}>
            <input value={docTitle} onChange={(e) => setDocTitle(e.target.value)} placeholder="Compliance Document Title" required style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db', minWidth: 240 }} />
            <button type="submit" style={{ padding: '8px 14px', borderRadius: 6, border: '1px solid #2563eb', background: '#fff', color: '#2563eb', fontWeight: 600, cursor: 'pointer', display: 'inline-flex', alignItems: 'center', gap: 6 }}>
              <FileCheck2 size={14} /> Submit Document
            </button>
          </form>
        </>
      )}

      {staff.length > 0 && (
        <div style={{ background: '#fff', padding: 14, borderRadius: 10, border: '1px solid #e5e7eb' }}>
          <div style={{ fontWeight: 700, marginBottom: 8 }}>Staff Directory ({staff.length})</div>
          {staff.map((s) => (
            <div key={s.id} style={{ padding: '4px 0', borderBottom: '1px solid #f1f5f9', fontSize: 13 }}>
              <strong>{s.full_name}</strong> — {s.designation} ({s.department})
            </div>
          ))}
        </div>
      )}

      {docs.length > 0 && (
        <div style={{ background: '#fff', padding: 14, borderRadius: 10, border: '1px solid #e5e7eb' }}>
          <div style={{ fontWeight: 700, marginBottom: 8 }}>Compliance Documents ({docs.length})</div>
          {docs.map((d) => (
            <div key={d.id} style={{ display: 'flex', justifyContent: 'space-between', padding: '6px 0', borderBottom: '1px solid #f1f5f9', fontSize: 13 }}>
              <span><strong>{d.document_title}</strong> ({d.category}) — <strong>{d.verification_status}</strong></span>
              {mode === 'LEAGUE_ADMIN' && d.verification_status === 'PENDING' && (
                <div style={{ display: 'flex', gap: 6 }}>
                  <button onClick={() => (api as any).http.patch(`/api/v1/clubs/${clubId}/operations/compliance-documents/${d.id}/review`, { status: 'VERIFIED' }).then(loadAll)} style={{ cursor: 'pointer' }}>Verify</button>
                  <button onClick={() => (api as any).http.patch(`/api/v1/clubs/${clubId}/operations/compliance-documents/${d.id}/review`, { status: 'REJECTED' }).then(loadAll)} style={{ cursor: 'pointer' }}>Reject</button>
                </div>
              )}
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
