import React, { useCallback, useEffect, useState } from 'react';
import { useAuth } from '../auth/AuthContext';
import { DataTable, StatusBadge } from '../ui/components';
import type { GenericRecord } from '../types/common';

export function NotificationsPage() {
  const { api, refreshUnreadCount } = useAuth();
  const [rows, setRows] = useState<GenericRecord[]>([]);
  const [unreadOnly, setUnreadOnly] = useState(false);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [loading, setLoading] = useState(false);

  const load = useCallback(async () => {
    setLoading(true);
    try {
      const res = await api.disciplineNotifyAnalytics.listNotifications({
        unread: unreadOnly ? true : undefined,
        page,
        size: 15,
      });
      setRows(res.content || []);
      setTotalPages(res.totalPages || 0);
    } finally {
      setLoading(false);
    }
  }, [api, unreadOnly, page]);

  useEffect(() => {
    void load();
  }, [load]);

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
              <div style={{ display: 'flex', gap: 6 }}>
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
    </div>
  );
}
