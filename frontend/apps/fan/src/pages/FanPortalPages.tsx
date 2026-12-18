import React, { useEffect, useState } from 'react';
import { useAuth } from '@leaguenex/shared';
import { CheckCircle2, Heart, Radio, ShieldCheck, Trophy, UserCheck, Vote } from 'lucide-react';

export function FanRegisterPage() {
  const { api } = useAuth();
  const [fullName, setFullName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [displayName, setDisplayName] = useState('');
  const [favoriteSport, setFavoriteSport] = useState('FOOTBALL');
  const [country, setCountry] = useState('');
  const [token, setToken] = useState<string | null>(null);
  const [verifyCode, setVerifyCode] = useState('');
  const [message, setMessage] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const handleRegister = async (e: React.FormEvent) => {
    e.preventDefault();
    setBusy(true);
    setError(null);
    setMessage(null);
    try {
      const res = await api.fanPortal.register({
        fullName,
        email,
        password,
        displayName: displayName || undefined,
        favoriteSport: favoriteSport || undefined,
        country: country || undefined,
      });
      const devToken = (res.verificationToken as string) || '';
      setToken(devToken);
      setVerifyCode(devToken);
      setMessage('Fan account created! Verify your email below to unlock voting & following.');
    } catch (err: any) {
      setError(err?.message || 'Registration failed');
    } finally {
      setBusy(false);
    }
  };

  const handleVerify = async (e: React.FormEvent) => {
    e.preventDefault();
    setBusy(true);
    setError(null);
    try {
      await api.fanPortal.verifyEmail({ token: verifyCode });
      setMessage('Email verified! You can now sign in.');
    } catch (err: any) {
      setError(err?.message || 'Verification failed');
    } finally {
      setBusy(false);
    }
  };

  return (
    <div style={{ maxWidth: 480, margin: '40px auto', padding: 24, background: '#fff', borderRadius: 12, boxShadow: '0 2px 12px rgba(0,0,0,0.08)' }}>
      <h2 style={{ marginTop: 0 }}>Fan Registration</h2>
      {message && <div style={{ padding: 10, background: '#ecfdf5', color: '#065f46', borderRadius: 8, marginBottom: 12 }}>{message}</div>}
      {error && <div style={{ padding: 10, background: '#fef2f2', color: '#991b1b', borderRadius: 8, marginBottom: 12 }}>{error}</div>}
      <form onSubmit={handleRegister} style={{ display: 'grid', gap: 10 }}>
        <input required placeholder="Full Name" value={fullName} onChange={(e) => setFullName(e.target.value)} style={{ padding: 10, borderRadius: 6, border: '1px solid #d1d5db' }} />
        <input required type="email" placeholder="Email" value={email} onChange={(e) => setEmail(e.target.value)} style={{ padding: 10, borderRadius: 6, border: '1px solid #d1d5db' }} />
        <input required type="password" placeholder="Password (min 8 chars)" value={password} onChange={(e) => setPassword(e.target.value)} style={{ padding: 10, borderRadius: 6, border: '1px solid #d1d5db' }} />
        <input placeholder="Display Name (optional)" value={displayName} onChange={(e) => setDisplayName(e.target.value)} style={{ padding: 10, borderRadius: 6, border: '1px solid #d1d5db' }} />
        <input placeholder="Favorite Sport (e.g. FOOTBALL, CRICKET)" value={favoriteSport} onChange={(e) => setFavoriteSport(e.target.value)} style={{ padding: 10, borderRadius: 6, border: '1px solid #d1d5db' }} />
        <input placeholder="Country" value={country} onChange={(e) => setCountry(e.target.value)} style={{ padding: 10, borderRadius: 6, border: '1px solid #d1d5db' }} />
        <button disabled={busy} type="submit" style={{ padding: 10, borderRadius: 6, border: 'none', background: '#7c3aed', color: '#fff', fontWeight: 600, cursor: 'pointer' }}>
          {busy ? 'Creating...' : 'Create Fan Account'}
        </button>
      </form>
      <hr style={{ margin: '20px 0' }} />
      <form onSubmit={handleVerify} style={{ display: 'grid', gap: 10 }}>
        <div style={{ fontSize: 13, color: '#4b5563' }}>Email Verification Token {token ? `(dev token prefilled)` : ''}</div>
        <input required placeholder="Verification Token" value={verifyCode} onChange={(e) => setVerifyCode(e.target.value)} style={{ padding: 10, borderRadius: 6, border: '1px solid #d1d5db' }} />
        <button disabled={busy} type="submit" style={{ padding: 10, borderRadius: 6, border: '1px solid #7c3aed', background: '#fff', color: '#7c3aed', fontWeight: 600, cursor: 'pointer' }}>
          Verify Email
        </button>
      </form>
    </div>
  );
}

export function FanDashboardPage() {
  const { user, api } = useAuth();
  const [data, setData] = useState<Record<string, unknown> | null>(null);
  const [publicMatches, setPublicMatches] = useState<any[]>([]);
  const [publicPolls, setPublicPolls] = useState<any[]>([]);
  const [announcements, setAnnouncements] = useState<any[]>([]);

  useEffect(() => {
    if (user) {
      api.fanPortal.getDashboard().then(setData).catch(() => {});
    }
    api.fanPortal.listPublicMatches({ size: 5 }).then((r: any) => setPublicMatches((r.content as any[]) || [])).catch(() => {});
    api.fanPortal.listPublicPolls({ status: 'OPEN', size: 5 }).then((r: any) => setPublicPolls((r.content as any[]) || [])).catch(() => {});
    api.fanPortal.listPublicAnnouncements({ size: 5 }).then((r: any) => setAnnouncements((r.content as any[]) || [])).catch(() => {});
  }, [user]);

  const follows = (data?.follows as any[]) || [];

  return (
    <div style={{ display: 'grid', gap: 20 }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
        <div>
          <h2 style={{ margin: 0 }}>Fan Hub</h2>
          <p style={{ margin: '4px 0 0', color: '#6b7280' }}>Live scores, community polls, and your followed clubs, teams & athletes.</p>
        </div>
        {user && (
          <div style={{ display: 'flex', alignItems: 'center', gap: 8, padding: '6px 12px', background: '#f5f3ff', color: '#6d28d9', borderRadius: 999, fontSize: 13, fontWeight: 600 }}>
            <UserCheck size={16} /> {(data?.profile as any)?.displayName || user.email}
          </div>
        )}
      </div>

      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))', gap: 16 }}>
        <div style={{ padding: 16, background: '#fff', borderRadius: 10, border: '1px solid #e5e7eb' }}>
          <div style={{ fontSize: 12, color: '#6b7280' }}>Followed Entities</div>
          <div style={{ fontSize: 28, fontWeight: 700, marginTop: 4 }}>{follows.length}</div>
        </div>
        <div style={{ padding: 16, background: '#fff', borderRadius: 10, border: '1px solid #e5e7eb' }}>
          <div style={{ fontSize: 12, color: '#6b7280' }}>Open Polls</div>
          <div style={{ fontSize: 28, fontWeight: 700, marginTop: 4 }}>{publicPolls.length}</div>
        </div>
        <div style={{ padding: 16, background: '#fff', borderRadius: 10, border: '1px solid #e5e7eb' }}>
          <div style={{ fontSize: 12, color: '#6b7280' }}>Recent / Live Matches</div>
          <div style={{ fontSize: 28, fontWeight: 700, marginTop: 4 }}>{publicMatches.length}</div>
        </div>
      </div>

      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(320px, 1fr))', gap: 16 }}>
        <div style={{ padding: 16, background: '#fff', borderRadius: 10, border: '1px solid #e5e7eb' }}>
          <h3 style={{ marginTop: 0, display: 'flex', alignItems: 'center', gap: 8 }}><Radio size={18} /> Match Centre Highlights</h3>
          {publicMatches.length === 0 ? <p style={{ color: '#6b7280' }}>No matches available.</p> : publicMatches.map((m) => (
            <div key={m.id} style={{ padding: '8px 0', borderBottom: '1px solid #f3f4f6', display: 'flex', justifyContent: 'space-between' }}>
              <span>{m.homeTeamName || 'Home'} vs {m.awayTeamName || 'Away'}</span>
              <strong>{m.homeScore ?? '-'} : {m.awayScore ?? '-'} ({m.status})</strong>
            </div>
          ))}
        </div>

        <div style={{ padding: 16, background: '#fff', borderRadius: 10, border: '1px solid #e5e7eb' }}>
          <h3 style={{ marginTop: 0, display: 'flex', alignItems: 'center', gap: 8 }}><Trophy size={18} /> League Announcements</h3>
          {announcements.length === 0 ? <p style={{ color: '#6b7280' }}>No announcements.</p> : announcements.map((a) => (
            <div key={a.id} style={{ padding: '8px 0', borderBottom: '1px solid #f3f4f6' }}>
              <div style={{ fontWeight: 600 }}>{a.title}</div>
              <div style={{ fontSize: 13, color: '#4b5563' }}>{a.body}</div>
            </div>
          ))}
        </div>
      </div>
    </div>
  );
}

