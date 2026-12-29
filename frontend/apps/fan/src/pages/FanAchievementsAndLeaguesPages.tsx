import React, { useEffect, useState } from 'react';
import { useAuth } from '@leaguenex/shared';
import { Award, Plus, Trophy, Users } from 'lucide-react';

export function FanAchievementsPage() {
  const { api } = useAuth();
  const [items, setItems] = useState<any[]>([]);
  const [timeline, setTimeline] = useState<any[]>([]);
  const [referrerId, setReferrerId] = useState('');
  const [referralCode, setReferralCode] = useState('');
  const [refMsg, setRefMsg] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);

  const loadAll = () => {
    api.fanPortal.listMyAchievements()
      .then((res) => setItems(Array.isArray(res) ? res : []))
      .catch(() => setItems([]))
      .finally(() => setLoading(false));
    api.fanPortal.getActivityTimeline()
      .then((res) => setTimeline(Array.isArray(res) ? res : []))
      .catch(() => setTimeline([]));
  };

  useEffect(() => {
    loadAll();
  }, []);

  const claim = async (e: React.FormEvent) => {
    e.preventDefault();
    setRefMsg(null);
    try {
      await api.fanPortal.claimReferral(referrerId.trim(), referralCode.trim());
      setReferrerId('');
      setReferralCode('');
      setRefMsg('Referral claimed!');
      loadAll();
    } catch (err: any) {
      setRefMsg(err?.response?.data?.message || err?.message || 'Referral claim failed');
    }
  };

  return (
    <div style={{ display: 'grid', gap: 16 }}>
      <h2 style={{ margin: 0, display: 'flex', alignItems: 'center', gap: 8 }}><Award size={20} /> My Achievements</h2>
      {loading ? <p>Loading achievements...</p> : items.length === 0 ? (
        <p style={{ color: '#6b7280' }}>No achievements configured yet.</p>
      ) : (
        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(260px, 1fr))', gap: 12 }}>
          {items.map((a) => (
            <div key={a.code} style={{ padding: 14, background: '#fff', borderRadius: 10, border: a.unlocked ? '1px solid #7c3aed' : '1px solid #e5e7eb', opacity: a.unlocked ? 1 : 0.7 }}>
              <div style={{ fontWeight: 700 }}>{a.name}</div>
              <div style={{ fontSize: 12, color: '#6b7280', margin: '4px 0' }}>{a.description}</div>
              <div style={{ fontSize: 12, fontWeight: 600, color: a.unlocked ? '#7c3aed' : '#94a3b8' }}>
                {a.unlocked ? `Unlocked • +${a.points_reward} pts` : `Locked • +${a.points_reward} pts`}
              </div>
            </div>
          ))}
        </div>
      )}

      <form onSubmit={claim} style={{ background: '#fff', padding: 14, borderRadius: 10, border: '1px solid #e5e7eb', display: 'flex', gap: 8, flexWrap: 'wrap', alignItems: 'center' }}>
        <strong style={{ fontSize: 13 }}>Claim Referral:</strong>
        <input value={referrerId} onChange={(e) => setReferrerId(e.target.value)} placeholder="Referrer User ID (UUID)" required style={{ padding: 6, borderRadius: 6, border: '1px solid #d1d5db' }} />
        <input value={referralCode} onChange={(e) => setReferralCode(e.target.value)} placeholder="Referral Code" required style={{ padding: 6, borderRadius: 6, border: '1px solid #d1d5db' }} />
        <button type="submit" style={{ padding: '6px 12px', borderRadius: 6, border: 'none', background: '#7c3aed', color: '#fff', fontWeight: 600, cursor: 'pointer' }}>Claim</button>
        {refMsg && <span style={{ fontSize: 12, color: '#5b21b6' }}>{refMsg}</span>}
      </form>

      <div style={{ background: '#fff', padding: 14, borderRadius: 10, border: '1px solid #e5e7eb' }}>
        <div style={{ fontWeight: 700, marginBottom: 8 }}>My Activity Timeline ({timeline.length})</div>
        {timeline.length === 0 ? <p style={{ color: '#6b7280', fontSize: 13 }}>No recent activity.</p> : timeline.map((ev, i) => (
          <div key={i} style={{ fontSize: 13, padding: '4px 0', borderBottom: '1px solid #f1f5f9' }}>
            <strong>{ev.activity_type}</strong>: {ev.reference} <span style={{ color: '#6b7280' }}>({ev.occurred_at})</span>
          </div>
        ))}
      </div>
    </div>
  );
}

