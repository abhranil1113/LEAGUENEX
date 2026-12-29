import React, { useEffect, useState } from 'react';
import { EnterpriseKpiCard, EnterprisePageHeader, EnterprisePanel, useAuth } from '@leaguenex/shared';
import { CheckCircle2, Heart, Radio, ShieldCheck, Trophy, UserCheck, Vote } from 'lucide-react';

export function FanRegisterPage() {
  const { api } = useAuth();
  const [firstName, setFirstName] = useState('');
  const [lastName, setLastName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [displayName, setDisplayName] = useState('');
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
        firstName,
        lastName,
        email,
        password,
        displayName: displayName || undefined,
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
        <input required placeholder="First Name" value={firstName} onChange={(e) => setFirstName(e.target.value)} style={{ padding: 10, borderRadius: 6, border: '1px solid #d1d5db' }} />
        <input required placeholder="Last Name" value={lastName} onChange={(e) => setLastName(e.target.value)} style={{ padding: 10, borderRadius: 6, border: '1px solid #d1d5db' }} />
        <input required type="email" placeholder="Email" value={email} onChange={(e) => setEmail(e.target.value)} style={{ padding: 10, borderRadius: 6, border: '1px solid #d1d5db' }} />
        <input required type="password" placeholder="Password (min 8 chars)" value={password} onChange={(e) => setPassword(e.target.value)} style={{ padding: 10, borderRadius: 6, border: '1px solid #d1d5db' }} />
        <input placeholder="Display Name (optional)" value={displayName} onChange={(e) => setDisplayName(e.target.value)} style={{ padding: 10, borderRadius: 6, border: '1px solid #d1d5db' }} />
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
    api.fanPortal.listPublicMatches({ size: 5 }).then((r: any) => setPublicMatches(Array.isArray(r) ? r : r?.content || [])).catch(() => {});
    api.fanPortal.listPublicPolls({ status: 'OPEN', size: 5 }).then((r: any) => setPublicPolls(Array.isArray(r) ? r : r?.content || [])).catch(() => {});
    api.fanPortal.listPublicAnnouncements({ size: 5 }).then((r: any) => setAnnouncements(Array.isArray(r) ? r : r?.content || [])).catch(() => {});
  }, [user]);

  const follows = (data?.follows as any[]) || [];

  return (
    <div style={{ display: 'grid', gap: 20 }}>
      <EnterprisePageHeader
        eyebrow="FAN PORTAL"
        title="Fan Operations Overview"
        subtitle="Live scores, community polls, and your followed clubs, teams & athletes."
        rightSlot={
          user && (
            <div style={{ display: 'inline-flex', alignItems: 'center', gap: 8, padding: '6px 12px', background: '#eff6ff', color: '#2563eb', borderRadius: 999, fontSize: 13, fontWeight: 600 }}>
              <UserCheck size={16} /> {(data?.profile as any)?.displayName || user.email}
            </div>
          )
        }
      />

      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))', gap: 16 }}>
        <EnterpriseKpiCard label="Followed Entities" value={follows.length} hint="Clubs, teams & athletes" icon={<Heart size={18} />} tone="blue" />
        <EnterpriseKpiCard label="Open Polls" value={publicPolls.length} hint="Active community votes" icon={<Vote size={18} />} tone="indigo" />
        <EnterpriseKpiCard label="Match Centre" value={publicMatches.length} hint="Recent & live fixtures" icon={<Radio size={18} />} tone="emerald" />
        <EnterpriseKpiCard label="Announcements" value={announcements.length} hint="Official league updates" icon={<Trophy size={18} />} tone="amber" />
      </div>

      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(320px, 1fr))', gap: 16 }}>
        <EnterprisePanel title="Match Centre Highlights">
          {publicMatches.length === 0 ? <p style={{ color: '#64748b' }}>No matches available.</p> : publicMatches.map((m) => (
            <div key={m.id} style={{ padding: '10px 0', borderBottom: '1px solid #f1f5f9', display: 'flex', justifyContent: 'space-between', fontSize: 13 }}>
              <span style={{ color: '#0f172a', fontWeight: 500 }}>{m.homeTeamName || 'Home'} vs {m.awayTeamName || 'Away'}</span>
              <strong style={{ color: '#2563eb' }}>{m.homeScore ?? '-'} : {m.awayScore ?? '-'} ({m.status})</strong>
            </div>
          ))}
        </EnterprisePanel>

        <EnterprisePanel title="League Announcements">
          {announcements.length === 0 ? <p style={{ color: '#64748b' }}>No announcements.</p> : announcements.map((a) => (
            <div key={a.id} style={{ padding: '10px 0', borderBottom: '1px solid #f1f5f9' }}>
              <div style={{ fontWeight: 600, color: '#0f172a', fontSize: 13 }}>{a.title}</div>
              <div style={{ fontSize: 12, color: '#64748b', marginTop: 2 }}>{a.body}</div>
            </div>
          ))}
        </EnterprisePanel>
      </div>
    </div>
  );
}

