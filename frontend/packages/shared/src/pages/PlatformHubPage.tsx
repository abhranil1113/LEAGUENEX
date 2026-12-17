import React, { useCallback, useEffect, useState } from 'react';
import { useAuth } from '../auth/AuthContext';
import { DataTable, StatusBadge } from '../ui/components';
import type { GenericRecord } from '../types/common';

type HubSection = 'FAN' | 'MERCH' | 'MEDIA' | 'FINANCE' | 'ACADEMY' | 'LOGISTICS' | 'OPS' | 'FANTASY' | 'ML' | 'PROFILE';

export function PlatformHubPage() {
  const { api, hasPermission } = useAuth();
  const [section, setSection] = useState<HubSection>('FAN');
  const [posts, setPosts] = useState<GenericRecord[]>([]);
  const [products, setProducts] = useState<GenericRecord[]>([]);
  const [orders, setOrders] = useState<GenericRecord[]>([]);
  const [news, setNews] = useState<GenericRecord[]>([]);
  const [assets, setAssets] = useState<GenericRecord[]>([]);
  const [budgets, setBudgets] = useState<GenericRecord[]>([]);
  const [expenses, setExpenses] = useState<GenericRecord[]>([]);
  const [programs, setPrograms] = useState<GenericRecord[]>([]);
  const [sessions, setSessions] = useState<GenericRecord[]>([]);
  const [equipment, setEquipment] = useState<GenericRecord[]>([]);
  const [travelPlans, setTravelPlans] = useState<GenericRecord[]>([]);
  const [volunteers, setVolunteers] = useState<GenericRecord[]>([]);
  const [refLeaderboard, setRefLeaderboard] = useState<GenericRecord[]>([]);
  const [mlRuns, setMlRuns] = useState<GenericRecord[]>([]);
  const [fanAnalytics, setFanAnalytics] = useState<GenericRecord | null>(null);
  const [merchAnalytics, setMerchAnalytics] = useState<GenericRecord | null>(null);
  const [userPrefs, setUserPrefs] = useState<GenericRecord | null>(null);

  const [postForm, setPostForm] = useState({ title: '', content: '' });
  const [bioInput, setBioInput] = useState('');
  const [langInput, setLangInput] = useState('en');
  const [msg, setMsg] = useState<string | null>(null);
  const [err, setErr] = useState<string | null>(null);

  const load = useCallback(async () => {
    setErr(null);
    try {
      const [p, pr, ord, n, as, prog, prefs] = await Promise.all([
        api.platform.listFanPosts().catch(() => []),
        api.platform.listProducts().catch(() => []),
        api.platform.listMerchOrders().catch(() => []),
        api.platform.listNews().catch(() => []),
        api.platform.listMediaAssets().catch(() => []),
        api.platform.listAcademyPrograms().catch(() => []),
        api.platform.getMyUserPreferences().catch(() => null),
      ]);
      setPosts(p || []);
      setProducts(pr || []);
      setOrders(ord || []);
      setNews(n || []);
      setAssets(as || []);
      setPrograms(prog || []);
      setUserPrefs(prefs);

      if (hasPermission('ANALYTICS_READ')) {
        const [runs, fa, ma, b, ex] = await Promise.all([
          api.platform.getModelStatus().catch(() => []),
          api.platform.getFanEngagementAnalytics().catch(() => null),
          api.platform.getMerchSalesAnalytics().catch(() => null),
          api.platform.listBudgets().catch(() => []),
          api.platform.listExpenses().catch(() => []),
        ]);
        setMlRuns(runs || []);
        setFanAnalytics(fa);
        setMerchAnalytics(ma);
        setBudgets(b || []);
        setExpenses(ex || []);
      }
      if (hasPermission('TEAM_READ')) {
        const [sess, eq, tr] = await Promise.all([
          api.platform.listTrainingSessions().catch(() => []),
          api.platform.listEquipment().catch(() => []),
          api.platform.listTravelPlans().catch(() => []),
        ]);
        setSessions(sess || []);
        setEquipment(eq || []);
        setTravelPlans(tr || []);
      }
      if (hasPermission('COMPETITION_MANAGE') || hasPermission('MATCH_READ')) {
        const [vol, refLb] = await Promise.all([
          api.platform.listVolunteers().catch(() => []),
          api.platform.getRefereeLeaderboard().catch(() => []),
        ]);
        setVolunteers(vol || []);
        setRefLeaderboard(refLb || []);
      }
    } catch (e) {
      setErr(e instanceof Error ? e.message : 'Unable to load platform section');
    }
  }, [api, hasPermission]);

  useEffect(() => {
    void load();
  }, [load]);

  const tabs: Array<{ id: HubSection; label: string; visible: boolean }> = [
    { id: 'FAN', label: 'Fan Engagement', visible: true },
    { id: 'MERCH', label: 'Merchandise', visible: true },
    { id: 'MEDIA', label: 'Media & News', visible: true },
    { id: 'FINANCE', label: 'Finance', visible: hasPermission('ANALYTICS_READ') || hasPermission('CLUB_WRITE') },
    { id: 'ACADEMY', label: 'Academy & Training', visible: true },
    { id: 'LOGISTICS', label: 'Equipment & Travel', visible: hasPermission('TEAM_READ') || hasPermission('CLUB_READ') },
    { id: 'OPS', label: 'Volunteers & Referees', visible: hasPermission('COMPETITION_MANAGE') || hasPermission('MATCH_READ') },
    { id: 'FANTASY', label: 'Fantasy', visible: true },
    { id: 'ML', label: 'ML Predictions & Analytics', visible: hasPermission('ANALYTICS_READ') },
    { id: 'PROFILE', label: 'My Profile & Security', visible: true },
  ];

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 16 }}>
      {msg && <div className="lx-alert lx-alert-success">{msg}</div>}
      {err && <div className="lx-alert lx-alert-error">{err}</div>}

      <div className="lx-filter-bar" style={{ flexWrap: 'wrap' }}>
        {tabs.filter((t) => t.visible).map((t) => (
          <button
            key={t.id}
            type="button"
            className={section === t.id ? 'lx-btn lx-btn-primary' : 'lx-btn lx-btn-outline'}
            onClick={() => setSection(t.id)}
          >
            {t.label}
          </button>
        ))}
      </div>

      {section === 'FAN' && (
        <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
          <h3 style={{ margin: 0 }}>Fan Community ({posts.length})</h3>
          <form
            onSubmit={async (e) => {
              e.preventDefault();
              await api.platform.createFanPost({ title: postForm.title, content: postForm.content });
              setPostForm({ title: '', content: '' });
              setMsg('Post created');
              await load();
            }}
            style={{ display: 'flex', flexDirection: 'column', gap: 6 }}
          >
            <input className="lx-input" placeholder="Title" value={postForm.title} onChange={(e) => setPostForm({ ...postForm, title: e.target.value })} />
            <textarea className="lx-textarea" rows={2} placeholder="Share update..." value={postForm.content} onChange={(e) => setPostForm({ ...postForm, content: e.target.value })} required />
            <button type="submit" className="lx-btn lx-btn-primary" style={{ alignSelf: 'flex-start' }}>Publish</button>
          </form>
          <DataTable
            rows={posts}
            keyExtractor={(r) => String(r.id)}
            columns={[
              { key: 'title', header: 'Post', render: (r) => <strong>{String(r.title || r.content)}</strong> },
              {
                key: 'like',
                header: 'Actions',
                render: (r) => (
                  <button type="button" className="lx-btn lx-btn-outline" onClick={() => void api.platform.toggleFanLike(String(r.id)).then(load)}>
                    Like / Unlike
                  </button>
                ),
              },
            ]}
          />
        </div>
      )}

      {section === 'MERCH' && (
        <div className="lx-grid-2">
          <div className="lx-card">
            <h3 style={{ marginTop: 0 }}>Products ({products.length})</h3>
            <DataTable
              rows={products}
              keyExtractor={(r) => String(r.id)}
              columns={[
                { key: 'name', header: 'Product', render: (r) => <strong>{String(r.name)}</strong> },
                { key: 'price', header: 'Price', render: (r) => String(r.base_price ?? r.basePrice ?? 0) },
              ]}
            />
          </div>
          <div className="lx-card">
            <h3 style={{ marginTop: 0 }}>My Merch Orders ({orders.length})</h3>
            <DataTable
              rows={orders}
              keyExtractor={(r) => String(r.id)}
              columns={[
                { key: 'id', header: 'Order', render: (r) => String(r.id).slice(0, 8) },
                { key: 'total', header: 'Total', render: (r) => String(r.total_amount ?? 0) },
                { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.status)} /> },
              ]}
            />
          </div>
        </div>
      )}

      {section === 'MEDIA' && (
        <div className="lx-grid-2">
          <div className="lx-card">
            <h3 style={{ marginTop: 0 }}>Published News ({news.length})</h3>
            <DataTable
              rows={news}
              keyExtractor={(r) => String(r.id)}
              columns={[
                { key: 'title', header: 'Headline', render: (r) => <strong>{String(r.title)}</strong> },
                { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.status)} /> },
              ]}
            />
          </div>
          <div className="lx-card">
            <h3 style={{ marginTop: 0 }}>Media Assets ({assets.length})</h3>
            <DataTable
              rows={assets}
              keyExtractor={(r) => String(r.id)}
              columns={[
                { key: 'title', header: 'Title', render: (r) => <strong>{String(r.title)}</strong> },
                { key: 'type', header: 'Type', render: (r) => String(r.media_type ?? '') },
              ]}
            />
          </div>
        </div>
      )}

      {section === 'FINANCE' && (
        <div className="lx-grid-2">
          <div className="lx-card">
            <h3 style={{ marginTop: 0 }}>Budgets ({budgets.length})</h3>
            <DataTable
              rows={budgets}
              keyExtractor={(r) => String(r.id)}
              columns={[
                { key: 'fy', header: 'Season/FY', render: (r) => String(r.fiscal_year ?? '') },
                { key: 'amt', header: 'Allocated', render: (r) => String(r.allocated_amount ?? 0) },
              ]}
            />
          </div>
          <div className="lx-card">
            <h3 style={{ marginTop: 0 }}>Expenses ({expenses.length})</h3>
            <DataTable
              rows={expenses}
              keyExtractor={(r) => String(r.id)}
              columns={[
                { key: 'cat', header: 'Category', render: (r) => String(r.category ?? '') },
                { key: 'amt', header: 'Amount', render: (r) => String(r.amount ?? 0) },
                { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.status)} /> },
              ]}
            />
          </div>
        </div>
      )}

      {section === 'ACADEMY' && (
        <div className="lx-grid-2">
          <div className="lx-card">
            <h3 style={{ marginTop: 0 }}>Academy Programs ({programs.length})</h3>
            <DataTable
              rows={programs}
              keyExtractor={(r) => String(r.id)}
              columns={[
                { key: 'name', header: 'Program', render: (r) => <strong>{String(r.name)}</strong> },
                { key: 'age', header: 'Age Group', render: (r) => String(r.age_group ?? '') },
              ]}
            />
          </div>
          <div className="lx-card">
            <h3 style={{ marginTop: 0 }}>Training Sessions ({sessions.length})</h3>
            <DataTable
              rows={sessions}
              keyExtractor={(r) => String(r.id)}
              columns={[
                { key: 'title', header: 'Session', render: (r) => <strong>{String(r.title)}</strong> },
                { key: 'loc', header: 'Location', render: (r) => String(r.location ?? '—') },
              ]}
            />
          </div>
        </div>
      )}

      {section === 'LOGISTICS' && (
        <div className="lx-grid-2">
          <div className="lx-card">
            <h3 style={{ marginTop: 0 }}>Equipment Inventory ({equipment.length})</h3>
            <DataTable
              rows={equipment}
              keyExtractor={(r) => String(r.id)}
              columns={[
                { key: 'name', header: 'Item', render: (r) => <strong>{String(r.name)}</strong> },
                { key: 'qty', header: 'Qty', render: (r) => String(r.quantity ?? 0) },
              ]}
            />
          </div>
          <div className="lx-card">
            <h3 style={{ marginTop: 0 }}>Travel Plans ({travelPlans.length})</h3>
            <DataTable
              rows={travelPlans}
              keyExtractor={(r) => String(r.id)}
              columns={[
                { key: 'dest', header: 'Destination', render: (r) => <strong>{String(r.destination)}</strong> },
                { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.status)} /> },
              ]}
            />
          </div>
        </div>
      )}

      {section === 'OPS' && (
        <div className="lx-grid-2">
          <div className="lx-card">
            <h3 style={{ marginTop: 0 }}>Volunteers ({volunteers.length})</h3>
            <DataTable
              rows={volunteers}
              keyExtractor={(r) => String(r.id)}
              columns={[
                { key: 'skills', header: 'Skills', render: (r) => String(r.skills ?? 'General') },
                { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.status)} /> },
              ]}
            />
          </div>
          <div className="lx-card">
            <h3 style={{ marginTop: 0 }}>Referee Leaderboard ({refLeaderboard.length})</h3>
            <DataTable
              rows={refLeaderboard}
              keyExtractor={(r, i) => String(r.referee_user_id || i)}
              columns={[
                { key: 'ref', header: 'Referee', render: (r) => String(r.referee_user_id ?? '').slice(0, 8) },
                { key: 'score', header: 'Avg Score', render: (r) => String(r.avg_score ?? 0) },
              ]}
            />
          </div>
        </div>
      )}

      {section === 'FANTASY' && (
        <div className="lx-card">
          <h3 style={{ marginTop: 0 }}>Fantasy Leagues</h3>
          <div className="lx-muted">Create or join competition fantasy leagues using the Fantasy APIs.</div>
        </div>
      )}

      {section === 'ML' && hasPermission('ANALYTICS_READ') && (
        <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
          <h3 style={{ margin: 0 }}>AI / ML Model Status & Cross-Module Analytics</h3>
          <div className="lx-muted" style={{ fontSize: 13 }}>
            Fan Engagement: {fanAnalytics ? JSON.stringify(fanAnalytics) : 'N/A'} | Merch Sales: {merchAnalytics ? JSON.stringify(merchAnalytics) : 'N/A'}
          </div>
          <DataTable
            rows={mlRuns}
            keyExtractor={(r) => String(r.id)}
            columns={[
              { key: 'algo', header: 'Algorithm', render: (r) => <strong>{String(r.algorithm_name || r.algorithmName)}</strong> },
              { key: 'prec', header: 'Precision', render: (r) => String(r.precision_score ?? 0) },
              { key: 'rec', header: 'Recall', render: (r) => String(r.recall_score ?? 0) },
              { key: 'f1', header: 'F1', render: (r) => String(r.f1_score ?? 0) },
              { key: 'champ', header: 'Champion', render: (r) => <StatusBadge status={r.is_champion ? 'CHAMPION' : 'CANDIDATE'} /> },
            ]}
          />
        </div>
      )}

      {section === 'PROFILE' && (
        <form
          className="lx-card"
          onSubmit={async (e) => {
            e.preventDefault();
            await api.platform.updateMyUserProfile({ bio: bioInput, preferredLanguage: langInput });
            setMsg('Profile enrichment saved');
            await load();
          }}
          style={{ display: 'flex', flexDirection: 'column', gap: 10 }}
        >
          <h3 style={{ margin: 0 }}>User Profile & Security Enrichment</h3>
          <div className="lx-muted" style={{ fontSize: 12 }}>Current Preferences: {userPrefs ? JSON.stringify(userPrefs) : 'Default'}</div>
          <input className="lx-input" placeholder="Bio" value={bioInput} onChange={(e) => setBioInput(e.target.value)} />
          <input className="lx-input" style={{ maxWidth: 160 }} placeholder="Language (en)" value={langInput} onChange={(e) => setLangInput(e.target.value)} />
          <button type="submit" className="lx-btn lx-btn-primary" style={{ alignSelf: 'flex-start' }}>Save Profile</button>
        </form>
      )}
    </div>
  );
}