export function FanMatchCentrePage() {
  const { api } = useAuth();
  const [matches, setMatches] = useState<any[]>([]);
  const [statusFilter, setStatusFilter] = useState('');
  const [selected, setSelected] = useState<Record<string, unknown> | null>(null);

  const load = () => {
    api.fanPortal.listPublicMatches({ status: statusFilter || undefined, size: 20 })
      .then((r: any) => setMatches((r.content as any[]) || []))
      .catch(() => {});
  };

  useEffect(() => { load(); }, [statusFilter]);

  const openDetail = (id: string) => {
    api.fanPortal.getPublicMatchDetail(id).then(setSelected).catch(() => {});
  };

  return (
    <div style={{ display: 'grid', gap: 16 }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
        <h2 style={{ margin: 0 }}>Match Centre</h2>
        <select value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)} style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }}>
          <option value="">All Statuses</option>
          <option value="LIVE">LIVE</option>
          <option value="SCHEDULED">SCHEDULED</option>
          <option value="COMPLETED">COMPLETED</option>
        </select>
      </div>

      <div style={{ display: 'grid', gap: 10 }}>
        {matches.map((m) => (
          <div key={m.id} onClick={() => openDetail(m.id)} style={{ padding: 14, background: '#fff', borderRadius: 10, border: '1px solid #e5e7eb', cursor: 'pointer', display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <div>
              <div style={{ fontWeight: 600 }}>{m.homeTeamName || 'Home'} vs {m.awayTeamName || 'Away'}</div>
              <div style={{ fontSize: 12, color: '#6b7280' }}>{m.competitionName || 'Competition'} • {m.status}</div>
            </div>
            <div style={{ fontSize: 20, fontWeight: 700 }}>{m.homeScore ?? '-'} : {m.awayScore ?? '-'}</div>
          </div>
        ))}
      </div>

      {selected && (
        <div style={{ padding: 16, background: '#f9fafb', borderRadius: 10, border: '1px solid #d1d5db' }}>
          <div style={{ display: 'flex', justifyContent: 'space-between' }}>
            <h3 style={{ marginTop: 0 }}>Match Details</h3>
            <button onClick={() => setSelected(null)} style={{ border: 'none', background: 'transparent', cursor: 'pointer', fontWeight: 600 }}>Close</button>
          </div>
          <pre style={{ fontSize: 12, overflowX: 'auto' }}>{JSON.stringify(selected, null, 2)}</pre>
        </div>
      )}
    </div>
  );
}

