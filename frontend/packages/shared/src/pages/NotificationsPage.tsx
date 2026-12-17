import React, { useCallback, useEffect, useState } from 'react';
import { useAuth } from '../auth/AuthContext';
import { DataTable, StatusBadge } from '../ui/components';
import type { GenericRecord } from '../types/common';

export function NotificationsPage() {
  const { api, stomp, refreshUnreadCount, hasPermission } = useAuth();
  const [rows, setRows] = useState<GenericRecord[]>([]);
  const [unreadOnly, setUnreadOnly] = useState(false);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [loading, setLoading] = useState(false);
  const [selectedDetail, setSelectedDetail] = useState<GenericRecord | null>(null);
  const [deliveryDetail, setDeliveryDetail] = useState<GenericRecord[] | null>(null);
  const [feedback, setFeedback] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const res = await api.disciplineNotifyAnalytics.listNotifications({
        unread: unreadOnly ? true : undefined,
        page,
        size: 15,
      });
      setRows(res.content || []);
      setTotalPages(res.totalPages || 0);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Unable to load notifications');
    } finally {
      setLoading(false);
    }
  }, [api, unreadOnly, page]);

  useEffect(() => {
    void load();
  }, [load]);

  useEffect(() => {
    const unsub = stomp.subscribeUserNotifications(() => {
      void load();
    });
    return () => unsub();
  }, [stomp, load]);

  return (
    <div className="lx-card">
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 14, flexWrap: 'wrap', gap: 10 }}>
        <div style={{ display: 'flex', gap: 10, alignItems: 'center' }}>
          <h3 style={{ margin: 0 }}>My Notifications</h3>
          <label style={{ fontSize: 13, display: 'flex', gap: 6, alignItems: 'center' }}>
            <input type="checkbox" checked={unreadOnly} onChange={(e) => { setUnreadOnly(e.target.checked); setPage(0); }} />
            Unread only
          </label>
        </div>
        <button
          type="button"
          className="lx-btn lx-btn-gold"
          onClick={async () => {
            await api.disciplineNotifyAnalytics.markAllNotificationsRead();
            await refreshUnreadCount();
            await load();
          }}
        >
          Mark All Read
        </button>
      </div>

      {error && <div className="lx-alert lx-alert-error" style={{ marginBottom: 12 }}>{error}</div>}
      <DataTable
        loading={loading}
        rows={rows}
        page={page}
        totalPages={totalPages}
        onPageChange={setPage}
        keyExtractor={(r) => String(r.id)}
        columns={[
          { key: 'title', header: 'Title', render: (r) => <strong>{String(r.title || '')}</strong> },
          { key: 'message', header: 'Message', render: (r) => String(r.message || '') },
          { key: 'type', header: 'Type', render: (r) => <StatusBadge status={String(r.notificationType || '')} /> },
          {
            key: 'status',
            header: 'State',
            render: (r) => <StatusBadge status={r.readAt ? 'READ' : 'UNREAD'} />,
          },
          {
            key: 'actions',
            header: 'Actions',
            render: (r) => (
              <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
                <button
                  type="button"
                  className="lx-btn lx-btn-outline"
                  onClick={async () => {
                    const detail = await api.disciplineNotifyAnalytics.getNotification(String(r.id));
                    setSelectedDetail(detail);
                    setDeliveryDetail(null);
                    if (hasPermission('IDENTITY_MANAGE')) {
                      const delivery = await api.disciplineNotifyAnalytics.getNotificationDelivery(String(r.id)).catch(() => null);
                      setDeliveryDetail(delivery);
                    }
                  }}
                >
                  Inspect
                </button>
                {hasPermission('IDENTITY_MANAGE') && (
                  <button
                    type="button"
                    className="lx-btn lx-btn-outline"
                    onClick={async () => {
                      await api.disciplineNotifyAnalytics.resendNotification(String(r.id));
                      setFeedback(`Resent notification ${String(r.id)}`);
                      await load();
                    }}
                  >
                    Resend
                  </button>
                )}
                {!r.readAt && (
                  <button
                    type="button"
                    className="lx-btn lx-btn-outline"
                    onClick={async () => {
                      await api.disciplineNotifyAnalytics.markNotificationRead(String(r.id));
                      await refreshUnreadCount();
                      await load();
                    }}
                  >
                    Mark Read
                  </button>
                )}
                <button
                  type="button"
                  className="lx-btn lx-btn-danger"
                  onClick={async () => {
                    await api.disciplineNotifyAnalytics.deleteNotification(String(r.id));
                    await refreshUnreadCount();
                    await load();
                  }}
                >
                  Delete
                </button>
              </div>
            ),
          },
        ]}
      />
      {feedback && <div className="lx-alert lx-alert-success" style={{ marginTop: 12 }}>{feedback}</div>}
      {selectedDetail && (
        <div className="lx-card" style={{ marginTop: 14, background: '#f8fafc' }}>
          <h4 style={{ marginTop: 0 }}>Notification Detail</h4>
          <pre style={{ fontSize: 12, whiteSpace: 'pre-wrap' }}>{JSON.stringify(selectedDetail, null, 2)}</pre>
          {deliveryDetail && (
            <>
              <h5>Delivery Status</h5>
              <pre style={{ fontSize: 12, whiteSpace: 'pre-wrap' }}>{JSON.stringify(deliveryDetail, null, 2)}</pre>
            </>
          )}
        </div>
      )}
    </div>
  );
}