export function PrivateFantasyLeaguesPage() {
  const { api } = useAuth();
  const [leagues, setLeagues] = useState<any[]>([]);
  const [name, setName] = useState('');
  const [joinId, setJoinId] = useState('');
  const [inviteCode, setInviteCode] = useState('');
  const [selectedLeague, setSelectedLeague] = useState<any | null>(null);
  const [members, setMembers] = useState<any[]>([]);
  const [leaderboard, setLeaderboard] = useState<any[]>([]);
  const [msg, setMsg] = useState<string | null>(null);

  const openDetails = async (league: any) => {
    setSelectedLeague(league);
    setMsg(null);
    try {
      const [m, lb] = await Promise.all([
        api.fanPortal.listPrivateLeagueMembers(league.id),
        api.fanPortal.getPrivateLeagueLeaderboard(league.id),
      ]);
      setMembers(Array.isArray(m) ? m : []);
      setLeaderboard(Array.isArray(lb) ? lb : []);
    } catch (err: any) {
      setMsg(err?.message || 'Failed to load league details');
    }
  };

  const load = () => {
    api.fanPortal.listMyPrivateLeagues().then((r) => setLeagues(Array.isArray(r) ? r : [])).catch(() => {});
  };

  useEffect(() => { load(); }, []);

  const create = async (e: React.FormEvent) => {
    e.preventDefault();
    setMsg(null);
    try {
      const res: any = await api.fanPortal.createPrivateLeague({ name, visibility: 'PRIVATE' });
      setName('');
      setMsg(`Created! Invite code: ${res.inviteCode}`);
      load();
    } catch (err: any) {
      setMsg(err?.message || 'Failed to create league');
    }
  };

  const join = async (e: React.FormEvent) => {
    e.preventDefault();
    setMsg(null);
    try {
      await api.fanPortal.joinPrivateLeague(joinId.trim(), inviteCode.trim());
      setJoinId('');
      setInviteCode('');
      setMsg('Joined league!');
      load();
    } catch (err: any) {
      setMsg(err?.message || 'Failed to join league');
    }
  };

  return (
    <div style={{ display: 'grid', gap: 16 }}>
      <h2 style={{ margin: 0, display: 'flex', alignItems: 'center', gap: 8 }}><Trophy size={20} /> Private Fantasy Leagues</h2>
      {msg && <div style={{ padding: 10, background: '#f3e8ff', color: '#5b21b6', borderRadius: 8 }}>{msg}</div>}

      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(280px, 1fr))', gap: 12 }}>
        <form onSubmit={create} style={{ background: '#fff', padding: 14, borderRadius: 10, border: '1px solid #e5e7eb', display: 'grid', gap: 8 }}>
          <div style={{ fontWeight: 600 }}>Create Private League</div>
          <input value={name} onChange={(e) => setName(e.target.value)} placeholder="League name" required style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }} />
          <button type="submit" style={{ padding: 8, borderRadius: 6, border: 'none', background: '#7c3aed', color: '#fff', fontWeight: 600, cursor: 'pointer', display: 'inline-flex', alignItems: 'center', justifyContent: 'center', gap: 6 }}>
            <Plus size={14} /> Create League
          </button>
        </form>

        <form onSubmit={join} style={{ background: '#fff', padding: 14, borderRadius: 10, border: '1px solid #e5e7eb', display: 'grid', gap: 8 }}>
          <div style={{ fontWeight: 600 }}>Join with Invite Code</div>
          <input value={joinId} onChange={(e) => setJoinId(e.target.value)} placeholder="League ID (UUID)" required style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }} />
          <input value={inviteCode} onChange={(e) => setInviteCode(e.target.value)} placeholder="Invite Code" required style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }} />
          <button type="submit" style={{ padding: 8, borderRadius: 6, border: '1px solid #7c3aed', background: '#fff', color: '#7c3aed', fontWeight: 600, cursor: 'pointer', display: 'inline-flex', alignItems: 'center', justifyContent: 'center', gap: 6 }}>
            <Users size={14} /> Join League
          </button>
        </form>
      </div>

      <div style={{ display: 'grid', gap: 10 }}>
        {leagues.map((l) => (
          <div key={l.id} style={{ padding: 14, background: '#fff', borderRadius: 10, border: '1px solid #e5e7eb', display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <div>
              <div style={{ fontWeight: 600 }}>{l.name}</div>
              <div style={{ fontSize: 12, color: '#6b7280' }}>{l.visibility} • Role: {l.my_role || 'PUBLIC'} • ID: {l.id}</div>
            </div>
            <div style={{ display: 'flex', gap: 8 }}>
              <button onClick={() => openDetails(l)} style={{ padding: '6px 12px', borderRadius: 6, border: '1px solid #7c3aed', background: '#fff', color: '#7c3aed', cursor: 'pointer' }}>
                Details
              </button>
              {l.my_role === 'OWNER' && (
                <button onClick={() => api.fanPortal.revokePrivateLeagueInvite(l.id).then(() => setMsg('Invite revoked')).catch((e: any) => setMsg(e?.message || 'Failed'))} style={{ padding: '6px 12px', borderRadius: 6, border: '1px solid #fde68a', background: '#fffbeb', color: '#92400e', cursor: 'pointer' }}>
                  Revoke Invite
                </button>
              )}
              {l.my_role === 'MEMBER' && (
                <button onClick={() => api.fanPortal.leavePrivateLeague(l.id).then(load)} style={{ padding: '6px 12px', borderRadius: 6, border: '1px solid #fecaca', background: '#fff', color: '#dc2626', cursor: 'pointer' }}>
                  Leave
                </button>
              )}
            </div>
          </div>
        ))}
      </div>

      {selectedLeague && (
        <div style={{ background: '#fff', padding: 16, borderRadius: 10, border: '1px solid #e5e7eb', display: 'grid', gap: 12 }}>
          <div style={{ fontWeight: 700 }}>{selectedLeague.name} — Members & Leaderboard</div>
          <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(260px, 1fr))', gap: 12 }}>
            <div>
              <div style={{ fontSize: 13, fontWeight: 600, marginBottom: 6 }}>Members ({members.length})</div>
              {members.map((m) => (
                <div key={m.user_id} style={{ display: 'flex', justifyContent: 'space-between', padding: '4px 0', fontSize: 13 }}>
                  <span>{m.first_name} {m.last_name} ({m.role})</span>
                  {selectedLeague.my_role === 'OWNER' && m.role !== 'OWNER' && (
                    <button onClick={() => api.fanPortal.removePrivateLeagueMember(selectedLeague.id, m.user_id).then(() => openDetails(selectedLeague))} style={{ border: 'none', background: 'none', color: '#dc2626', cursor: 'pointer', fontSize: 12 }}>Remove</button>
                  )}
                </div>
              ))}
            </div>
            <div>
              <div style={{ fontSize: 13, fontWeight: 600, marginBottom: 6 }}>Leaderboard</div>
              {leaderboard.map((row, idx) => (
                <div key={row.user_id} style={{ display: 'flex', justifyContent: 'space-between', padding: '4px 0', fontSize: 13 }}>
                  <span>#{idx + 1} {row.first_name} {row.last_name}</span>
                  <strong>{row.total_points} pts</strong>
                </div>
              ))}
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
