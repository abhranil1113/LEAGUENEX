import React, { useEffect, useState } from 'react';
import { useAuth } from '../auth/AuthContext';
import { Activity, Calendar, HeartPulse, ShieldAlert } from 'lucide-react';

export function AthleteHealthPage() {
  const { api } = useAuth();
  const [athleteId, setAthleteId] = useState('');
  const [dashboard, setDashboard] = useState<Record<string, any> | null>(null);
  const [err, setErr] = useState<string | null>(null);

  const load = () => {
    if (!athleteId) return;
    setErr(null);
    api.advanced.getAthleteHealthDashboard(athleteId).then(setDashboard).catch((e: any) => setErr(e?.message || 'Failed to load health dashboard'));
  };

  useEffect(() => { load(); }, [athleteId]);

  const risk = dashboard?.injuryRiskIndicator;

  return (
    <div style={{ display: 'grid', gap: 16 }}>
      <h2 style={{ margin: 0, display: 'flex', alignItems: 'center', gap: 8 }}><HeartPulse size={20} /> Athlete Health & Injury Prevention</h2>
      <div style={{ display: 'flex', gap: 8 }}>
        <input placeholder="Athlete UUID..." value={athleteId} onChange={(e) => setAthleteId(e.target.value)} style={{ flex: 1, padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }} />
        <button onClick={load} style={{ padding: '8px 14px', borderRadius: 6, border: 'none', background: '#0891b2', color: '#fff', cursor: 'pointer' }}>Load</button>
      </div>
      {err && <div style={{ padding: 10, background: '#fef2f2', color: '#991b1b', borderRadius: 8 }}>{err}</div>}
      {dashboard && (
        <div style={{ display: 'grid', gap: 16 }}>
          <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(180px, 1fr))', gap: 12 }}>
            <div style={{ padding: 14, background: '#fff', borderRadius: 8, border: '1px solid #e5e7eb' }}><div style={{ fontSize: 12, color: '#6b7280' }}>Weekly Load</div><div style={{ fontSize: 22, fontWeight: 700 }}>{dashboard.weeklyLoadAu ?? 0} AU</div></div>
            <div style={{ padding: 14, background: '#fff', borderRadius: 8, border: '1px solid #e5e7eb' }}><div style={{ fontSize: 12, color: '#6b7280' }}>Monthly Load</div><div style={{ fontSize: 22, fontWeight: 700 }}>{dashboard.monthlyLoadAu ?? 0} AU</div></div>
            <div style={{ padding: 14, background: risk?.level === 'HIGH' ? '#fef2f2' : '#ecfdf5', borderRadius: 8, border: '1px solid #e5e7eb' }}>
              <div style={{ fontSize: 12, color: '#6b7280' }}>Injury Risk Indicator</div>
              <div style={{ fontSize: 22, fontWeight: 700 }}>{risk?.level || 'LOW'}</div>
              <div style={{ fontSize: 11, color: '#4b5563' }}>{risk?.explanation}</div>
            </div>
          </div>
          <div style={{ padding: 14, background: '#fff', borderRadius: 8, border: '1px solid #e5e7eb' }}>
            <h3 style={{ marginTop: 0 }}>Assessments & Injuries</h3>
            <pre style={{ fontSize: 12, overflowX: 'auto' }}>{JSON.stringify({ assessments: dashboard.assessments, injuries: dashboard.injuries }, null, 2)}</pre>
          </div>
        </div>
      )}
    </div>
  );
}

