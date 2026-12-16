import React, { useEffect, useState } from 'react';
import { useAuth } from '../auth/AuthContext';
import { ApiClientError } from '../api/http';
import type { SessionResponse, UserPreferencesDto } from '../types/common';

export function ProfilePage() {
  const { user, api, refreshProfile } = useAuth();
  const [firstName, setFirstName] = useState(user?.firstName || '');
  const [lastName, setLastName] = useState(user?.lastName || '');
  const [phoneNumber, setPhoneNumber] = useState(user?.phoneNumber || '');
  const [passwords, setPasswords] = useState({ currentPassword: '', newPassword: '' });
  const [prefs, setPrefs] = useState<UserPreferencesDto>({
    locale: 'en',
    timezone: 'UTC',
    notificationEmail: true,
    notificationInApp: true,
    notificationTypes: {},
    theme: 'LIGHT',
  });
  const [sessions, setSessions] = useState<SessionResponse[]>([]);
  const [message, setMessage] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    void (async () => {
      try {
        const [p, s] = await Promise.all([api.auth.getPreferences(), api.auth.listSessions()]);
        setPrefs(p);
        setSessions(s);
      } catch {
        // Ignore if not loaded
      }
    })();
  }, [api]);

  const saveProfile = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    setMessage(null);
    try {
      await api.auth.updateMe({ firstName, lastName, phoneNumber });
      await refreshProfile();
      setMessage('Profile updated');
    } catch (err) {
      setError(err instanceof ApiClientError ? err.message : 'Update failed');
    }
  };

  const changePwd = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    setMessage(null);
    try {
      await api.auth.changePassword(passwords);
      setPasswords({ currentPassword: '', newPassword: '' });
      setMessage('Password changed and active sessions revoked');
    } catch (err) {
      setError(err instanceof ApiClientError ? err.message : 'Password change failed');
    }
  };

  const savePrefs = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    try {
      const updated = await api.auth.updatePreferences(prefs);
      setPrefs(updated);
      setMessage('Preferences saved');
    } catch (err) {
      setError(err instanceof ApiClientError ? err.message : 'Failed to save preferences');
    }
  };

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 16 }}>
      {message && <div className="lx-alert lx-alert-success">{message}</div>}
      {error && <div className="lx-alert lx-alert-error">{error}</div>}

      <div className="lx-grid-2">
        <form className="lx-card" onSubmit={saveProfile} style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
          <h3 style={{ margin: 0 }}>My Profile</h3>
          <div>
            <label className="lx-label">First Name</label>
            <input className="lx-input" value={firstName} onChange={(e) => setFirstName(e.target.value)} required />
          </div>
          <div>
            <label className="lx-label">Last Name</label>
            <input className="lx-input" value={lastName} onChange={(e) => setLastName(e.target.value)} required />
          </div>
          <div>
            <label className="lx-label">Phone Number</label>
            <input className="lx-input" value={phoneNumber} onChange={(e) => setPhoneNumber(e.target.value)} />
          </div>
          <button type="submit" className="lx-btn lx-btn-primary">Save Profile</button>
        </form>

        <form className="lx-card" onSubmit={changePwd} style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
          <h3 style={{ margin: 0 }}>Change Password</h3>
          <div>
            <label className="lx-label">Current Password</label>
            <input type="password" className="lx-input" value={passwords.currentPassword} onChange={(e) => setPasswords({ ...passwords, currentPassword: e.target.value })} required />
          </div>
          <div>
            <label className="lx-label">New Password</label>
            <input type="password" className="lx-input" value={passwords.newPassword} onChange={(e) => setPasswords({ ...passwords, newPassword: e.target.value })} required />
          </div>
          <button type="submit" className="lx-btn lx-btn-primary">Update Password</button>
        </form>
      </div>

      <div className="lx-grid-2">
        <form className="lx-card" onSubmit={savePrefs} style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
          <h3 style={{ margin: 0 }}>Preferences</h3>
          <div>
            <label className="lx-label">Locale / Timezone</label>
            <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 8 }}>
              <input className="lx-input" value={prefs.locale} onChange={(e) => setPrefs({ ...prefs, locale: e.target.value })} />
              <input className="lx-input" value={prefs.timezone} onChange={(e) => setPrefs({ ...prefs, timezone: e.target.value })} />
            </div>
          </div>
          <label style={{ display: 'flex', gap: 8, alignItems: 'center', fontSize: 13 }}>
            <input type="checkbox" checked={prefs.notificationEmail} onChange={(e) => setPrefs({ ...prefs, notificationEmail: e.target.checked })} />
            Email Notifications
          </label>
          <label style={{ display: 'flex', gap: 8, alignItems: 'center', fontSize: 13 }}>
            <input type="checkbox" checked={prefs.notificationInApp} onChange={(e) => setPrefs({ ...prefs, notificationInApp: e.target.checked })} />
            In-App Notifications
          </label>
          <button type="submit" className="lx-btn lx-btn-outline">Save Preferences</button>
        </form>

        <div className="lx-card">
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 12 }}>
            <h3 style={{ margin: 0 }}>Active Sessions ({sessions.length})</h3>
            <button
              type="button"
              className="lx-btn lx-btn-danger"
              onClick={async () => {
                await api.auth.revokeAllSessions();
                setSessions([]);
              }}
            >
              Revoke All
            </button>
          </div>
          <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
            {sessions.map((s) => (
              <div key={s.id} style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', borderBottom: '1px solid #f1f5f9', paddingBottom: 6 }}>
                <div>
                  <div style={{ fontSize: 13, fontWeight: 600 }}>{s.deviceLabel || 'Session'}</div>
                  <div className="lx-muted" style={{ fontSize: 11 }}>Expires {new Date(s.expiresAt).toLocaleString()}</div>
                </div>
                <button
                  type="button"
                  className="lx-btn lx-btn-outline"
                  onClick={async () => {
                    await api.auth.revokeSession(s.id);
                    setSessions((prev) => prev.filter((item) => item.id !== s.id));
                  }}
                >
                  Revoke
                </button>
              </div>
            ))}
          </div>
        </div>
      </div>
    </div>
  );
}