export function FanMatchCentrePage() {
  const { api } = useAuth();
  const [matches, setMatches] = useState<any[]>([]);
  const [statusFilter, setStatusFilter] = useState('');
  const [selected, setSelected] = useState<Record<string, unknown> | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [detailLoading, setDetailLoading] = useState(false);
  const [detailError, setDetailError] = useState<string | null>(null);

  const load = () => {
    setLoading(true);
    setError(null);
    api.fanPortal.listPublicMatches({ status: statusFilter || undefined, size: 20 })
      .then((r: any) => setMatches(Array.isArray(r) ? r : r?.content || []))
      .catch((err: any) => setError(err?.message || 'Failed to load matches'))
      .finally(() => setLoading(false));
  };

  useEffect(() => { load(); }, [statusFilter]);

  const openDetail = (id: string) => {
    if (detailLoading) return;
    setDetailLoading(true);
    setDetailError(null);
    api.fanPortal.getPublicMatchDetail(id)
      .then(setSelected)
      .catch((err: any) => setDetailError(err?.message || 'Failed to load match details'))
      .finally(() => setDetailLoading(false));
  };

  return (
    <div style={{ display: 'grid', gap: 16 }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
        <h2 style={{ margin: 0 }}>Match Centre</h2>
        <select value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)} style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }}>
          <option value="">All Statuses</option>
          <option value="IN_PROGRESS">LIVE / IN PROGRESS</option>
          <option value="HALFTIME">HALFTIME</option>
          <option value="NOT_STARTED">UPCOMING</option>
          <option value="COMPLETED">COMPLETED</option>
        </select>
      </div>

      {loading && <div style={{ padding: 14, background: '#f9fafb', borderRadius: 10 }}>Loading matches...</div>}
      {error && (
        <div style={{ padding: 14, background: '#fef2f2', color: '#991b1b', borderRadius: 10, display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
          <span>{error}</span>
          <button onClick={load} style={{ padding: '6px 12px', borderRadius: 6, border: '1px solid #fca5a5', background: '#fff', cursor: 'pointer' }}>Retry</button>
        </div>
      )}
      {!loading && !error && matches.length === 0 && (
        <div style={{ padding: 14, background: '#f9fafb', color: '#6b7280', borderRadius: 10 }}>No matches found.</div>
      )}
      {detailError && (
        <div style={{ padding: 12, background: '#fef2f2', color: '#991b1b', borderRadius: 8 }}>{detailError}</div>
      )}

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
          {(() => {
            const matchObj = (selected as any).match || selected;
            const eventsList = Array.isArray((selected as any).events) ? (selected as any).events : [];
            return (
              <div style={{ display: 'grid', gap: 12 }}>
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 8 }}>
                  <div>
                    <div style={{ fontSize: 16, fontWeight: 700 }}>
                      {matchObj.homeTeamName || 'Home'} vs {matchObj.awayTeamName || 'Away'}
                    </div>
                    <div style={{ fontSize: 13, color: '#4b5563' }}>
                      {matchObj.competitionName || 'Competition'}
                      {matchObj.venueName ? ` • ${matchObj.venueName}` : ''}
                      {matchObj.scheduledStart ? ` • ${new Date(matchObj.scheduledStart).toLocaleString()}` : ''}
                    </div>
                  </div>
                  <div style={{ textAlign: 'right' }}>
                    <div style={{ fontSize: 22, fontWeight: 700 }}>
                      {matchObj.homeScore ?? '-'} : {matchObj.awayScore ?? '-'}
                    </div>
                    <span style={{ fontSize: 12, fontWeight: 600, color: '#6d28d9' }}>{matchObj.status || 'SCHEDULED'}</span>
                  </div>
                </div>
                <div>
                  <h4 style={{ margin: '4px 0 8px', fontSize: 14 }}>Match Events</h4>
                  {eventsList.length === 0 ? (
                    <div style={{ fontSize: 13, color: '#6b7280' }}>No match events recorded yet.</div>
                  ) : (
                    <ul style={{ margin: 0, paddingLeft: 18, display: 'grid', gap: 4, fontSize: 13 }}>
                      {eventsList.map((ev: any, idx: number) => (
                        <li key={ev.id || idx}>
                          <strong>{ev.minute != null ? `${ev.minute}'` : ''}</strong> {ev.eventType || ev.type || 'Event'}
                          {ev.playerName ? ` — ${ev.playerName}` : ''}
                          {ev.description ? ` (${ev.description})` : ''}
                        </li>
                      ))}
                    </ul>
                  )}
                </div>
              </div>
            );
          })()}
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
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [voting, setVoting] = useState(false);

  const load = () => {
    setLoading(true);
    setError(null);
    api.fanPortal.listPublicPolls({ size: 20 })
      .then((r: any) => setPolls(Array.isArray(r) ? r : r?.content || []))
      .catch((err: any) => setError(err?.message || 'Failed to load polls'))
      .finally(() => setLoading(false));
  };

  useEffect(() => { load(); }, []);

  const openPoll = (pollId: string) => {
    api.fanPortal.getPublicPoll(pollId)
      .then(setSelectedPoll)
      .catch((err: any) => setMsg(err?.message || 'Failed to load poll details'));
  };

  const vote = async (pollId: string, optionId: string, questionId: string) => {
    if (voting) return;
    setVoting(true);
    setMsg(null);
    try {
      await api.fanPortal.votePoll(pollId, { optionId, questionId });
      setMsg('Vote recorded!');
      openPoll(pollId);
    } catch (err: any) {
      setMsg(err?.message || 'Vote failed');
    } finally {
      setVoting(false);
    }
  };

  return (
    <div style={{ display: 'grid', gap: 16 }}>
      <h2 style={{ margin: 0 }}>Fan Polls</h2>
      {loading && <div style={{ padding: 14, background: '#f9fafb', borderRadius: 10 }}>Loading polls...</div>}
      {error && (
        <div style={{ padding: 14, background: '#fef2f2', color: '#991b1b', borderRadius: 10, display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
          <span>{error}</span>
          <button onClick={load} style={{ padding: '6px 12px', borderRadius: 6, border: '1px solid #fca5a5', background: '#fff', cursor: 'pointer' }}>Retry</button>
        </div>
      )}
      {!loading && !error && polls.length === 0 && (
        <div style={{ padding: 14, background: '#f9fafb', color: '#6b7280', borderRadius: 10 }}>No polls available.</div>
      )}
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
          <h3 style={{ marginTop: 0 }}>{selectedPoll.poll?.title || selectedPoll.title}</h3>
          <p style={{ color: '#4b5563' }}>{selectedPoll.poll?.description || selectedPoll.description}</p>
          {((selectedPoll.questions as any[]) || []).map((q) => (
            <div key={q.id} style={{ marginBottom: 14 }}>
              <div style={{ fontWeight: 600, marginBottom: 6 }}>{q.question_text || q.prompt}</div>
              <div style={{ display: 'grid', gap: 6 }}>
                {((q.options as any[]) || []).map((o) => (
                  <button
                    key={o.id}
                    disabled={!user}
                    onClick={() => vote(selectedPoll.poll?.id || selectedPoll.id, o.id, q.id)}
                    style={{ textAlign: 'left', padding: '8px 12px', borderRadius: 6, border: '1px solid #d1d5db', background: '#f9fafb', cursor: user ? 'pointer' : 'not-allowed', display: 'flex', justifyContent: 'space-between' }}
                  >
                    <span>{o.option_text || o.label}</span>
                    <strong>{o.vote_count ?? o.voteCount ?? 0} votes</strong>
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
    req.then((r: any) => setItems(Array.isArray(r) ? r : r?.content || [])).catch(() => setItems([]));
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