export function FanPollsPage() {
  const { user, api } = useAuth();
  const [polls, setPolls] = useState<any[]>([]);
  const [selectedPoll, setSelectedPoll] = useState<any | null>(null);
  const [msg, setMsg] = useState<string | null>(null);

  const load = () => {
    api.fanPortal.listPublicPolls({ size: 20 }).then((r: any) => setPolls((r.content as any[]) || [])).catch(() => {});
  };

  useEffect(() => { load(); }, []);

  const openPoll = (pollId: string) => {
    api.fanPortal.getPublicPoll(pollId).then(setSelectedPoll).catch(() => {});
  };

  const vote = async (pollId: string, optionId: string, questionId?: string) => {
    setMsg(null);
    try {
      await api.fanPortal.votePoll(pollId, { optionId, questionId });
      setMsg('Vote recorded!');
      openPoll(pollId);
    } catch (err: any) {
      setMsg(err?.message || 'Vote failed');
    }
  };

  return (
    <div style={{ display: 'grid', gap: 16 }}>
      <h2 style={{ margin: 0 }}>Fan Polls</h2>
      {msg && <div style={{ padding: 10, background: '#eff6ff', color: '#1e40af', borderRadius: 8 }}>{msg}</div>}
      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(280px, 1fr))', gap: 12 }}>
        {polls.map((p) => (
          <div key={p.id} style={{ padding: 14, background: '#fff', borderRadius: 10, border: '1px solid #e5e7eb' }}>
            <div style={{ fontWeight: 600 }}>{p.title}</div>
            <div style={{ fontSize: 12, color: '#6b7280', margin: '4px 0 10px' }}>Status: {p.status}</div>
            <button onClick={() => openPoll(p.id)} style={{ padding: '6px 12px', borderRadius: 6, border: 'none', background: '#7c3aed', color: '#fff', cursor: 'pointer', display: 'inline-flex', alignItems: 'center', gap: 6 }}>
              <Vote size={14} /> View & Vote
            </button>
          </div>
        ))}
      </div>

      {selectedPoll && (
        <div style={{ padding: 16, background: '#fff', borderRadius: 10, border: '1px solid #d1d5db' }}>
          <h3 style={{ marginTop: 0 }}>{selectedPoll.title}</h3>
          <p style={{ color: '#4b5563' }}>{selectedPoll.description}</p>
          {((selectedPoll.questions as any[]) || []).map((q) => (
            <div key={q.id} style={{ marginBottom: 14 }}>
              <div style={{ fontWeight: 600, marginBottom: 6 }}>{q.prompt}</div>
              <div style={{ display: 'grid', gap: 6 }}>
                {((q.options as any[]) || []).map((o) => (
                  <button
                    key={o.id}
                    disabled={!user}
                    onClick={() => vote(selectedPoll.id, o.id, q.id)}
                    style={{ textAlign: 'left', padding: '8px 12px', borderRadius: 6, border: '1px solid #d1d5db', background: '#f9fafb', cursor: user ? 'pointer' : 'not-allowed', display: 'flex', justifyContent: 'space-between' }}
                  >
                    <span>{o.label}</span>
                    <strong>{o.voteCount ?? 0} votes</strong>
                  </button>
                ))}
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}

export function FanDirectoryPage() {
  const { user, api } = useAuth();
  const [tab, setTab] = useState<'competitions' | 'clubs' | 'teams' | 'athletes'>('clubs');
  const [items, setItems] = useState<any[]>([]);
  const [msg, setMsg] = useState<string | null>(null);

  useEffect(() => {
    const req =
      tab === 'competitions'
        ? api.fanPortal.listPublicCompetitions({ size: 25 })
        : tab === 'clubs'
        ? api.fanPortal.listPublicClubs({ size: 25 })
        : tab === 'teams'
        ? api.fanPortal.listPublicTeams({ size: 25 })
        : api.fanPortal.listPublicAthletes({ size: 25 });
    req.then((r: any) => setItems((r.content as any[]) || [])).catch(() => setItems([]));
  }, [tab]);

  const follow = async (id: string) => {
    const targetType = tab === 'clubs' ? 'CLUB' : tab === 'teams' ? 'TEAM' : 'ATHLETE';
    try {
      await api.fanPortal.followTarget({ targetType, targetId: id });
      setMsg(`Followed ${targetType.toLowerCase()}!`);
    } catch (err: any) {
      setMsg(err?.message || 'Follow failed');
    }
  };

  return (
    <div style={{ display: 'grid', gap: 16 }}>
      <h2 style={{ margin: 0 }}>Sports Directory</h2>
      {msg && <div style={{ padding: 10, background: '#ecfdf5', color: '#065f46', borderRadius: 8 }}>{msg}</div>}
      <div style={{ display: 'flex', gap: 8 }}>
        {(['clubs', 'teams', 'athletes', 'competitions'] as const).map((t) => (
          <button key={t} onClick={() => setTab(t)} style={{ padding: '8px 14px', borderRadius: 8, border: '1px solid #d1d5db', background: tab === t ? '#7c3aed' : '#fff', color: tab === t ? '#fff' : '#111827', cursor: 'pointer', textTransform: 'capitalize' }}>
            {t}
          </button>
        ))}
      </div>
      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(240px, 1fr))', gap: 12 }}>
        {items.map((item) => (
          <div key={item.id} style={{ padding: 14, background: '#fff', borderRadius: 10, border: '1px solid #e5e7eb', display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <div>
              <div style={{ fontWeight: 600 }}>{item.name || item.fullName}</div>
              <div style={{ fontSize: 12, color: '#6b7280' }}>{item.sport || item.country || item.position || ''}</div>
            </div>
            {user && tab !== 'competitions' && (
              <button onClick={() => follow(item.id)} style={{ padding: '6px 10px', borderRadius: 6, border: '1px solid #7c3aed', background: '#fff', color: '#7c3aed', cursor: 'pointer', display: 'inline-flex', alignItems: 'center', gap: 4 }}>
                <Heart size={14} /> Follow
              </button>
            )}
          </div>
        ))}
      </div>
    </div>
  );
}

export function FanProfilePage() {
  const { api } = useAuth();
  const [profile, setProfile] = useState<any>({});
  const [currentPassword, setCurrentPassword] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [msg, setMsg] = useState<string | null>(null);

  useEffect(() => {
    api.fanPortal.getProfile().then(setProfile).catch(() => {});
  }, []);

  const saveProfile = async (e: React.FormEvent) => {
    e.preventDefault();
    await api.fanPortal.updateProfile({
      fullName: profile.fullName,
      displayName: profile.displayName,
      favoriteSport: profile.favoriteSport,
      country: profile.country,
      bio: profile.bio,
    });
    setMsg('Profile updated.');
  };

  const changePassword = async (e: React.FormEvent) => {
    e.preventDefault();
    await api.fanPortal.changePassword({ currentPassword, newPassword });
    setCurrentPassword('');
    setNewPassword('');
    setMsg('Password changed.');
  };

  return (
    <div style={{ display: 'grid', gap: 20, maxWidth: 560 }}>
      <h2 style={{ margin: 0, display: 'flex', alignItems: 'center', gap: 8 }}><ShieldCheck size={20} /> Fan Profile</h2>
      {msg && <div style={{ padding: 10, background: '#ecfdf5', color: '#065f46', borderRadius: 8 }}><CheckCircle2 size={14} /> {msg}</div>}
      <form onSubmit={saveProfile} style={{ display: 'grid', gap: 10, padding: 16, background: '#fff', borderRadius: 10, border: '1px solid #e5e7eb' }}>
        <input placeholder="Full Name" value={profile.fullName || ''} onChange={(e) => setProfile({ ...profile, fullName: e.target.value })} style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }} />
        <input placeholder="Display Name" value={profile.displayName || ''} onChange={(e) => setProfile({ ...profile, displayName: e.target.value })} style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }} />
        <input placeholder="Favorite Sport" value={profile.favoriteSport || ''} onChange={(e) => setProfile({ ...profile, favoriteSport: e.target.value })} style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }} />
        <input placeholder="Country" value={profile.country || ''} onChange={(e) => setProfile({ ...profile, country: e.target.value })} style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }} />
        <textarea placeholder="Bio" value={profile.bio || ''} onChange={(e) => setProfile({ ...profile, bio: e.target.value })} style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }} />
        <button type="submit" style={{ padding: 10, borderRadius: 6, border: 'none', background: '#7c3aed', color: '#fff', fontWeight: 600, cursor: 'pointer' }}>Save Profile</button>
      </form>

      <form onSubmit={changePassword} style={{ display: 'grid', gap: 10, padding: 16, background: '#fff', borderRadius: 10, border: '1px solid #e5e7eb' }}>
        <h3 style={{ margin: 0 }}>Change Password</h3>
        <input type="password" required placeholder="Current Password" value={currentPassword} onChange={(e) => setCurrentPassword(e.target.value)} style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }} />
        <input type="password" required placeholder="New Password" value={newPassword} onChange={(e) => setNewPassword(e.target.value)} style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }} />
        <button type="submit" style={{ padding: 10, borderRadius: 6, border: '1px solid #7c3aed', background: '#fff', color: '#7c3aed', fontWeight: 600, cursor: 'pointer' }}>Update Password</button>
      </form>
    </div>
  );
}
