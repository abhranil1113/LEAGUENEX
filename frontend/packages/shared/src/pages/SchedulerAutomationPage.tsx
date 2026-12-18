import React, { useCallback, useEffect, useState } from 'react';
import { Activity, AlertTriangle, CheckCircle2, Clock } from 'lucide-react';
import { useAuth } from '../auth/AuthContext';
import { DataTable, StatCard, StatusBadge } from '../ui/components';
import type { GenericRecord } from '../types/common';

export function SchedulerAutomationPage() {
  const { api, hasPermission } = useAuth();
  const isAdmin = hasPermission('IDENTITY_MANAGE');
  const canViewOrgRules = isAdmin || hasPermission('LEAGUE_READ');

  const [summary, setSummary] = useState<GenericRecord | null>(null);
  const [channels, setChannels] = useState<GenericRecord | null>(null);
  const [jobs, setJobs] = useState<GenericRecord[]>([]);
  const [jobPage, setJobPage] = useState(0);
  const [jobTotalPages, setJobTotalPages] = useState(0);
  const [statusFilter, setStatusFilter] = useState('');
  const [typeFilter, setTypeFilter] = useState('');
  const [selectedJob, setSelectedJob] = useState<GenericRecord | null>(null);
  const [rules, setRules] = useState<GenericRecord[]>([]);
  const [templates, setTemplates] = useState<GenericRecord[]>([]);
  const [mySchedule, setMySchedule] = useState<GenericRecord[]>([]);
  const [myReminders, setMyReminders] = useState<GenericRecord[]>([]);
  const [prefs, setPrefs] = useState<GenericRecord | null>(null);

  const [newRuleType, setNewRuleType] = useState('MATCH_FIXTURE');
  const [newRuleOffset, setNewRuleOffset] = useState('30');
  const [newRuleLabel, setNewRuleLabel] = useState('30 minutes');

  const [tz, setTz] = useState('UTC');
  const [inApp, setInApp] = useState(true);
  const [email, setEmail] = useState(true);
  const [push, setPush] = useState(false);
  const [sms, setSms] = useState(false);
  const [quietStart, setQuietStart] = useState('');
  const [quietEnd, setQuietEnd] = useState('');

  const [loading, setLoading] = useState(false);
  const [feedback, setFeedback] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const [sched, rem, pref] = await Promise.all([
        api.disciplineNotifyAnalytics.getMyUpcomingSchedule(),
        api.disciplineNotifyAnalytics.getMyUpcomingReminders(),
        api.disciplineNotifyAnalytics.getNotificationPreferences(),
      ]);
      setMySchedule(sched || []);
      setMyReminders(rem || []);
      setPrefs(pref);
      if (pref) {
        setTz(String(pref.timezone || 'UTC'));
        setInApp(Boolean(pref.notification_in_app ?? true));
        setEmail(Boolean(pref.notification_email ?? true));
        setPush(Boolean(pref.notification_push ?? false));
        setSms(Boolean(pref.notification_sms ?? false));
        setQuietStart(pref.quiet_hours_start ? String(pref.quiet_hours_start).slice(0, 5) : '');
        setQuietEnd(pref.quiet_hours_end ? String(pref.quiet_hours_end).slice(0, 5) : '');
      }

      if (canViewOrgRules) {
        const [sum, jobRes, rList, tList] = await Promise.all([
          api.disciplineNotifyAnalytics.getSchedulerSummary(),
          api.disciplineNotifyAnalytics.listScheduledJobs({
            status: statusFilter || undefined,
            jobType: typeFilter || undefined,
            page: jobPage,
            size: 15,
          }),
          api.disciplineNotifyAnalytics.listReminderRules(),
          api.disciplineNotifyAnalytics.listNotificationTemplates(),
        ]);
        setSummary(sum);
        const items = Array.isArray(jobRes?.items) ? jobRes.items : [];
        setJobs(items);
        const total = Number(jobRes?.total || 0);
        setJobTotalPages(Math.max(1, Math.ceil(total / 15)));
        setRules(rList || []);
        setTemplates(tList || []);
      }
      if (isAdmin) {
        setChannels(await api.disciplineNotifyAnalytics.getSchedulerChannels());
      }
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Unable to load scheduler data');
    } finally {
      setLoading(false);
    }
  }, [api, canViewOrgRules, isAdmin, jobPage, statusFilter, typeFilter]);

  useEffect(() => {
    void load();
  }, [load]);

  const runAction = async (fn: () => Promise<unknown>, message: string) => {
    setError(null);
    setFeedback(null);
    try {
      await fn();
      setFeedback(message);
      await load();
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Operation failed');
    }
  };

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
      {error && <div className="lx-alert lx-alert-error">{error}</div>}
      {feedback && <div className="lx-alert lx-alert-success">{feedback}</div>}

      {isAdmin && summary && (
        <div className="lx-grid-4">
          <StatCard label="Total Jobs" value={Number(summary.total ?? 0)} icon={<Activity size={18} />} tone="blue" />
          <StatCard label="Pending" value={Number(summary.pending ?? 0)} icon={<Clock size={18} />} tone="amber" />
          <StatCard label="Completed" value={Number(summary.completed ?? 0)} icon={<CheckCircle2 size={18} />} tone="emerald" />
          <StatCard label="Failed / Cancelled" value={`${Number(summary.failed ?? 0)} / ${Number(summary.cancelled ?? 0)}`} icon={<AlertTriangle size={18} />} tone="rose" />
        </div>
      )}

      {isAdmin && channels && (
        <div className="lx-card" style={{ display: 'flex', gap: 10, alignItems: 'center', flexWrap: 'wrap' }}>
          <strong>Channel Providers:</strong>
          {Object.entries(channels).map(([k, v]) => (
            <StatusBadge key={k} status={`${k}: ${v ? 'CONFIGURED' : 'DISABLED'}`} />
          ))}
        </div>
      )}

      <div className="lx-grid-2">
        <div className="lx-card">
          <h3 style={{ marginTop: 0 }}>My Upcoming Schedule ({mySchedule.length})</h3>
          <DataTable
            loading={loading}
            rows={mySchedule}
            keyExtractor={(r) => `${String(r.aggregate_type)}-${String(r.aggregate_id)}`}
            columns={[
              { key: 'type', header: 'Type', render: (r) => <StatusBadge status={String(r.job_type)} /> },
              { key: 'title', header: 'Event', render: (r) => <strong>{String((r.payload as GenericRecord)?.eventTitle ?? r.aggregate_id)}</strong> },
              { key: 'start', header: 'Starts (UTC)', render: (r) => new Date(String(r.event_start_at)).toLocaleString() },
            ]}
          />
        </div>

        <div className="lx-card">
          <h3 style={{ marginTop: 0 }}>My Upcoming Reminders ({myReminders.length})</h3>
          <DataTable
            loading={loading}
            rows={myReminders}
            keyExtractor={(r) => String(r.id)}
            columns={[
              { key: 'type', header: 'Type', render: (r) => <StatusBadge status={String(r.job_type)} /> },
              { key: 'offset', header: 'Offset', render: (r) => String(r.reminder_label) },
              { key: 'fire', header: 'Scheduled', render: (r) => new Date(String(r.scheduled_at)).toLocaleString() },
              { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.status)} /> },
            ]}
          />
        </div>
      </div>

      <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
        <h3 style={{ margin: 0 }}>Notification & Timezone Preferences</h3>
        <div style={{ display: 'flex', gap: 10, flexWrap: 'wrap', alignItems: 'center' }}>
          <select className="lx-input" style={{ maxWidth: 220 }} value={tz} onChange={(e) => setTz(e.target.value)}>
            <option value="UTC">UTC</option>
            <option value="Asia/Kolkata">Asia/Kolkata (IST)</option>
            <option value="Europe/London">Europe/London</option>
            <option value="America/New_York">America/New_York</option>
          </select>
          <label><input type="checkbox" checked={inApp} onChange={(e) => setInApp(e.target.checked)} /> In-App</label>
          <label><input type="checkbox" checked={email} onChange={(e) => setEmail(e.target.checked)} /> Email</label>
          <label><input type="checkbox" checked={push} onChange={(e) => setPush(e.target.checked)} /> Push</label>
          <label><input type="checkbox" checked={sms} onChange={(e) => setSms(e.target.checked)} /> SMS</label>
          <input className="lx-input" style={{ maxWidth: 130 }} placeholder="Quiet Start HH:MM" value={quietStart} onChange={(e) => setQuietStart(e.target.value)} />
          <input className="lx-input" style={{ maxWidth: 130 }} placeholder="Quiet End HH:MM" value={quietEnd} onChange={(e) => setQuietEnd(e.target.value)} />
          <button
            type="button"
            className="lx-btn lx-btn-primary"
            onClick={() =>
              void runAction(
                () =>
                  api.disciplineNotifyAnalytics.updateNotificationPreferences({
                    timezone: tz,
                    notificationInApp: inApp,
                    notificationEmail: email,
                    notificationPush: push,
                    notificationSms: sms,
                    quietHoursStart: quietStart || undefined,
                    quietHoursEnd: quietEnd || undefined,
                  }),
                'Notification preferences saved',
              )
            }
          >
            Save Preferences
          </button>
        </div>
        {prefs && (
          <div className="lx-muted" style={{ fontSize: 12 }}>
            Active Timezone: {String(prefs.timezone ?? 'UTC')}
          </div>
        )}
      </div>

      {canViewOrgRules && (
        <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 8 }}>
            <h3 style={{ margin: 0 }}>Scheduled Jobs ({jobs.length})</h3>
            <div style={{ display: 'flex', gap: 6 }}>
              <select className="lx-input" style={{ maxWidth: 160 }} value={statusFilter} onChange={(e) => { setStatusFilter(e.target.value); setJobPage(0); }}>
                <option value="">All Statuses</option>
                <option value="PENDING">PENDING</option>
                <option value="PROCESSING">PROCESSING</option>
                <option value="COMPLETED">COMPLETED</option>
                <option value="FAILED">FAILED</option>
                <option value="CANCELLED">CANCELLED</option>
              </select>
              <input className="lx-input" style={{ maxWidth: 180 }} placeholder="Filter Job Type" value={typeFilter} onChange={(e) => { setTypeFilter(e.target.value); setJobPage(0); }} />
            </div>
          </div>
          <DataTable
            loading={loading}
            rows={jobs}
            page={jobPage}
            totalPages={jobTotalPages}
            onPageChange={setJobPage}
            keyExtractor={(r) => String(r.id)}
            columns={[
              { key: 'type', header: 'Type', render: (r) => <strong>{String(r.job_type)}</strong> },
              { key: 'offset', header: 'Offset', render: (r) => String(r.reminder_label) },
              { key: 'sched', header: 'Scheduled At', render: (r) => new Date(String(r.scheduled_at)).toLocaleString() },
              { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.status)} /> },
              { key: 'err', header: 'Error', render: (r) => <span className="lx-muted">{String(r.last_error ?? '')}</span> },
              {
                key: 'act',
                header: 'Actions',
                render: (r) => (
                  <div style={{ display: 'flex', gap: 6 }}>
                    <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(async () => setSelectedJob(await api.disciplineNotifyAnalytics.getScheduledJob(String(r.id))), 'Loaded job details')}>Inspect</button>
                    {isAdmin && (r.status === 'FAILED' || r.status === 'CANCELLED') && (
                      <button type="button" className="lx-btn lx-btn-gold" onClick={() => void runAction(() => api.disciplineNotifyAnalytics.retryScheduledJob(String(r.id)), 'Job queued for retry')}>Retry</button>
                    )}
                    {isAdmin && r.status === 'PENDING' && (
                      <button type="button" className="lx-btn lx-btn-danger" onClick={() => void runAction(() => api.disciplineNotifyAnalytics.cancelScheduledJob(String(r.id)), 'Job cancelled')}>Cancel</button>
                    )}
                  </div>
                ),
              },
            ]}
          />
          {selectedJob && (
            <div className="lx-muted" style={{ fontSize: 12 }}>
              Selected Job Executions: {Array.isArray(selectedJob.executions) ? selectedJob.executions.length : 0}
            </div>
          )}
        </div>
      )}

      {canViewOrgRules && (
        <div className="lx-grid-2">
          <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
            <h3 style={{ margin: 0 }}>Reminder Rules ({rules.length})</h3>
            {isAdmin && (
              <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
                <input className="lx-input" style={{ maxWidth: 180 }} value={newRuleType} onChange={(e) => setNewRuleType(e.target.value)} />
                <input className="lx-input" style={{ maxWidth: 90 }} type="number" value={newRuleOffset} onChange={(e) => setNewRuleOffset(e.target.value)} />
                <input className="lx-input" style={{ maxWidth: 120 }} value={newRuleLabel} onChange={(e) => setNewRuleLabel(e.target.value)} />
                <button type="button" className="lx-btn lx-btn-primary" onClick={() => void runAction(() => api.disciplineNotifyAnalytics.createReminderRule({ eventType: newRuleType, offsetMinutes: Number(newRuleOffset), reminderLabel: newRuleLabel }), 'Rule created')}>Add Rule</button>
              </div>
            )}
            <DataTable
              rows={rules}
              keyExtractor={(r) => String(r.id)}
              columns={[
                { key: 'ev', header: 'Event Type', render: (r) => <strong>{String(r.event_type)}</strong> },
                { key: 'lbl', header: 'Offset', render: (r) => String(r.reminder_label) },
                { key: 'en', header: 'Enabled', render: (r) => <StatusBadge status={r.enabled ? 'ENABLED' : 'DISABLED'} /> },
                {
                  key: 'act',
                  header: 'Toggle',
                  render: (r) => isAdmin ? (
                    <div style={{ display: 'flex', gap: 4 }}>
                      <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(() => api.disciplineNotifyAnalytics.updateReminderRule(String(r.id), { enabled: !r.enabled }), 'Rule updated')}>{r.enabled ? 'Disable' : 'Enable'}</button>
                      <button type="button" className="lx-btn lx-btn-danger" onClick={() => void runAction(() => api.disciplineNotifyAnalytics.deleteReminderRule(String(r.id)), 'Rule deleted')}>Del</button>
                    </div>
                  ) : null,
                },
              ]}
            />
          </div>

          <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
            <h3 style={{ margin: 0 }}>Notification Templates ({templates.length})</h3>
            <DataTable
              rows={templates}
              keyExtractor={(r) => String(r.id)}
              columns={[
                { key: 'ev', header: 'Event Type', render: (r) => <strong>{String(r.event_type)}</strong> },
                { key: 'title', header: 'Title', render: (r) => String(r.title_template) },
                { key: 'link', header: 'Deep Link', render: (r) => String(r.deep_link_template) },
                {
                  key: 'act',
                  header: 'Status',
                  render: (r) => isAdmin ? (
                    <button
                      type="button"
                      className="lx-btn lx-btn-outline"
                      onClick={() => void runAction(() => api.disciplineNotifyAnalytics.updateNotificationTemplate(String(r.id), { active: !r.active }), 'Template updated')}
                    >
                      {r.active === false ? 'Enable' : 'Disable'}
                    </button>
                  ) : <StatusBadge status={r.active === false ? 'DISABLED' : 'ACTIVE'} />,
                },
              ]}
            />
          </div>
        </div>
      )}
    </div>
  );
}
