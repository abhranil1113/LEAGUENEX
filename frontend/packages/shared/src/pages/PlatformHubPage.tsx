import React, { useCallback, useEffect, useState } from 'react';
import { useAuth } from '../auth/AuthContext';
import { DataTable, StatusBadge } from '../ui/components';
import type { GenericRecord } from '../types/common';

export function PlatformHubPage() {
  const { api, hasPermission } = useAuth();
  const [posts, setPosts] = useState<GenericRecord[]>([]);
  const [products, setProducts] = useState<GenericRecord[]>([]);
  const [news, setNews] = useState<GenericRecord[]>([]);
  const [fantasyLeagues, setFantasyLeagues] = useState<GenericRecord[]>([]);
  const [mlRuns, setMlRuns] = useState<GenericRecord[]>([]);
  const [postForm, setPostForm] = useState({ title: '', content: '' });
  const [msg, setMsg] = useState<string | null>(null);
  const [err, setErr] = useState<string | null>(null);

  const load = useCallback(async () => {
    setErr(null);
    try {
      const [p, pr, n, fl] = await Promise.all([
        api.platform.listFanPosts().catch(() => []),
        api.platform.listProducts().catch(() => []),
        api.platform.listNews().catch(() => []),
        api.platform.listFantasyLeagues().catch(() => []),
      ]);
      setPosts(p || []);
      setProducts(pr || []);
      setNews(n || []);
      setFantasyLeagues(fl || []);
      if (hasPermission('ANALYTICS_READ')) {
        const runs = await api.expansions.listMlModelRuns().catch(() => []);
        setMlRuns(runs || []);
      }
    } catch (e) {
      setErr(e instanceof Error ? e.message : 'Unable to load platform hub');
    }
  }, [api, hasPermission]);

  useEffect(() => {
    void load();
  }, [load]);

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 16 }}>
      {msg && <div className="lx-alert lx-alert-success">{msg}</div>}
      {err && <div className="lx-alert lx-alert-error">{err}</div>}

      <div className="lx-grid-2">
        <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
          <h3 style={{ margin: 0 }}>Fan Community & Engagement ({posts.length})</h3>
          <form
            onSubmit={async (e) => {
              e.preventDefault();
              await api.platform.createFanPost({ title: postForm.title, content: postForm.content });
              setPostForm({ title: '', content: '' });
              setMsg('Fan post published');
              await load();
            }}
            style={{ display: 'flex', flexDirection: 'column', gap: 6 }}
          >
            <input className="lx-input" placeholder="Post title" value={postForm.title} onChange={(e) => setPostForm({ ...postForm, title: e.target.value })} />
            <textarea className="lx-textarea" rows={2} placeholder="Share match thoughts..." value={postForm.content} onChange={(e) => setPostForm({ ...postForm, content: e.target.value })} required />
            <button type="submit" className="lx-btn lx-btn-primary" style={{ alignSelf: 'flex-start' }}>Publish Post</button>
          </form>
          <DataTable
            rows={posts}
            keyExtractor={(r) => String(r.id)}
            columns={[
              { key: 'title', header: 'Post', render: (r) => <strong>{String(r.title || r.content)}</strong> },
              {
                key: 'like',
                header: 'Like',
                render: (r) => (
                  <button type="button" className="lx-btn lx-btn-outline" onClick={() => void api.platform.toggleFanLike('POST', String(r.id)).then(load)}>
                    Like
                  </button>
                ),
              },
            ]}
          />
        </div>

        <div className="lx-card">
          <h3 style={{ marginTop: 0 }}>League News & Merchandise ({news.length} news • {products.length} items)</h3>
          <DataTable
            rows={news}
            keyExtractor={(r) => String(r.id)}
            columns={[
              { key: 'title', header: 'Headline', render: (r) => <strong>{String(r.title)}</strong> },
              { key: 'cat', header: 'Category', render: (r) => String(r.category || '') },
              { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.status)} /> },
            ]}
          />
        </div>
      </div>

      <div className="lx-grid-2">
        <div className="lx-card">
          <h3 style={{ marginTop: 0 }}>Fantasy Leagues ({fantasyLeagues.length})</h3>
          <DataTable
            rows={fantasyLeagues}
            keyExtractor={(r) => String(r.id)}
            columns={[
              { key: 'name', header: 'League', render: (r) => <strong>{String(r.name)}</strong> },
              { key: 'vis', header: 'Visibility', render: (r) => <StatusBadge status={String(r.visibility)} /> },
            ]}
          />
        </div>

        {hasPermission('ANALYTICS_READ') && (
          <div className="lx-card">
            <h3 style={{ marginTop: 0 }}>AI / ML Model Evaluation ({mlRuns.length})</h3>
            <DataTable
              rows={mlRuns}
              keyExtractor={(r) => String(r.id)}
              columns={[
                { key: 'algo', header: 'Algorithm', render: (r) => <strong>{String(r.algorithm_name || r.algorithmName)}</strong> },
                { key: 'prec', header: 'Precision', render: (r) => String(r.precision_score ?? r.precisionScore ?? 0) },
                { key: 'rec', header: 'Recall', render: (r) => String(r.recall_score ?? r.recallScore ?? 0) },
                { key: 'champ', header: 'Champion', render: (r) => <StatusBadge status={r.is_champion || r.isChampion ? 'CHAMPION' : 'CANDIDATE'} /> },
              ]}
            />
          </div>
        )}
      </div>
    </div>
  );
}
