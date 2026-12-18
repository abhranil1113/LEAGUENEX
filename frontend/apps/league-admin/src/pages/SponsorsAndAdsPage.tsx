import React, { useEffect, useState } from 'react';
import { useAuth } from '@leaguenex/shared';
import { Megaphone, Plus, Trash2, Trophy } from 'lucide-react';

export function SponsorsAndAdsPage() {
  const { api } = useAuth();
  const [leagueId, setLeagueId] = useState('');
  const [ads, setAds] = useState<any[]>([]);
  const [sponsors, setSponsors] = useState<any[]>([]);
  const [analytics, setAnalytics] = useState<Record<string, any> | null>(null);
  const [adTitle, setAdTitle] = useState('');
  const [adImageUrl, setAdImageUrl] = useState('');
  const [sponsorName, setSponsorName] = useState('');
  const [sponsorTier, setSponsorTier] = useState('GOLD_SPONSOR');
  const [contractAmount, setContractAmount] = useState('50000');
  const [startDate, setStartDate] = useState('2026-01-01');
  const [endDate, setEndDate] = useState('2026-12-31');
  const [msg, setMsg] = useState<string | null>(null);
  const [err, setErr] = useState<string | null>(null);

  const load = () => {
    if (!leagueId) return;
    api.advanced.listLeagueAds(leagueId).then(setAds).catch(() => setAds([]));
    api.advanced.listLeagueSponsors(leagueId).then(setSponsors).catch(() => setSponsors([]));
    api.advanced.getSponsorAnalytics(leagueId).then(setAnalytics).catch(() => setAnalytics(null));
  };

  useEffect(() => { load(); }, [leagueId]);

  const createAd = async (e: React.FormEvent) => {
    e.preventDefault();
    setMsg(null); setErr(null);
    try {
      await api.advanced.createLeagueAd(leagueId, { title: adTitle || undefined, imageUrl: adImageUrl });
      setAdTitle(''); setAdImageUrl('');
      setMsg('Advertisement uploaded!');
      load();
    } catch (e: any) {
      setErr(e?.message || 'Failed to upload advertisement');
    }
  };

  const toggleAd = async (ad: any) => {
    await api.advanced.updateLeagueAd(ad.id, { isActive: !ad.is_active });
    load();
  };

  const deleteAd = async (adId: string) => {
    await api.advanced.deleteLeagueAd(adId);
    load();
  };

  const createSponsor = async (e: React.FormEvent) => {
    e.preventDefault();
    setMsg(null); setErr(null);
    try {
      await api.advanced.createLeagueSponsor(leagueId, {
        name: sponsorName,
        packageTier: sponsorTier,
        contractAmount: Number(contractAmount),
        contractStartDate: startDate,
        contractEndDate: endDate,
      });
      setSponsorName('');
      setMsg('Sponsor registered!');
      load();
    } catch (e: any) {
      setErr(e?.message || 'Failed to register sponsor');
    }
  };

  return (
    <div style={{ display: 'grid', gap: 20 }}>
      <h2 style={{ margin: 0, display: 'flex', alignItems: 'center', gap: 8 }}><Megaphone size={20} /> League Advertisements & Sponsors</h2>
      <div style={{ display: 'flex', gap: 10 }}>
        <input placeholder="Enter League UUID..." value={leagueId} onChange={(e) => setLeagueId(e.target.value)} style={{ flex: 1, padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }} />
        <button onClick={load} style={{ padding: '8px 14px', borderRadius: 6, border: 'none', background: '#111827', color: '#fff', cursor: 'pointer' }}>Load League</button>
      </div>

      {msg && <div style={{ padding: 10, background: '#ecfdf5', color: '#065f46', borderRadius: 8 }}>{msg}</div>}
      {err && <div style={{ padding: 10, background: '#fef2f2', color: '#991b1b', borderRadius: 8 }}>{err}</div>}

      {analytics && (
        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(160px, 1fr))', gap: 12 }}>
          <div style={{ padding: 12, background: '#fff', borderRadius: 8, border: '1px solid #e5e7eb' }}><div style={{ fontSize: 12, color: '#6b7280' }}>Active Ads (Max 3)</div><div style={{ fontSize: 22, fontWeight: 700 }}>{analytics.active_advertisements ?? 0} / 3</div></div>
          <div style={{ padding: 12, background: '#fff', borderRadius: 8, border: '1px solid #e5e7eb' }}><div style={{ fontSize: 12, color: '#6b7280' }}>Active Sponsors</div><div style={{ fontSize: 22, fontWeight: 700 }}>{analytics.active_sponsorships ?? 0}</div></div>
          <div style={{ padding: 12, background: '#fff', borderRadius: 8, border: '1px solid #e5e7eb' }}><div style={{ fontSize: 12, color: '#6b7280' }}>Sponsorship Revenue</div><div style={{ fontSize: 22, fontWeight: 700 }}>₹{analytics.total_sponsorship_revenue ?? 0}</div></div>
        </div>
      )}

      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(320px, 1fr))', gap: 16 }}>
        <form onSubmit={createAd} style={{ padding: 16, background: '#fff', borderRadius: 10, border: '1px solid #e5e7eb', display: 'grid', gap: 10 }}>
          <h3 style={{ margin: 0 }}>Upload Advertisement ({ads.length}/3)</h3>
          <input placeholder="Optional Heading" value={adTitle} onChange={(e) => setAdTitle(e.target.value)} style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }} />
          <input required placeholder="Poster Image URL (JPG/PNG/WebP)" value={adImageUrl} onChange={(e) => setAdImageUrl(e.target.value)} style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }} />
          <button disabled={!leagueId || ads.length >= 3} type="submit" style={{ padding: 10, borderRadius: 6, border: 'none', background: '#2563eb', color: '#fff', fontWeight: 600, cursor: 'pointer', display: 'inline-flex', alignItems: 'center', justifyContent: 'center', gap: 6 }}>
            <Plus size={16} /> Add Advertisement
          </button>
        </form>

        <form onSubmit={createSponsor} style={{ padding: 16, background: '#fff', borderRadius: 10, border: '1px solid #e5e7eb', display: 'grid', gap: 10 }}>
          <h3 style={{ margin: 0, display: 'flex', alignItems: 'center', gap: 6 }}><Trophy size={16} /> Register Sponsor</h3>
          <input required placeholder="Sponsor Name" value={sponsorName} onChange={(e) => setSponsorName(e.target.value)} style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }} />
          <select value={sponsorTier} onChange={(e) => setSponsorTier(e.target.value)} style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }}>
            <option value="TITLE_SPONSOR">Title Sponsor</option>
            <option value="GOLD_SPONSOR">Gold Sponsor</option>
            <option value="SILVER_SPONSOR">Silver Sponsor</option>
            <option value="OFFICIAL_PARTNER">Official Partner</option>
          </select>
          <input type="number" placeholder="Contract Amount" value={contractAmount} onChange={(e) => setContractAmount(e.target.value)} style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }} />
          <div style={{ display: 'flex', gap: 8 }}>
            <input type="date" value={startDate} onChange={(e) => setStartDate(e.target.value)} style={{ flex: 1, padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }} />
            <input type="date" value={endDate} onChange={(e) => setEndDate(e.target.value)} style={{ flex: 1, padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }} />
          </div>
          <button disabled={!leagueId} type="submit" style={{ padding: 10, borderRadius: 6, border: 'none', background: '#059669', color: '#fff', fontWeight: 600, cursor: 'pointer' }}>Register Sponsor</button>
        </form>
      </div>

      <div style={{ padding: 16, background: '#fff', borderRadius: 10, border: '1px solid #e5e7eb' }}>
        <h3 style={{ marginTop: 0 }}>Uploaded Advertisements</h3>
        {ads.map((ad) => (
          <div key={ad.id} style={{ padding: '8px 0', borderBottom: '1px solid #f3f4f6', display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <div><strong>{ad.title || 'Untitled Banner'}</strong> • {ad.is_active ? 'ACTIVE' : 'INACTIVE'}</div>
            <div style={{ display: 'flex', gap: 8 }}>
              <button onClick={() => toggleAd(ad)} style={{ padding: '4px 8px', borderRadius: 4, border: '1px solid #d1d5db', background: '#fff', cursor: 'pointer' }}>{ad.is_active ? 'Deactivate' : 'Activate'}</button>
              <button onClick={() => deleteAd(ad.id)} style={{ padding: '4px 8px', borderRadius: 4, border: 'none', background: '#ef4444', color: '#fff', cursor: 'pointer' }}><Trash2 size={14} /></button>
            </div>
          </div>
        ))}
      </div>

      <div style={{ padding: 16, background: '#fff', borderRadius: 10, border: '1px solid #e5e7eb' }}>
        <h3 style={{ marginTop: 0 }}>Registered Sponsors</h3>
        {sponsors.map((s) => (
          <div key={s.id} style={{ padding: '8px 0', borderBottom: '1px solid #f3f4f6', display: 'flex', justifyContent: 'space-between' }}>
            <span><strong>{s.name}</strong> ({s.package_tier})</span>
            <span>₹{s.contract_amount} • {s.contract_start_date} to {s.contract_end_date}</span>
          </div>
        ))}
      </div>
    </div>
  );
}
