import React, { useCallback, useEffect, useState } from 'react';
import { ApiClientError, DataTable, GenericRecord, StatusBadge, useAuth } from '@leaguenex/shared';

export function SystemOpsPage() {
  const { api } = useAuth();
  const [settings, setSettings] = useState<GenericRecord[]>([]);
  const [settingForm, setSettingForm] = useState({ key: '', value: '{}', description: '' });
  const [auditLogs, setAuditLogs] = useState<GenericRecord[]>([]);
  const [outbox, setOutbox] = useState<GenericRecord[]>([]);
  const [dlq, setDlq] = useState<GenericRecord[]>([]);
  const [processed, setProcessed] = useState<GenericRecord[]>([]);
  const [pendingDeliveries, setPendingDeliveries] = useState<GenericRecord[]>([]);
  const [countriesCount, setCountriesCount] = useState(0);
  const [enumSample, setEnumSample] = useState<string[]>([]);
  const [inspectedLog, setInspectedLog] = useState<GenericRecord | null>(null);
  const [broadcast, setBroadcast] = useState({ organizationId: '', roleCode: 'LEAGUE_ADMIN', notificationType: 'SYSTEM_ALERT', title: '', message: '' });
  const [msg, setMsg] = useState<string | null>(null);
  const [err, setErr] = useState<string | null>(null);

  const load = useCallback(async () => {
    try {
      const [st, au, ob, dl, pr, pd, countries, transferEnum] = await Promise.all([
        api.ops.listSettings(),
        api.ops.listAuditLogs({ page: 0, size: 15 }),
        api.ops.listOutboxEvents({ page: 0, size: 15 }),
        api.ops.listDeadLetters({ page: 0, size: 15 }),
        api.ops.listProcessedEvents({ page: 0, size: 15 }),
        api.disciplineNotifyAnalytics.listPendingDeliveries({ page: 0, size: 15 }),
        api.ops.getCountries(),
        api.ops.getEnumValues('transfer_type'),
      ]);
      setSettings(st || []);
      setAuditLogs(au.content || []);
      setOutbox(ob.content || []);
      setDlq(dl.content || []);
      setProcessed(pr.content || []);
      setPendingDeliveries(pd.content || []);
      setCountriesCount(countries?.length ?? 0);
      setEnumSample((transferEnum?.values || []).map((v) => v.code));
    } catch (error) {
      setErr(error instanceof ApiClientError ? error.message : 'Unable to load operational data');
    }
  }, [api]);

  useEffect(() => {
    void load();
  }, [load]);

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 16 }}>
      {msg && <div className="lx-alert lx-alert-success">{msg}</div>}
      {err && <div className="lx-alert lx-alert-error">{err}</div>}

      <div className="lx-grid-2">
        <form
          className="lx-card"
          onSubmit={async (e) => {
            e.preventDefault();
            setErr(null);
            try {
              await api.ops.putSetting(settingForm.key.trim(), {
                value: settingForm.value,
                description: settingForm.description || undefined,
              });
              setMsg(`Saved setting ${settingForm.key}`);
              await load();
            } catch (error) {
              setErr(error instanceof ApiClientError ? error.message : 'Invalid JSON or setting key');
            }
          }}
          style={{ display: 'flex', flexDirection: 'column', gap: 10 }}
        >
          <h3 style={{ margin: 0 }}>Upsert System Setting</h3>
          <input className="lx-input" placeholder="Key (e.g. match.grace_hours)" value={settingForm.key} onChange={(e) => setSettingForm({ ...settingForm, key: e.target.value })} required />
          <input className="lx-input" placeholder='JSON Value (e.g. {"hours":24})' value={settingForm.value} onChange={(e) => setSettingForm({ ...settingForm, value: e.target.value })} required />
          <input className="lx-input" placeholder="Description" value={settingForm.description} onChange={(e) => setSettingForm({ ...settingForm, description: e.target.value })} />
          <button type="submit" className="lx-btn lx-btn-primary">Save Setting</button>
        </form>

        <form
          className="lx-card"
          onSubmit={async (e) => {
            e.preventDefault();
            setErr(null);
            try {
              await api.disciplineNotifyAnalytics.broadcastNotification({
                organizationId: broadcast.organizationId.trim() || undefined,
                roleCode: broadcast.roleCode.trim() || undefined,
                notificationType: broadcast.notificationType,
                title: broadcast.title,
                message: broadcast.message,
                channels: ['IN_APP'],
              });
              setMsg('Notification broadcast queued');
              setBroadcast({ ...broadcast, title: '', message: '' });
            } catch (error) {
              setErr(error instanceof ApiClientError ? error.message : 'Broadcast failed');
            }
          }}
          style={{ display: 'flex', flexDirection: 'column', gap: 10 }}
        >
          <h3 style={{ margin: 0 }}>Admin Notification Broadcast</h3>
          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 8 }}>
            <input className="lx-input" placeholder="Role Code" value={broadcast.roleCode} onChange={(e) => setBroadcast({ ...broadcast, roleCode: e.target.value })} />
            <input className="lx-input" placeholder="Organization UUID (opt)" value={broadcast.organizationId} onChange={(e) => setBroadcast({ ...broadcast, organizationId: e.target.value })} />
          </div>
          <input className="lx-input" placeholder="Title" value={broadcast.title} onChange={(e) => setBroadcast({ ...broadcast, title: e.target.value })} required />
          <input className="lx-input" placeholder="Message" value={broadcast.message} onChange={(e) => setBroadcast({ ...broadcast, message: e.target.value })} required />
          <button type="submit" className="lx-btn lx-btn-gold">Send Broadcast</button>
        </form>
      </div>

      <div className="lx-card">
        <h3 style={{ marginTop: 0 }}>System Settings ({settings.length}) • Reference Lookups: {countriesCount} Countries, Transfer Types ({enumSample.join(', ')})</h3>
        <DataTable
          rows={settings}
          keyExtractor={(r) => String(r.key)}
          columns={[
            {
              key: 'key',
              header: 'Key',
              render: (r) => (
                <button
                  type="button"
                  className="lx-btn lx-btn-outline"
                  onClick={async () => {
                    const s = await api.ops.getSetting(String(r.key));
                    setSettingForm({ key: String(s.key), value: String(s.value), description: String(s.description || '') });
                  }}
                >
                  {String(r.key)}
                </button>
              ),
            },
            { key: 'value', header: 'JSON Value', render: (r) => <code>{String(r.value)}</code> },
            { key: 'desc', header: 'Description', render: (r) => String(r.description || '—') },
            {
              key: 'act',
              header: 'Delete',
              render: (r) => (
                <button type="button" className="lx-btn lx-btn-danger" onClick={() => void api.ops.deleteSetting(String(r.key)).then(load)}>
                  Delete
                </button>
              ),
            },
          ]}
        />
      </div>

      <div className="lx-card">
        <h3 style={{ marginTop: 0 }}>Transactional Outbox & Dead-Letter Queue</h3>
        <div className="lx-grid-2">
          <DataTable
            rows={outbox}
            keyExtractor={(r) => String(r.id)}
            columns={[
              { key: 'type', header: 'Event', render: (r) => <strong>{String(r.eventType)}</strong> },
              { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.status)} /> },
              {
                key: 'act',
                header: 'Replay',
                render: (r) => r.status === 'FAILED' ? (
                  <button type="button" className="lx-btn lx-btn-outline" onClick={() => void api.ops.replayOutboxEvent(String(r.id)).then(load)}>
                    Replay
                  </button>
                ) : '—',
              },
            ]}
          />
          <DataTable
            rows={dlq}
            keyExtractor={(r) => String(r.id)}
            columns={[
              { key: 'topic', header: 'Topic', render: (r) => <strong>{String(r.topic)}</strong> },
              { key: 'err', header: 'Failure', render: (r) => String(r.failureReason || '') },
              {
                key: 'act',
                header: 'Actions',
                render: (r) => !r.resolvedAt ? (
                  <div style={{ display: 'flex', gap: 6 }}>
                    <button type="button" className="lx-btn lx-btn-outline" onClick={() => void api.ops.retryDeadLetter(String(r.id)).then(load)}>Retry</button>
                    <button type="button" className="lx-btn lx-btn-gold" onClick={() => void api.ops.resolveDeadLetter(String(r.id), 'Resolved by Super Admin').then(load)}>Resolve</button>
                  </div>
                ) : <StatusBadge status="RESOLVED" />,
              },
            ]}
          />
        </div>
      </div>

      <div className="lx-grid-2">
        <div className="lx-card">
          <h3 style={{ marginTop: 0 }}>Immutable Audit Logs</h3>
          {inspectedLog && (
            <div className="lx-alert lx-alert-success">
              Log {String(inspectedLog.id).slice(0, 8)}: {String(inspectedLog.action)} ({String(inspectedLog.resourceType)})
            </div>
          )}
          <DataTable
            rows={auditLogs}
            keyExtractor={(r) => String(r.id)}
            columns={[
              {
                key: 'action',
                header: 'Action',
                render: (r) => (
                  <button
                    type="button"
                    className="lx-btn lx-btn-outline"
                    onClick={() => void api.ops.getAuditLog(String(r.id)).then(setInspectedLog)}
                  >
                    {String(r.action)}
                  </button>
                ),
              },
              { key: 'res', header: 'Resource', render: (r) => String(r.resourceType) },
              { key: 'at', header: 'Time', render: (r) => new Date(String(r.createdAt)).toLocaleString() },
            ]}
          />
        </div>
        <div className="lx-card">
          <h3 style={{ marginTop: 0 }}>Processed Events ({processed.length}) & Pending Deliveries ({pendingDeliveries.length})</h3>
          <DataTable
            rows={processed}
            keyExtractor={(r) => `${r.consumerName}-${r.eventId}`}
            columns={[
              { key: 'consumer', header: 'Consumer', render: (r) => String(r.consumerName) },
              { key: 'eventId', header: 'Event ID', render: (r) => String(r.eventId).slice(0, 8) },
              { key: 'at', header: 'Processed', render: (r) => new Date(String(r.processedAt)).toLocaleString() },
            ]}
          />
        </div>
      </div>
    </div>
  );
}
