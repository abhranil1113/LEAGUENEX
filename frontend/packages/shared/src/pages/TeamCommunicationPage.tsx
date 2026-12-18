import React, { useCallback, useEffect, useState } from 'react';
import { useAuth } from '../auth/AuthContext';
import { DataTable, StatusBadge } from '../ui/components';
import type { GenericRecord } from '../types/common';

export function TeamCommunicationPage() {
  const { api, hasPermission } = useAuth();
  const [groups, setGroups] = useState<GenericRecord[]>([]);
  const [selectedGroupId, setSelectedGroupId] = useState('');
  const [messages, setMessages] = useState<GenericRecord[]>([]);
  const [announcements, setAnnouncements] = useState<GenericRecord[]>([]);
  const [groupName, setGroupName] = useState('');
  const [retentionDays, setRetentionDays] = useState<string>('');
  const [chatText, setChatText] = useState('');
  const [teamId, setTeamId] = useState('');
  const [annTitle, setAnnTitle] = useState('');
  const [annMessage, setAnnMessage] = useState('');
  const [msg, setMsg] = useState<string | null>(null);
  const [err, setErr] = useState<string | null>(null);

  const load = useCallback(async () => {
    setErr(null);
    try {
      const [g, a] = await Promise.all([
        api.commLive.listMyChatGroups(),
        api.commLive.listCoachAnnouncements(),
      ]);
      setGroups(g || []);
      setAnnouncements(a || []);
    } catch (e) {
      setErr(e instanceof Error ? e.message : 'Failed to load communications');
    }
  }, [api]);

  useEffect(() => {
    void load();
  }, [load]);

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
      {err && <div className="lx-alert lx-alert-error">{err}</div>}
      {msg && <div className="lx-alert lx-alert-success">{msg}</div>}

      {(hasPermission('TEAM_WRITE') || hasPermission('CLUB_WRITE')) && (
        <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
          <h3 style={{ margin: 0 }}>Coach Announcements ({announcements.length})</h3>
          <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
            <input className="lx-input" style={{ maxWidth: 200 }} placeholder="Team UUID" value={teamId} onChange={(e) => setTeamId(e.target.value)} />
            <input className="lx-input" style={{ maxWidth: 200 }} placeholder="Title" value={annTitle} onChange={(e) => setAnnTitle(e.target.value)} />
            <input className="lx-input" style={{ maxWidth: 260 }} placeholder="Message" value={annMessage} onChange={(e) => setAnnMessage(e.target.value)} />
            <button type="button" className="lx-btn lx-btn-primary" onClick={() => void api.commLive.createCoachAnnouncement({ teamId, title: annTitle, message: annMessage }).then(() => { setMsg('Announcement sent'); void load(); }).catch((e) => setErr(e.message))}>Send Announcement</button>
          </div>
        </div>
      )}

      <div className="lx-grid-2">
        <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
          <h3 style={{ margin: 0 }}>Private Chat Groups ({groups.length})</h3>
          {(hasPermission('TEAM_WRITE') || hasPermission('CLUB_WRITE')) && (
            <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
              <input className="lx-input" style={{ maxWidth: 180 }} placeholder="Group Name" value={groupName} onChange={(e) => setGroupName(e.target.value)} />
              <select className="lx-input" style={{ maxWidth: 150 }} value={retentionDays} onChange={(e) => setRetentionDays(e.target.value)}>
                <option value="">Permanent</option>
                <option value="5">5-Day Retention</option>
                <option value="10">10-Day Retention</option>
              </select>
              <button type="button" className="lx-btn lx-btn-primary" onClick={() => void api.commLive.createChatGroup({ name: groupName, retentionDays: retentionDays ? Number(retentionDays) : null }).then(() => { setMsg('Group created'); void load(); }).catch((e) => setErr(e.message))}>Create Group</button>
            </div>
          )}
          <DataTable
            rows={groups}
            keyExtractor={(r) => String(r.id)}
            columns={[
              { key: 'name', header: 'Group', render: (r) => <strong>{String(r.name)}</strong> },
              { key: 'ret', header: 'Retention', render: (r) => <StatusBadge status={r.retention_days ? `${String(r.retention_days)} DAYS` : 'PERMANENT'} /> },
              {
                key: 'open',
                header: 'Open',
                render: (r) => (
                  <button type="button" className="lx-btn lx-btn-outline" onClick={() => { setSelectedGroupId(String(r.id)); void api.commLive.listChatMessages(String(r.id)).then(setMessages).catch((e) => setErr(e.message)); }}>
                    Messages
                  </button>
                ),
              },
            ]}
          />
        </div>

        <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
          <h3 style={{ margin: 0 }}>Group Messages ({messages.length})</h3>
          <div style={{ display: 'flex', gap: 6 }}>
            <input className="lx-input" placeholder="Write a message..." value={chatText} onChange={(e) => setChatText(e.target.value)} />
            <button type="button" className="lx-btn lx-btn-primary" disabled={!selectedGroupId} onClick={() => void api.commLive.sendChatMessage(selectedGroupId, chatText).then(() => { setChatText(''); return api.commLive.listChatMessages(selectedGroupId).then(setMessages); }).catch((e) => setErr(e.message))}>Send</button>
          </div>
          {messages.map((m) => (
            <div key={String(m.id)} style={{ padding: 6, borderBottom: '1px solid var(--lx-border)', fontSize: 13 }}>
              <strong>{String(m.first_name ?? '')} {String(m.last_name ?? '')}:</strong> {String(m.content)}
            </div>
          ))}
        </div>
      </div>
    </div>
  );
}