export function TrainingAttendancePage({ mode }: { mode: 'CLUB_ADMIN' | 'COACH' | 'ATHLETE' }) {
  const { api } = useAuth();
  const [clubId, setClubId] = useState('');
  const [athleteId, setAthleteId] = useState('');
  const [holidays, setHolidays] = useState<any[]>([]);
  const [sessions, setSessions] = useState<any[]>([]);
  const [reports, setReports] = useState<any[]>([]);
  const [summary, setSummary] = useState<Record<string, any> | null>(null);
  const [holidayDate, setHolidayDate] = useState('');
  const [holidayTitle, setHolidayTitle] = useState('');
  const [msg, setMsg] = useState<string | null>(null);

  const load = () => {
    if (clubId) {
      api.advanced.listClubHolidays(clubId).then(setHolidays).catch(() => setHolidays([]));
      api.advanced.listTrainingSessions(clubId).then(setSessions).catch(() => setSessions([]));
      api.advanced.listMonthlyReports(clubId).then(setReports).catch(() => setReports([]));
    }
    if (athleteId) {
      api.advanced.getAthleteAttendanceSummary(athleteId).then(setSummary).catch(() => setSummary(null));
    }
  };

  useEffect(() => { load(); }, [clubId, athleteId]);

  const addHoliday = async (e: React.FormEvent) => {
    e.preventDefault();
    await api.advanced.addClubHoliday(clubId, { holidayDate, title: holidayTitle });
    setHolidayDate(''); setHolidayTitle('');
    setMsg('Club holiday added.');
    load();
  };

  const pct = Number(summary?.attendancePercentage ?? 100);
  const below = Boolean(summary?.belowThreshold);

  return (
    <div style={{ display: 'grid', gap: 16 }}>
      <h2 style={{ margin: 0, display: 'flex', alignItems: 'center', gap: 8 }}><Calendar size={20} /> Training, Holidays & Attendance ({mode})</h2>
      <div style={{ display: 'flex', gap: 8 }}>
        <input placeholder="Club UUID..." value={clubId} onChange={(e) => setClubId(e.target.value)} style={{ flex: 1, padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }} />
        {mode === 'ATHLETE' && (
          <input placeholder="Athlete UUID..." value={athleteId} onChange={(e) => setAthleteId(e.target.value)} style={{ flex: 1, padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }} />
        )}
        <button onClick={load} style={{ padding: '8px 14px', borderRadius: 6, border: 'none', background: '#111827', color: '#fff', cursor: 'pointer' }}>Load</button>
      </div>
      {msg && <div style={{ padding: 10, background: '#ecfdf5', color: '#065f46', borderRadius: 8 }}>{msg}</div>}

      {summary && (
        <div style={{ padding: 14, borderRadius: 8, border: '1px solid #e5e7eb', background: below ? '#fef2f2' : '#ecfdf5', color: below ? '#991b1b' : '#065f46' }}>
          <div style={{ fontWeight: 700, fontSize: 18, display: 'flex', alignItems: 'center', gap: 8 }}>
            {below ? <ShieldAlert size={18} /> : <Activity size={18} />}
            Attendance: {pct}% (Threshold: {summary.thresholdPercentage ?? 80}%)
          </div>
          <div style={{ fontSize: 13 }}>Present: {summary.present_sessions} / Total: {summary.total_sessions} • Absent: {summary.absent_sessions}</div>
        </div>
      )}

      {mode === 'CLUB_ADMIN' && clubId && (
        <form onSubmit={addHoliday} style={{ padding: 14, background: '#fff', borderRadius: 8, border: '1px solid #e5e7eb', display: 'flex', gap: 8 }}>
          <input type="date" required value={holidayDate} onChange={(e) => setHolidayDate(e.target.value)} style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }} />
          <input required placeholder="Holiday Title" value={holidayTitle} onChange={(e) => setHolidayTitle(e.target.value)} style={{ flex: 1, padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }} />
          <button type="submit" style={{ padding: '8px 14px', borderRadius: 6, border: 'none', background: '#2563eb', color: '#fff', cursor: 'pointer' }}>Add Holiday</button>
        </form>
      )}

      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(280px, 1fr))', gap: 12 }}>
        <div style={{ padding: 14, background: '#fff', borderRadius: 8, border: '1px solid #e5e7eb' }}>
          <h3 style={{ marginTop: 0 }}>Club Holidays ({holidays.length})</h3>
          {holidays.map((h) => <div key={h.id} style={{ padding: '4px 0', fontSize: 13 }}>{h.holiday_date} — {h.title}</div>)}
        </div>
        <div style={{ padding: 14, background: '#fff', borderRadius: 8, border: '1px solid #e5e7eb' }}>
          <h3 style={{ marginTop: 0 }}>Training Sessions ({sessions.length})</h3>
          {sessions.map((s) => <div key={s.id} style={{ padding: '4px 0', fontSize: 13 }}>{s.session_date} {s.start_time}-{s.end_time} • {s.training_type} ({s.status})</div>)}
        </div>
        <div style={{ padding: 14, background: '#fff', borderRadius: 8, border: '1px solid #e5e7eb' }}>
          <h3 style={{ marginTop: 0 }}>Monthly Reports ({reports.length})</h3>
          {reports.map((r) => <div key={r.id} style={{ padding: '4px 0', fontSize: 13 }}>{r.report_month} • {r.user_type} • {r.attendance_pct}%</div>)}
        </div>
      </div>
    </div>
  );
}
