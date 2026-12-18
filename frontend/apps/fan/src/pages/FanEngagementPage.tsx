import React, { useEffect, useState } from 'react';
import { useAuth } from '@leaguenex/shared';
import { Award, MessageSquare, Trophy } from 'lucide-react';

export function FanEngagementPage() {
  const { user, api } = useAuth();
  const [loyalty, setLoyalty] = useState<Record<string, any> | null>(null);
  const [contests, setContests] = useState<any[]>([]);
  const [communities, setCommunities] = useState<any[]>([]);
  const [selectedCommunityId, setSelectedCommunityId] = useState('');
  const [posts, setPosts] = useState<any[]>([]);
  const [postTitle, setPostTitle] = useState('');
  const [postBody, setPostBody] = useState('');
  const [msg, setMsg] = useState<string | null>(null);

  useEffect(() => {
    if (user) api.fanEngagement.getMyLoyalty().then(setLoyalty).catch(() => {});
    api.fanEngagement.listContests().then(setContests).catch(() => {});
    api.fanEngagement.listCommunities().then(setCommunities).catch(() => {});
  }, [user]);

  useEffect(() => {
    if (selectedCommunityId) {
      api.fanEngagement.listCommunityPosts(selectedCommunityId).then(setPosts).catch(() => setPosts([]));
    }
  }, [selectedCommunityId]);

  const predict = async (contestId: string, winner: 'HOME' | 'AWAY' | 'DRAW') => {
    setMsg(null);
    try {
      await api.fanEngagement.submitPrediction(contestId, { predictedWinner: winner });
      setMsg('Prediction submitted!');
    } catch (e: any) {
      setMsg(e?.message || 'Prediction failed');
    }
  };

  const createPost = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!selectedCommunityId) return;
    await api.fanEngagement.createCommunityPost(selectedCommunityId, { title: postTitle, body: postBody });
    setPostTitle(''); setPostBody('');
    api.fanEngagement.listCommunityPosts(selectedCommunityId).then(setPosts).catch(() => {});
  };

  return (
    <div style={{ display: 'grid', gap: 20 }}>
      <h2 style={{ margin: 0, display: 'flex', alignItems: 'center', gap: 8 }}><Award size={20} /> Fan Loyalty, Contests & Communities</h2>
      {msg && <div style={{ padding: 10, background: '#ecfdf5', color: '#065f46', borderRadius: 8 }}>{msg}</div>}

      {loyalty && (
        <div style={{ padding: 16, background: '#fff', borderRadius: 10, border: '1px solid #e5e7eb', display: 'flex', gap: 24 }}>
          <div><div style={{ fontSize: 12, color: '#6b7280' }}>Loyalty Balance</div><div style={{ fontSize: 24, fontWeight: 700 }}>{loyalty.account?.points_balance ?? 0} pts</div></div>
          <div><div style={{ fontSize: 12, color: '#6b7280' }}>Tier</div><div style={{ fontSize: 24, fontWeight: 700 }}>{loyalty.account?.tier ?? 'BRONZE'}</div></div>
        </div>
      )}

      <div style={{ padding: 16, background: '#fff', borderRadius: 10, border: '1px solid #e5e7eb' }}>
        <h3 style={{ marginTop: 0, display: 'flex', alignItems: 'center', gap: 8 }}><Trophy size={18} /> Prediction Contests</h3>
        {contests.length === 0 ? <p style={{ color: '#6b7280' }}>No prediction contests open.</p> : contests.map((c) => (
          <div key={c.id} style={{ padding: '8px 0', borderBottom: '1px solid #f3f4f6', display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <div><strong>{c.title}</strong> • {c.points_reward} pts</div>
            {user && c.status === 'OPEN' && (
              <div style={{ display: 'flex', gap: 6 }}>
                <button onClick={() => predict(c.id, 'HOME')} style={{ padding: '4px 8px', borderRadius: 4, border: '1px solid #d1d5db', cursor: 'pointer' }}>Home</button>
                <button onClick={() => predict(c.id, 'DRAW')} style={{ padding: '4px 8px', borderRadius: 4, border: '1px solid #d1d5db', cursor: 'pointer' }}>Draw</button>
                <button onClick={() => predict(c.id, 'AWAY')} style={{ padding: '4px 8px', borderRadius: 4, border: '1px solid #d1d5db', cursor: 'pointer' }}>Away</button>
              </div>
            )}
          </div>
        ))}
      </div>

      <div style={{ padding: 16, background: '#fff', borderRadius: 10, border: '1px solid #e5e7eb', display: 'grid', gap: 10 }}>
        <h3 style={{ margin: 0, display: 'flex', alignItems: 'center', gap: 8 }}><MessageSquare size={18} /> Fan Communities</h3>
        <select value={selectedCommunityId} onChange={(e) => setSelectedCommunityId(e.target.value)} style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }}>
          <option value="">Select a community...</option>
          {communities.map((cm) => <option key={cm.id} value={cm.id}>{cm.name}</option>)}
        </select>
        {selectedCommunityId && user && (
          <form onSubmit={createPost} style={{ display: 'grid', gap: 8 }}>
            <input required placeholder="Post Title" value={postTitle} onChange={(e) => setPostTitle(e.target.value)} style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }} />
            <textarea required placeholder="Share your thoughts..." value={postBody} onChange={(e) => setPostBody(e.target.value)} style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }} />
            <button type="submit" style={{ padding: '8px 14px', borderRadius: 6, border: 'none', background: '#7c3aed', color: '#fff', fontWeight: 600, cursor: 'pointer' }}>Post</button>
          </form>
        )}
        {posts.map((p) => (
          <div key={p.id} style={{ padding: 10, background: '#f9fafb', borderRadius: 6 }}>
            <div style={{ fontWeight: 600 }}>{p.title}</div>
            <div style={{ fontSize: 13, color: '#4b5563' }}>{p.body}</div>
          </div>
        ))}
      </div>
    </div>
  );
}
