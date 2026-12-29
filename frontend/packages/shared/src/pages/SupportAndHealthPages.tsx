import React, { useEffect, useState } from 'react';
import { useAuth } from '../auth/AuthContext';
import { LifeBuoy, Send } from 'lucide-react';

export function SupportPortalPage({ portalName }: { portalName: string }) {
  const { api } = useAuth();
  const [tickets, setTickets] = useState<any[]>([]);
  const [subject, setSubject] = useState('');
  const [description, setDescription] = useState('');
  const [category, setCategory] = useState('APPLICATION_ERROR');
  const [priority, setPriority] = useState('NORMAL');
  const [file, setFile] = useState<File | null>(null);
  const [msg, setMsg] = useState<string | null>(null);

  const load = () => {
    api.support.myTickets().then((res) => setTickets(res.content)).catch(() => setTickets([]));
  };

  useEffect(() => { load(); }, []);

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    const fd = new FormData();
    fd.append('subject', subject);
    fd.append('description', description);
    fd.append('category', category);
    fd.append('priority', priority);
    fd.append('portalName', portalName);
    fd.append('pageUrl', window.location.pathname);
    fd.append('browserInfo', navigator.userAgent);
    if (file) fd.append('file', file);
    const res = await api.support.submitTicket(fd);
    setSubject(''); setDescription(''); setFile(null);
    setMsg(`Ticket ${res.ticketCode} submitted!`);
    load();
  };

  return (
    <div style={{ display: 'grid', gap: 20 }}>
      <h2 style={{ margin: 0, display: 'flex', alignItems: 'center', gap: 8 }}><LifeBuoy size={20} /> Support & Report an Issue ({portalName})</h2>
      {msg && <div style={{ padding: 10, background: '#ecfdf5', color: '#065f46', borderRadius: 8 }}>{msg}</div>}
      <form onSubmit={submit} style={{ padding: 16, background: '#fff', borderRadius: 10, border: '1px solid #e5e7eb', display: 'grid', gap: 10 }}>
        <input required placeholder="Subject" value={subject} onChange={(e) => setSubject(e.target.value)} style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }} />
        <div style={{ display: 'flex', gap: 8 }}>
          <select value={category} onChange={(e) => setCategory(e.target.value)} style={{ flex: 1, padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }}>
            <option value="APPLICATION_ERROR">Application Error</option>
            <option value="AUTH_ISSUE">Login / Auth Issue</option>
            <option value="API_FAILURE">API Failure</option>
            <option value="PERFORMANCE">Performance Problem</option>
            <option value="UI_UX">UI / UX Issue</option>
            <option value="OTHER">Other</option>
          </select>
          <select value={priority} onChange={(e) => setPriority(e.target.value)} style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }}>
            <option value="LOW">LOW</option>
            <option value="NORMAL">NORMAL</option>
            <option value="HIGH">HIGH</option>
            <option value="CRITICAL">CRITICAL</option>
          </select>
        </div>
        <textarea required rows={3} placeholder="Describe the issue..." value={description} onChange={(e) => setDescription(e.target.value)} style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }} />
        <input type="file" accept="image/jpeg,image/png,image/webp" onChange={(e) => setFile(e.target.files?.[0] || null)} />
        <button type="submit" style={{ padding: '10px 14px', borderRadius: 6, border: 'none', background: '#2563eb', color: '#fff', fontWeight: 600, cursor: 'pointer', display: 'inline-flex', alignItems: 'center', gap: 6, width: 'fit-content' }}>
          <Send size={15} /> Submit Ticket
        </button>
      </form>
      <div style={{ padding: 16, background: '#fff', borderRadius: 10, border: '1px solid #e5e7eb' }}>
        <h3 style={{ marginTop: 0 }}>My Support Tickets</h3>
        {tickets.map((t) => (
          <div key={t.id} style={{ padding: '8px 0', borderBottom: '1px solid #f3f4f6', display: 'flex', justifyContent: 'space-between' }}>
            <span><strong>{t.ticket_code}</strong> — {t.subject}</span>
            <span>{t.priority} • <strong>{t.status}</strong></span>
          </div>
        ))}
      </div>
    </div>
  );
}

export function SuperAdminSupportHealthPage() {
  const { api } = useAuth();
  const [health, setHealth] = useState<Record<string, any> | null>(null);
  const [tickets, setTickets] = useState<any[]>([]);

  const load = () => {
    api.support.adminHealth().then(setHealth).catch(() => {});
    api.support.adminListTickets().then((res) => setTickets(res.content)).catch(() => setTickets([]));
  };

  useEffect(() => { load(); }, []);

  return (
    <div style={{ display: 'grid', gap: 20 }}>
      <h2 style={{ margin: 0 }}>Centralized Support & Application Health</h2>
      {health && (
        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(160px, 1fr))', gap: 12 }}>
          <div style={{ padding: 14, background: '#fff', borderRadius: 8, border: '1px solid #e5e7eb' }}><div style={{ fontSize: 12, color: '#6b7280' }}>Open Tickets</div><div style={{ fontSize: 22, fontWeight: 700 }}>{health.tickets?.open_tickets ?? 0}</div></div>
          <div style={{ padding: 14, background: '#fff', borderRadius: 8, border: '1px solid #e5e7eb' }}><div style={{ fontSize: 12, color: '#6b7280' }}>Critical Open</div><div style={{ fontSize: 22, fontWeight: 700 }}>{health.tickets?.critical_open ?? 0}</div></div>
          <div style={{ padding: 14, background: '#fff', borderRadius: 8, border: '1px solid #e5e7eb' }}><div style={{ fontSize: 12, color: '#6b7280' }}>Logged Errors</div><div style={{ fontSize: 22, fontWeight: 700 }}>{health.errors?.total_logged_errors ?? 0}</div></div>
          <div style={{ padding: 14, background: '#fff', borderRadius: 8, border: '1px solid #e5e7eb' }}><div style={{ fontSize: 12, color: '#6b7280' }}>Avg Response</div><div style={{ fontSize: 22, fontWeight: 700 }}>{Math.round(Number(health.errors?.avg_response_time_ms ?? 0))} ms</div></div>
        </div>
      )}
      <div style={{ padding: 16, background: '#fff', borderRadius: 10, border: '1px solid #e5e7eb' }}>
        <h3 style={{ marginTop: 0 }}>Incoming Support Tickets</h3>
        {tickets.map((t) => (
          <div key={t.id} style={{ padding: '8px 0', borderBottom: '1px solid #f3f4f6', display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <div><strong>{t.ticket_code}</strong> [{t.portal_name}] — {t.subject} ({t.priority})</div>
            <button onClick={() => api.support.adminUpdateStatus(t.id, 'RESOLVED').then(load)} style={{ padding: '4px 10px', borderRadius: 4, border: 'none', background: '#10b981', color: '#fff', cursor: 'pointer' }}>Resolve</button>
          </div>
        ))}
      </div>
    </div>
  );
}
