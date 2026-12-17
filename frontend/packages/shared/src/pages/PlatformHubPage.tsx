import React, { useCallback, useEffect, useState } from 'react';
import { useAuth } from '../auth/AuthContext';
import { DataTable, StatusBadge } from '../ui/components';
import type { GenericRecord } from '../types/common';

type HubSection =
  | 'FAN'
  | 'MERCH'
  | 'MEDIA'
  | 'FINANCE'
  | 'ACADEMY'
  | 'LOGISTICS'
  | 'OPS'
  | 'FANTASY'
  | 'EXPANSIONS'
  | 'ML'
  | 'PROFILE';

export function PlatformHubPage() {
  const { api, hasPermission } = useAuth();
  const [section, setSection] = useState<HubSection>('FAN');
  const [loading, setLoading] = useState(false);
  const [posts, setPosts] = useState<GenericRecord[]>([]);
  const [comments, setComments] = useState<GenericRecord[]>([]);
  const [pollDetail, setPollDetail] = useState<GenericRecord | null>(null);
  const [products, setProducts] = useState<GenericRecord[]>([]);
  const [variants, setVariants] = useState<GenericRecord[]>([]);
  const [orders, setOrders] = useState<GenericRecord[]>([]);
  const [selectedOrder, setSelectedOrder] = useState<GenericRecord | null>(null);
  const [news, setNews] = useState<GenericRecord[]>([]);
  const [assets, setAssets] = useState<GenericRecord[]>([]);
  const [streams, setStreams] = useState<GenericRecord[]>([]);
  const [budgets, setBudgets] = useState<GenericRecord[]>([]);
  const [expenses, setExpenses] = useState<GenericRecord[]>([]);
  const [prizes, setPrizes] = useState<GenericRecord[]>([]);
  const [salaries, setSalaries] = useState<GenericRecord[]>([]);
  const [programs, setPrograms] = useState<GenericRecord[]>([]);
  const [sessions, setSessions] = useState<GenericRecord[]>([]);
  const [attendance, setAttendance] = useState<GenericRecord[]>([]);
  const [fitnessHistory, setFitnessHistory] = useState<GenericRecord[]>([]);
  const [equipment, setEquipment] = useState<GenericRecord[]>([]);
  const [maintenance, setMaintenance] = useState<GenericRecord[]>([]);
  const [travelPlans, setTravelPlans] = useState<GenericRecord[]>([]);
  const [itinerary, setItinerary] = useState<GenericRecord | null>(null);
  const [volunteers, setVolunteers] = useState<GenericRecord[]>([]);
  const [refLeaderboard, setRefLeaderboard] = useState<GenericRecord[]>([]);
  const [refStats, setRefStats] = useState<GenericRecord | null>(null);
  const [fantasyLeaderboard, setFantasyLeaderboard] = useState<GenericRecord[]>([]);
  const [mlRuns, setMlRuns] = useState<GenericRecord[]>([]);
  const [matchPreds, setMatchPreds] = useState<GenericRecord[]>([]);
  const [athleteRisk, setAthleteRisk] = useState<GenericRecord | null>(null);
  const [fanAnalytics, setFanAnalytics] = useState<GenericRecord | null>(null);
  const [merchAnalytics, setMerchAnalytics] = useState<GenericRecord | null>(null);
  const [userPrefs, setUserPrefs] = useState<GenericRecord | null>(null);

  const [sponsors, setSponsors] = useState<GenericRecord[]>([]);
  const [scouting, setScouting] = useState<GenericRecord[]>([]);
  const [availability, setAvailability] = useState<GenericRecord[]>([]);
  const [ticketCats, setTicketCats] = useState<GenericRecord[]>([]);

  const [postForm, setPostForm] = useState({ title: '', content: '' });
  const [commentText, setCommentText] = useState('');
  const [selectedPostId, setSelectedPostId] = useState('');
  const [pollIdInput, setPollIdInput] = useState('');
  const [pollVoteOption, setPollVoteOption] = useState('YES');
  const [productForm, setProductForm] = useState({ organizationId: '', name: '', basePrice: '999' });
  const [matchIdInput, setMatchIdInput] = useState('');
  const [athleteIdInput, setAthleteIdInput] = useState('');
  const [clubIdInput, setClubIdInput] = useState('');
  const [venueIdInput, setVenueIdInput] = useState('');
  const [fantasyLeagueIdInput, setFantasyLeagueIdInput] = useState('');
  const [bioInput, setBioInput] = useState('');
  const [langInput, setLangInput] = useState('en');
  const [twoFactorEnabled, setTwoFactorEnabled] = useState(false);

  const [msg, setMsg] = useState<string | null>(null);
  const [err, setErr] = useState<string | null>(null);

  const load = useCallback(async () => {
    setLoading(true);
    setErr(null);
    try {
      const [p, pr, ord, n, as, prog, prefs, sp, sc, av] = await Promise.all([
        api.platform.listFanPosts(),
        api.platform.listProducts(),
        api.platform.listMerchOrders(),
        api.platform.listNews(),
        api.platform.listMediaAssets(),
        api.platform.listAcademyPrograms(),
        api.platform.getMyUserPreferences(),
        api.expansions.listSponsors().catch(() => []),
        api.expansions.listScoutingReports().catch(() => []),
        api.expansions.listMyOfficialAvailability().catch(() => []),
      ]);
      setPosts(p || []);
      setProducts(pr || []);
      setOrders(ord || []);
      setNews(n || []);
      setAssets(as || []);
      setPrograms(prog || []);
      setUserPrefs(prefs);
      setSponsors(sp || []);
      setScouting(sc || []);
      setAvailability(av || []);

      if (hasPermission('ANALYTICS_READ')) {
        const [runs, mlExp, fa, ma, b, ex, pz, sal] = await Promise.all([
          api.platform.getModelStatus(),
          api.expansions.listMlModelRuns(),
          api.platform.getFanEngagementAnalytics(),
          api.platform.getMerchSalesAnalytics(),
          api.platform.listBudgets(),
          api.platform.listExpenses(),
          api.platform.listPrizeDistributions(),
          api.platform.listSalaryPayments(),
        ]);
        setMlRuns(runs?.length ? runs : mlExp || []);
        setFanAnalytics(fa);
        setMerchAnalytics(ma);
        setBudgets(b || []);
        setExpenses(ex || []);
        setPrizes(pz || []);
        setSalaries(sal || []);
      }
      if (hasPermission('TEAM_READ')) {
        const [sess, eq, maint, tr] = await Promise.all([
          api.platform.listTrainingSessions(),
          api.platform.listEquipment(),
          api.platform.listEquipmentMaintenance(),
          api.platform.listTravelPlans(),
        ]);
        setSessions(sess || []);
        setEquipment(eq || []);
        setMaintenance(maint || []);
        setTravelPlans(tr || []);
      }
      if (hasPermission('COMPETITION_MANAGE') || hasPermission('MATCH_READ')) {
        const [vol, refLb] = await Promise.all([
          api.platform.listVolunteers(),
          api.platform.getRefereeLeaderboard(),
        ]);
        setVolunteers(vol || []);
        setRefLeaderboard(refLb || []);
      }
    } catch (e) {
      setErr(e instanceof Error ? e.message : 'Failed to load platform hub data');
    } finally {
      setLoading(false);
    }
  }, [api, hasPermission]);

  useEffect(() => {
    void load();
  }, [load]);

  const runAction = async (fn: () => Promise<unknown>, successMessage: string) => {
    setErr(null);
    setMsg(null);
    try {
      await fn();
      setMsg(successMessage);
      await load();
    } catch (e) {
      setErr(e instanceof Error ? e.message : 'Operation failed');
    }
  };

  const tabs: Array<{ id: HubSection; label: string; visible: boolean }> = [
    { id: 'FAN', label: 'Fan Engagement', visible: true },
    { id: 'MERCH', label: 'Merchandise', visible: true },
    { id: 'MEDIA', label: 'Media & News', visible: true },
    { id: 'FINANCE', label: 'Finance', visible: hasPermission('ANALYTICS_READ') || hasPermission('CLUB_WRITE') },
    { id: 'ACADEMY', label: 'Academy & Training', visible: true },
    { id: 'LOGISTICS', label: 'Equipment & Travel', visible: hasPermission('TEAM_READ') || hasPermission('CLUB_READ') },
    { id: 'OPS', label: 'Volunteers & Referees', visible: hasPermission('COMPETITION_MANAGE') || hasPermission('MATCH_READ') },
    { id: 'FANTASY', label: 'Fantasy', visible: true },
    { id: 'EXPANSIONS', label: 'Ticketing, Scoring & Ops', visible: true },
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
        <button type="button" className="lx-btn lx-btn-outline" onClick={() => void load()} disabled={loading}>
          {loading ? 'Refreshing...' : 'Refresh'}
        </button>
      </div>

      {section === 'FAN' && (
        <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
          <h3 style={{ margin: 0 }}>Fan Community & Polls ({posts.length})</h3>
          <form
            onSubmit={(e) => {
              e.preventDefault();
              void runAction(async () => {
                await api.platform.createFanPost({ title: postForm.title, content: postForm.content });
                setPostForm({ title: '', content: '' });
              }, 'Fan post published');
            }}
            style={{ display: 'flex', flexDirection: 'column', gap: 6 }}
          >
            <input className="lx-input" placeholder="Title" value={postForm.title} onChange={(e) => setPostForm({ ...postForm, title: e.target.value })} />
            <textarea className="lx-textarea" rows={2} placeholder="Share update..." value={postForm.content} onChange={(e) => setPostForm({ ...postForm, content: e.target.value })} required />
            <button type="submit" className="lx-btn lx-btn-primary" style={{ alignSelf: 'flex-start' }}>Publish Post</button>
          </form>

          <DataTable
            rows={posts}
            keyExtractor={(r) => String(r.id)}
            columns={[
              { key: 'title', header: 'Post', render: (r) => <strong>{String(r.title || r.content)}</strong> },
              {
                key: 'actions',
                header: 'Actions',
                render: (r) => (
                  <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
                    <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(() => api.platform.toggleFanLike(String(r.id)), 'Liked post')}>Like</button>
                    <button
                      type="button"
                      className="lx-btn lx-btn-outline"
                      onClick={() => {
                        setSelectedPostId(String(r.id));
                        void api.platform.listFanComments(String(r.id)).then(setComments).catch((e) => setErr(String(e)));
                      }}
                    >
                      Comments
                    </button>
                    <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(() => api.platform.updateFanPost(String(r.id), { title: `${String(r.title || 'Post')} (edited)` }), 'Post updated')}>Edit</button>
                    <button type="button" className="lx-btn lx-btn-danger" onClick={() => void runAction(() => api.platform.deleteFanPost(String(r.id)), 'Post removed')}>Delete</button>
                  </div>
                ),
              },
            ]}
          />

          {selectedPostId && (
            <div style={{ display: 'flex', gap: 8, alignItems: 'center', flexWrap: 'wrap' }}>
              <input className="lx-input" style={{ maxWidth: 320 }} placeholder="Add comment..." value={commentText} onChange={(e) => setCommentText(e.target.value)} />
              <button
                type="button"
                className="lx-btn lx-btn-primary"
                onClick={() => void runAction(async () => {
                  await api.platform.addFanComment(selectedPostId, commentText);
                  setCommentText('');
                  setComments(await api.platform.listFanComments(selectedPostId));
                }, 'Comment added')}
              >
                Comment ({comments.length})
              </button>
            </div>
          )}

          <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap', marginTop: 8 }}>
            <button type="button" className="lx-btn lx-btn-gold" onClick={() => void runAction(() => api.platform.createFanPoll({ question: 'Match MVP?', expiresAt: new Date(Date.now() + 86400000).toISOString() }), 'Poll created')}>Create Sample Poll</button>
            <input className="lx-input" style={{ maxWidth: 220 }} placeholder="Poll UUID" value={pollIdInput} onChange={(e) => setPollIdInput(e.target.value)} />
            <input className="lx-input" style={{ maxWidth: 120 }} placeholder="Option" value={pollVoteOption} onChange={(e) => setPollVoteOption(e.target.value)} />
            <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(async () => { setPollDetail(await api.platform.getFanPoll(pollIdInput)); }, 'Loaded poll')}>Inspect Poll</button>
            <button type="button" className="lx-btn lx-btn-primary" onClick={() => void runAction(() => api.platform.voteFanPoll(pollIdInput, pollVoteOption), 'Vote cast')}>Cast Vote</button>
          </div>
          {pollDetail && <div className="lx-muted" style={{ fontSize: 12 }}>Poll Results Loaded</div>}
        </div>
      )}

      {section === 'MERCH' && (
        <div className="lx-grid-2">
          <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
            <h3 style={{ margin: 0 }}>Products ({products.length})</h3>
            {(hasPermission('CLUB_WRITE') || hasPermission('LEAGUE_WRITE')) && (
              <form
                onSubmit={(e) => {
                  e.preventDefault();
                  void runAction(() => api.platform.createProduct({ ...productForm, basePrice: Number(productForm.basePrice) }), 'Product created');
                }}
                style={{ display: 'grid', gridTemplateColumns: '1fr 1fr 1fr auto', gap: 6 }}
              >
                <input className="lx-input" placeholder="Org UUID" value={productForm.organizationId} onChange={(e) => setProductForm({ ...productForm, organizationId: e.target.value })} required />
                <input className="lx-input" placeholder="Name" value={productForm.name} onChange={(e) => setProductForm({ ...productForm, name: e.target.value })} required />
                <input className="lx-input" type="number" placeholder="Price" value={productForm.basePrice} onChange={(e) => setProductForm({ ...productForm, basePrice: e.target.value })} required />
                <button type="submit" className="lx-btn lx-btn-primary">Add</button>
              </form>
            )}
            <DataTable
              rows={products}
              keyExtractor={(r) => String(r.id)}
              columns={[
                { key: 'name', header: 'Product', render: (r) => <strong>{String(r.name)}</strong> },
                { key: 'price', header: 'Price', render: (r) => String(r.base_price ?? r.basePrice ?? 0) },
                {
                  key: 'act',
                  header: 'Actions',
                  render: (r) => (
                    <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
                      <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(async () => { await api.platform.getProduct(String(r.id)); setVariants(await api.platform.listProductVariants(String(r.id))); }, 'Loaded variants')}>Variants</button>
                      <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(() => api.platform.updateProduct(String(r.id), { name: String(r.name) }), 'Updated')}>Edit</button>
                      <button type="button" className="lx-btn lx-btn-danger" onClick={() => void runAction(() => api.platform.deleteProduct(String(r.id)), 'Archived')}>Archive</button>
                    </div>
                  ),
                },
              ]}
            />
            {variants.length > 0 && (
              <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
                {variants.map((v) => (
                  <button key={String(v.id)} type="button" className="lx-btn lx-btn-gold" onClick={() => void runAction(() => api.platform.placeMerchOrder(String(v.id), 1), 'Order placed')}>
                    Buy {String(v.sku)}
                  </button>
                ))}
              </div>
            )}
          </div>
          <div className="lx-card">
            <h3 style={{ marginTop: 0 }}>My Merch Orders ({orders.length})</h3>
            <DataTable
              rows={orders}
              keyExtractor={(r) => String(r.id)}
              columns={[
                { key: 'id', header: 'Order', render: (r) => <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(async () => setSelectedOrder(await api.platform.getMerchOrder(String(r.id))), 'Loaded order')}>{String(r.id).slice(0, 8)}</button> },
                { key: 'total', header: 'Total', render: (r) => String(r.total_amount ?? 0) },
                { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.status)} /> },
                {
                  key: 'act',
                  header: 'Actions',
                  render: (r) => (
                    <div style={{ display: 'flex', gap: 6 }}>
                      <button type="button" className="lx-btn lx-btn-danger" onClick={() => void runAction(() => api.platform.cancelMerchOrder(String(r.id)), 'Order cancelled')}>Cancel</button>
                      {(hasPermission('CLUB_WRITE') || hasPermission('LEAGUE_WRITE')) && (
                        <button type="button" className="lx-btn lx-btn-gold" onClick={() => void runAction(() => api.platform.updateMerchOrderStatus(String(r.id), 'SHIPPED'), 'Marked shipped')}>Ship</button>
                      )}
                    </div>
                  ),
                },
              ]}
            />
            {selectedOrder && <div className="lx-muted" style={{ fontSize: 12 }}>Selected Order: {String(selectedOrder.id)} ({String(selectedOrder.status)})</div>}
          </div>
        </div>
      )}

      {section === 'MEDIA' && (
        <div className="lx-grid-2">
          <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
            <h3 style={{ margin: 0 }}>Published News ({news.length})</h3>
            {(hasPermission('LEAGUE_WRITE') || hasPermission('CLUB_WRITE')) && (
              <button type="button" className="lx-btn lx-btn-primary" style={{ alignSelf: 'flex-start' }} onClick={() => void runAction(() => api.platform.createNews({ title: 'Matchday Update', content: 'Official league update' }), 'Draft article created')}>Create News Draft</button>
            )}
            <DataTable
              rows={news}
              keyExtractor={(r) => String(r.id)}
              columns={[
                { key: 'title', header: 'Headline', render: (r) => <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(async () => { await api.platform.getNewsArticle(String(r.id)); }, 'Loaded article')}>{String(r.title)}</button> },
                { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.status)} /> },
                { key: 'pub', header: 'Publish', render: (r) => <button type="button" className="lx-btn lx-btn-gold" onClick={() => void runAction(() => api.platform.publishNewsArticle(String(r.id), true), 'Published')}>Publish</button> },
              ]}
            />
          </div>
          <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
            <h3 style={{ margin: 0 }}>Media Assets ({assets.length}) & Streams ({streams.length})</h3>
            <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
              <input className="lx-input" style={{ maxWidth: 220 }} placeholder="Match UUID" value={matchIdInput} onChange={(e) => setMatchIdInput(e.target.value)} />
              <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(async () => setStreams(await api.platform.getMatchStreams(matchIdInput)), 'Loaded streams')}>Get Streams</button>
              <button type="button" className="lx-btn lx-btn-primary" onClick={() => void runAction(() => api.platform.registerLiveStream({ matchId: matchIdInput, platform: 'YOUTUBE', streamUrl: 'https://example.com/live', startsAt: new Date().toISOString() }), 'Stream registered')}>Register Stream</button>
              <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(() => api.platform.uploadMediaAsset({ targetType: 'MATCH', targetId: matchIdInput, title: 'Highlight Clip', externalUrl: 'https://example.com/clip.mp4' }), 'Media asset saved')}>Add Asset</button>
            </div>
            <DataTable
              rows={assets}
              keyExtractor={(r) => String(r.id)}
              columns={[
                { key: 'title', header: 'Title', render: (r) => <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(async () => { await api.platform.getMediaAsset(String(r.id)); }, 'Loaded asset')}>{String(r.title)}</button> },
                { key: 'del', header: 'Delete', render: (r) => <button type="button" className="lx-btn lx-btn-danger" onClick={() => void runAction(() => api.platform.deleteMediaAsset(String(r.id)), 'Asset deleted')}>Delete</button> },
              ]}
            />
          </div>
        </div>
      )}

      {section === 'FINANCE' && (
        <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
          <h3 style={{ margin: 0 }}>Finance ({budgets.length} budgets • {expenses.length} expenses • {prizes.length} prizes • {salaries.length} salaries)</h3>
          <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
            <input className="lx-input" style={{ maxWidth: 220 }} placeholder="Club/Org UUID" value={clubIdInput} onChange={(e) => setClubIdInput(e.target.value)} />
            <button type="button" className="lx-btn lx-btn-primary" onClick={() => void runAction(() => api.platform.createBudget({ organizationId: clubIdInput, fiscalYear: '2026', allocatedAmount: 500000 }), 'Budget created')}>Create Budget</button>
            <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(() => api.platform.submitExpense({ organizationId: clubIdInput, category: 'TRAVEL', description: 'Away travel', amount: 15000 }), 'Expense submitted')}>Submit Expense</button>
            <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(async () => { await api.platform.getFinanceSummary(clubIdInput, '2026'); await api.platform.getClubFinanceAnalytics(clubIdInput); }, 'Loaded summary')}>Club Summary</button>
            <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(() => api.platform.createPrizeDistribution({ competitionId: clubIdInput, teamId: clubIdInput, rankPosition: 1, amount: 100000 }), 'Prize distribution created')}>Add Prize</button>
            <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(() => api.platform.recordSalaryPayment({ organizationId: clubIdInput, recipientUserId: clubIdInput, periodLabel: '2026-12', amount: 50000 }), 'Salary recorded')}>Record Salary</button>
          </div>
          <DataTable
            rows={budgets}
            keyExtractor={(r) => String(r.id)}
            columns={[
              { key: 'fy', header: 'FY', render: (r) => <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(async () => { await api.platform.getBudget(String(r.id)); }, 'Loaded budget')}>{String(r.fiscal_year ?? '')}</button> },
              { key: 'amt', header: 'Allocated', render: (r) => String(r.allocated_amount ?? 0) },
            ]}
          />
          <DataTable
            rows={expenses}
            keyExtractor={(r) => String(r.id)}
            columns={[
              { key: 'cat', header: 'Category', render: (r) => String(r.category ?? '') },
              { key: 'amt', header: 'Amount', render: (r) => String(r.amount ?? 0) },
              { key: 'status', header: 'Status', render: (r) => <StatusBadge status={String(r.status)} /> },
              { key: 'app', header: 'Approve', render: (r) => <button type="button" className="lx-btn lx-btn-gold" onClick={() => void runAction(() => api.platform.approveExpense(String(r.id)), 'Expense approved')}>Approve</button> },
            ]}
          />
        </div>
      )}

      {section === 'ACADEMY' && (
        <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
          <h3 style={{ margin: 0 }}>Youth Academy ({programs.length}) & Training ({sessions.length})</h3>
          <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
            <input className="lx-input" style={{ maxWidth: 200 }} placeholder="Club/Team UUID" value={clubIdInput} onChange={(e) => setClubIdInput(e.target.value)} />
            <input className="lx-input" style={{ maxWidth: 200 }} placeholder="Athlete UUID" value={athleteIdInput} onChange={(e) => setAthleteIdInput(e.target.value)} />
            <button type="button" className="lx-btn lx-btn-primary" onClick={() => void runAction(() => api.platform.createAcademyProgram({ clubId: clubIdInput, name: 'U19 Elite', ageGroup: 'U19' }), 'Program created')}>Add Program</button>
            <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(() => api.platform.createTrainingSession({ teamId: clubIdInput, title: 'Tactical Drill', sessionDate: new Date().toISOString() }), 'Session created')}>Add Session</button>
            <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(() => api.platform.recordFitnessTest({ athleteId: athleteIdInput, testType: 'YO_YO', metricValue: 19.5, unit: 'LEVEL' }), 'Fitness test recorded')}>Record Fitness</button>
            <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(async () => { setFitnessHistory(await api.platform.getAthleteFitnessHistory(athleteIdInput)); await api.platform.getAthleteFitnessTrend(athleteIdInput); await api.platform.listAthleteAcademyEnrollments(athleteIdInput); }, 'Loaded athlete history')}>Athlete Fitness ({fitnessHistory.length})</button>
          </div>
          <DataTable
            rows={programs}
            keyExtractor={(r) => String(r.id)}
            columns={[
              { key: 'name', header: 'Program', render: (r) => <strong>{String(r.name)}</strong> },
              {
                key: 'act',
                header: 'Actions',
                render: (r) => (
                  <div style={{ display: 'flex', gap: 6 }}>
                    <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(async () => { await api.platform.getAcademyRoster(String(r.id)); await api.platform.getAcademyProgressAnalytics(String(r.id)); }, 'Loaded roster')}>Roster & Progress</button>
                    {athleteIdInput && (
                      <>
                        <button type="button" className="lx-btn lx-btn-gold" onClick={() => void runAction(() => api.platform.enrollAthleteInAcademy({ programId: String(r.id), athleteId: athleteIdInput }), 'Enrolled')}>Enroll</button>
                        <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(() => api.platform.assignAcademyCoach({ programId: String(r.id), userId: athleteIdInput }), 'Coach assigned')}>Assign Coach</button>
                      </>
                    )}
                  </div>
                ),
              },
            ]}
          />
          <DataTable
            rows={sessions}
            keyExtractor={(r) => String(r.id)}
            columns={[
              { key: 'title', header: 'Session', render: (r) => <strong>{String(r.title)}</strong> },
              {
                key: 'att',
                header: 'Attendance',
                render: (r) => (
                  <div style={{ display: 'flex', gap: 6 }}>
                    <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(async () => setAttendance(await api.platform.getTrainingAttendance(String(r.id))), 'Loaded attendance')}>View ({attendance.length})</button>
                    {athleteIdInput && (
                      <button type="button" className="lx-btn lx-btn-gold" onClick={() => void runAction(() => api.platform.markTrainingAttendance(String(r.id), { athleteId: athleteIdInput, status: 'PRESENT' }), 'Marked present')}>Mark Present</button>
                    )}
                  </div>
                ),
              },
            ]}
          />
        </div>
      )}

      {section === 'LOGISTICS' && (
        <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
          <h3 style={{ margin: 0 }}>Equipment ({equipment.length}, Maint: {maintenance.length}) & Travel ({travelPlans.length})</h3>
          <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
            <input className="lx-input" style={{ maxWidth: 200 }} placeholder="Org/Team UUID" value={clubIdInput} onChange={(e) => setClubIdInput(e.target.value)} />
            <button type="button" className="lx-btn lx-btn-primary" onClick={() => void runAction(() => api.platform.addEquipmentItem({ organizationId: clubIdInput, name: 'Match Balls', category: 'BALLS', quantity: 20 }), 'Equipment added')}>Add Equipment</button>
            <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(() => api.platform.createTravelPlan({ teamId: clubIdInput, destination: 'Mumbai', departureAt: new Date().toISOString() }), 'Travel plan created')}>Add Travel Plan</button>
          </div>
          <DataTable
            rows={equipment}
            keyExtractor={(r) => String(r.id)}
            columns={[
              { key: 'name', header: 'Item', render: (r) => <strong>{String(r.name)}</strong> },
              {
                key: 'act',
                header: 'Actions',
                render: (r) => (
                  <div style={{ display: 'flex', gap: 6 }}>
                    <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(() => api.platform.assignEquipment({ itemId: String(r.id), assignedToType: 'TEAM', assignedToId: clubIdInput || String(r.organization_id), quantity: 1 }), 'Assigned')}>Assign</button>
                    <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(() => api.platform.logEquipmentMaintenance({ itemId: String(r.id), scheduledDate: new Date().toISOString().slice(0, 10) }), 'Maintenance logged')}>Log Maint</button>
                    <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(() => api.platform.returnEquipment(String(r.id)), 'Returned')}>Return</button>
                  </div>
                ),
              },
            ]}
          />
          <DataTable
            rows={travelPlans}
            keyExtractor={(r) => String(r.id)}
            columns={[
              { key: 'dest', header: 'Destination', render: (r) => <strong>{String(r.destination)}</strong> },
              {
                key: 'act',
                header: 'Actions',
                render: (r) => (
                  <div style={{ display: 'flex', gap: 6 }}>
                    <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(() => api.platform.bookAccommodation(String(r.id), { hotelName: 'Team Hotel', checkIn: '2026-12-20', checkOut: '2026-12-22' }), 'Hotel booked')}>Book Hotel</button>
                    <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(() => api.platform.bookTransport(String(r.id), { mode: 'FLIGHT', departureAt: new Date().toISOString() }), 'Transport booked')}>Book Transport</button>
                    <button type="button" className="lx-btn lx-btn-gold" onClick={() => void runAction(async () => setItinerary(await api.platform.getTravelItinerary(String(r.id))), 'Loaded itinerary')}>Itinerary</button>
                  </div>
                ),
              },
            ]}
          />
          {itinerary && <div className="lx-muted" style={{ fontSize: 12 }}>Travel Itinerary Loaded</div>}
        </div>
      )}

      {section === 'OPS' && (
        <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
          <h3 style={{ margin: 0 }}>Volunteers ({volunteers.length}) & Referee Performance ({refLeaderboard.length})</h3>
          <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
            <input className="lx-input" style={{ maxWidth: 200 }} placeholder="Org/Match/Ref UUID" value={clubIdInput} onChange={(e) => setClubIdInput(e.target.value)} />
            <button type="button" className="lx-btn lx-btn-primary" onClick={() => void runAction(() => api.platform.registerVolunteer({ organizationId: clubIdInput, userId: clubIdInput, skills: 'STEWARD' }), 'Volunteer registered')}>Register Volunteer</button>
            <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(() => api.platform.createVolunteerShift({ matchId: clubIdInput, roleName: 'GATE', startsAt: new Date().toISOString(), endsAt: new Date(Date.now() + 7200000).toISOString() }), 'Shift created')}>Add Shift</button>
            <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(() => api.platform.assignVolunteerShift(clubIdInput, clubIdInput), 'Volunteer assigned')}>Assign Shift</button>
            <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(() => api.platform.checkInVolunteerShift(clubIdInput, clubIdInput), 'Checked in')}>Check In</button>
            <button type="button" className="lx-btn lx-btn-gold" onClick={() => void runAction(() => api.platform.submitRefereeEvaluation(clubIdInput, { matchId: clubIdInput, overallScore: 8.5, feedback: 'Consistent officiating' }), 'Evaluation submitted')}>Evaluate Referee</button>
            <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(async () => { await api.platform.listRefereeEvaluations(clubIdInput); setRefStats(await api.platform.getRefereeStats(clubIdInput)); }, 'Loaded referee stats')}>Referee Stats</button>
          </div>
          {refStats && <div className="lx-muted" style={{ fontSize: 12 }}>Avg Score: {String(refStats.avg_score ?? 0)}</div>}
        </div>
      )}

      {section === 'FANTASY' && (
        <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
          <h3 style={{ margin: 0 }}>Fantasy Sports</h3>
          <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
            <input className="lx-input" style={{ maxWidth: 220 }} placeholder="Competition or League UUID" value={fantasyLeagueIdInput} onChange={(e) => setFantasyLeagueIdInput(e.target.value)} />
            <button type="button" className="lx-btn lx-btn-primary" onClick={() => void runAction(() => api.platform.createFantasyLeague({ competitionId: fantasyLeagueIdInput, name: 'Premier Fantasy' }), 'Fantasy league created')}>Create League</button>
            <button type="button" className="lx-btn lx-btn-gold" onClick={() => void runAction(() => api.platform.joinFantasyLeague(fantasyLeagueIdInput, 'My Fantasy XI'), 'Joined fantasy league')}>Join League</button>
            <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(async () => setFantasyLeaderboard(await api.platform.getFantasyLeaderboard(fantasyLeagueIdInput)), 'Loaded leaderboard')}>Leaderboard ({fantasyLeaderboard.length})</button>
          </div>
        </div>
      )}

      {section === 'EXPANSIONS' && (
        <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
          <h3 style={{ margin: 0 }}>Ticketing, Scoring, Health, Availability, Sponsors ({sponsors.length}), Scouting ({scouting.length})</h3>
          <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
            <input className="lx-input" style={{ maxWidth: 180 }} placeholder="Match UUID" value={matchIdInput} onChange={(e) => setMatchIdInput(e.target.value)} />
            <input className="lx-input" style={{ maxWidth: 180 }} placeholder="Athlete/Team/Org UUID" value={athleteIdInput} onChange={(e) => setAthleteIdInput(e.target.value)} />
            <input className="lx-input" style={{ maxWidth: 180 }} placeholder="Venue UUID" value={venueIdInput} onChange={(e) => setVenueIdInput(e.target.value)} />
            <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(async () => { await api.expansions.listCricketInnings(matchIdInput); await api.expansions.listBasketballPeriods(matchIdInput); }, 'Loaded sport scoring')}>Load Scoring</button>
            <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(() => api.expansions.upsertCricketInnings(matchIdInput, { battingTeamId: athleteIdInput, inningsNumber: 1, runs: 150, wickets: 3, oversBowled: 20.0 }), 'Saved cricket innings')}>Save Cricket</button>
            <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(() => api.expansions.upsertBasketballPeriod(matchIdInput, { periodNumber: 1, homePoints: 24, awayPoints: 20 }), 'Saved basketball period')}>Save Basketball</button>
            <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(async () => setTicketCats(await api.expansions.listTicketCategories(matchIdInput)), 'Loaded ticket categories')}>Tickets ({ticketCats.length})</button>
            <button type="button" className="lx-btn lx-btn-primary" onClick={() => void runAction(() => api.expansions.createTicketCategory(matchIdInput, { name: 'VIP', price: 1500, totalQuantity: 100 }), 'Ticket category created')}>Add Ticket Cat</button>
            {ticketCats[0] && (
              <button type="button" className="lx-btn lx-btn-gold" onClick={() => void runAction(async () => { const ord = await api.expansions.bookTickets(matchIdInput, { categoryId: String(ticketCats[0].id), quantity: 1 }); await api.expansions.verifyTicketPayment(String(ord.id), { razorpayOrderId: 'order_1', razorpayPaymentId: 'pay_1', razorpaySignature: 'sig' }).catch(() => null); }, 'Ticket booked')}>Book 1 Ticket</button>
            )}
            <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(() => api.expansions.checkInTicket('LX-SAMPLE'), 'Checked in')}>Gate Check-In</button>
            <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(async () => { await api.expansions.listAthleteInjuries(athleteIdInput); }, 'Loaded injuries')}>Injuries</button>
            <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(() => api.expansions.recordAthleteInjury(athleteIdInput, { injuryType: 'HAMSTRING', severity: 'MINOR', injuredAt: '2026-12-17' }), 'Injury recorded')}>Record Injury</button>
            <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(() => api.expansions.addMyOfficialAvailability({ availableFrom: new Date().toISOString(), availableTo: new Date(Date.now() + 7200000).toISOString() }), 'Availability added')}>Add Availability ({availability.length})</button>
            <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(() => api.expansions.createSponsor({ organizationId: athleteIdInput, name: 'Apex Sports' }), 'Sponsor added')}>Add Sponsor</button>
            <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(() => api.expansions.createScoutingReport({ athleteId: athleteIdInput, technicalRating: 8, physicalRating: 8, recommendation: 'SIGN' }), 'Scouting report added')}>Add Scout Report</button>
            <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(async () => { await api.expansions.listVenueFacilities(venueIdInput); await api.expansions.createVenueFacility(venueIdInput, { name: 'Main Turf', facilityType: 'PITCH' }); }, 'Venue facility updated')}>Venue Facility</button>
          </div>
        </div>
      )}

      {section === 'ML' && hasPermission('ANALYTICS_READ') && (
        <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
          <h3 style={{ margin: 0 }}>AI / ML Predictions & Cross-Module Analytics</h3>
          <div className="lx-muted" style={{ fontSize: 13 }}>
            Fan Posts: {String(fanAnalytics?.totalPosts ?? 0)} • Merch Revenue: {String(merchAnalytics?.totalRevenue ?? 0)}
          </div>
          <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
            <input className="lx-input" style={{ maxWidth: 200 }} placeholder="Match UUID" value={matchIdInput} onChange={(e) => setMatchIdInput(e.target.value)} />
            <input className="lx-input" style={{ maxWidth: 200 }} placeholder="Athlete UUID" value={athleteIdInput} onChange={(e) => setAthleteIdInput(e.target.value)} />
            <button type="button" className="lx-btn lx-btn-primary" onClick={() => void runAction(() => api.platform.generateMatchPrediction(matchIdInput), 'Match prediction generated')}>Generate Match Pred</button>
            <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(async () => { await api.platform.getLatestMatchPrediction(matchIdInput); setMatchPreds(await api.platform.getMatchPredictionHistory(matchIdInput)); await api.expansions.getMatchPredictions(matchIdInput); }, 'Loaded match predictions')}>Match Preds ({matchPreds.length})</button>
            <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(async () => { await api.platform.getAthletePerformanceForecast(athleteIdInput); await api.expansions.getAthletePredictions(athleteIdInput); setAthleteRisk(await api.platform.getAthleteInjuryRisk(athleteIdInput)); }, 'Loaded athlete forecast')}>Athlete Forecast</button>
            <button type="button" className="lx-btn lx-btn-gold" onClick={() => void runAction(() => api.platform.triggerModelRetrain(), 'Model retrain queued')}>Retrain Model</button>
          </div>
          {athleteRisk && <div className="lx-muted" style={{ fontSize: 12 }}>Injury Risk: {String(athleteRisk.injury_risk_score ?? athleteRisk.injuryRiskScore ?? 'N/A')}</div>}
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
        <div className="lx-card" style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
          <h3 style={{ margin: 0 }}>User Profile, Security & Athlete Enrichment</h3>
          <div className="lx-muted" style={{ fontSize: 12 }}>
            Preferred Language: {String(userPrefs?.preferred_language ?? 'en')} • Marketing Opt-in: {String(userPrefs?.marketing_opt_in ?? false)}
          </div>
          <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
            <input className="lx-input" style={{ maxWidth: 240 }} placeholder="Bio" value={bioInput} onChange={(e) => setBioInput(e.target.value)} />
            <input className="lx-input" style={{ maxWidth: 120 }} placeholder="Lang (en)" value={langInput} onChange={(e) => setLangInput(e.target.value)} />
            <button type="button" className="lx-btn lx-btn-primary" onClick={() => void runAction(() => api.platform.updateMyUserProfile({ bio: bioInput, preferredLanguage: langInput }), 'Profile updated')}>Save Profile</button>
            <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(() => { const next = !twoFactorEnabled; setTwoFactorEnabled(next); return api.platform.updateMyUserSecurity({ twoFactorEnabled: next }); }, '2FA preference updated')}>Toggle 2FA ({twoFactorEnabled ? 'ON' : 'OFF'})</button>
          </div>
          <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
            <input className="lx-input" style={{ maxWidth: 220 }} placeholder="Athlete UUID" value={athleteIdInput} onChange={(e) => setAthleteIdInput(e.target.value)} />
            <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(() => api.platform.updateAthletePhysical(athleteIdInput, { heightCm: 180, weightKg: 75, dominantSide: 'RIGHT' }), 'Physical profile updated')}>Update Athlete Physical</button>
            <button type="button" className="lx-btn lx-btn-outline" onClick={() => void runAction(() => api.platform.updateAthleteIdentity(athleteIdInput, { nationality: 'IN' }), 'Identity updated')}>Update Athlete Identity</button>
          </div>
        </div>
      )}
    </div>
  );
}
