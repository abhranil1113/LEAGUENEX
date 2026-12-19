import React, { useEffect, useState } from 'react';
import { useAuth } from '../auth/AuthContext';

export function TacticalPlannerPage() {
  const { api } = useAuth();
  const [templates, setTemplates] = useState<any[]>([]);
  const [strategies, setStrategies] = useState<any[]>([]);
  const [title, setTitle] = useState('');
  const [instructions, setInstructions] = useState('');
  const [msg, setMsg] = useState<string | null>(null);

  const load = () => {
    api.ops11.listFormationTemplates().then(setTemplates).catch(() => {});
    api.ops11.listStrategies().then(setStrategies).catch(() => {});
  };
  useEffect(() => { load(); }, []);

  const create = async (e: React.FormEvent) => {
    e.preventDefault();
    await api.ops11.createStrategy({ title, instructions });
    setTitle(''); setInstructions(''); setMsg('Strategy saved');
    load();
  };

  return (
    <div style={{ display: 'grid', gap: 16 }}>
      <h2 style={{ margin: 0 }}>Tactical Formation & Strategy Planner</h2>
      {msg && <div style={{ padding: 8, background: '#ecfdf5', color: '#065f46', borderRadius: 6 }}>{msg}</div>}
      <form onSubmit={create} style={{ display: 'grid', gap: 8, padding: 14, background: '#fff', borderRadius: 8, border: '1px solid #e5e7eb' }}>
        <input required placeholder="Strategy Title" value={title} onChange={(e) => setTitle(e.target.value)} style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }} />
        <textarea placeholder="Tactical Instructions" value={instructions} onChange={(e) => setInstructions(e.target.value)} style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }} />
        <button type="submit" style={{ padding: '8px 14px', borderRadius: 6, border: 'none', background: '#2563eb', color: '#fff', width: 'fit-content', cursor: 'pointer' }}>Save Strategy</button>
      </form>
      <div style={{ padding: 14, background: '#fff', borderRadius: 8, border: '1px solid #e5e7eb' }}>
        <h3 style={{ marginTop: 0 }}>Templates ({templates.length}) & Saved Strategies ({strategies.length})</h3>
        {strategies.map((s) => (
          <div key={s.id} style={{ padding: '6px 0', borderBottom: '1px solid #f3f4f6', display: 'flex', justifyContent: 'space-between' }}>
            <span><strong>{s.title}</strong> — {s.instructions}</span>
            <button onClick={() => api.ops11.deleteStrategy(s.id).then(load)} style={{ border: 'none', color: '#ef4444', background: 'transparent', cursor: 'pointer' }}>Delete</button>
          </div>
        ))}
      </div>
    </div>
  );
}

export function RefereeOpsPage({ mode }: { mode: 'REFEREE' | 'LEAGUE_ADMIN' }) {
  const { api } = useAuth();
  const [slots, setSlots] = useState<any[]>([]);
  const [payments, setPayments] = useState<any[]>([]);
  const [slotDate, setSlotDate] = useState('');
  const [startTime, setStartTime] = useState('09:00');
  const [endTime, setEndTime] = useState('12:00');

  const load = () => {
    if (mode === 'REFEREE') {
      api.ops11.myRefereeAvailability().then(setSlots).catch(() => {});
      api.ops11.myRefereePayments().then(setPayments).catch(() => {});
    }
  };
  useEffect(() => { load(); }, [mode]);

  const addSlot = async (e: React.FormEvent) => {
    e.preventDefault();
    await api.ops11.addRefereeAvailability({ slotDate, startTime, endTime, isAvailable: true });
    setSlotDate(''); load();
  };

  return (
    <div style={{ display: 'grid', gap: 16 }}>
      <h2 style={{ margin: 0 }}>Referee Availability, Assignments & Payments</h2>
      {mode === 'REFEREE' && (
        <form onSubmit={addSlot} style={{ display: 'flex', gap: 8, padding: 14, background: '#fff', borderRadius: 8, border: '1px solid #e5e7eb' }}>
          <input type="date" required value={slotDate} onChange={(e) => setSlotDate(e.target.value)} style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }} />
          <input type="time" value={startTime} onChange={(e) => setStartTime(e.target.value)} style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }} />
          <input type="time" value={endTime} onChange={(e) => setEndTime(e.target.value)} style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }} />
          <button type="submit" style={{ padding: '8px 14px', borderRadius: 6, border: 'none', background: '#2563eb', color: '#fff', cursor: 'pointer' }}>Add Slot</button>
        </form>
      )}
      <div style={{ padding: 14, background: '#fff', borderRadius: 8, border: '1px solid #e5e7eb' }}>
        <h3 style={{ marginTop: 0 }}>Availability Slots ({slots.length}) & Payments ({payments.length})</h3>
        {slots.map((s) => (
          <div key={s.id} style={{ padding: '4px 0', display: 'flex', justifyContent: 'space-between' }}>
            <span>{s.slot_date} {s.start_time}-{s.end_time}</span>
            <button onClick={() => api.ops11.deleteRefereeAvailability(s.id).then(load)} style={{ border: 'none', color: '#ef4444', background: 'transparent', cursor: 'pointer' }}>Remove</button>
          </div>
        ))}
      </div>
    </div>
  );
}

export function AcademyOpsPage() {
  const { api } = useAuth();
  const [academies, setAcademies] = useState<any[]>([]);
  const [name, setName] = useState('');
  const [city, setCity] = useState('');

  const load = () => { api.ops11.listAcademies().then(setAcademies).catch(() => {}); };
  useEffect(() => { load(); }, []);

  const create = async (e: React.FormEvent) => {
    e.preventDefault();
    await api.ops11.createAcademy({ name, city });
    setName(''); setCity(''); load();
  };

  return (
    <div style={{ display: 'grid', gap: 16 }}>
      <h2 style={{ margin: 0 }}>Sports Academy & Talent Development</h2>
      <form onSubmit={create} style={{ display: 'flex', gap: 8, padding: 14, background: '#fff', borderRadius: 8, border: '1px solid #e5e7eb' }}>
        <input required placeholder="Academy Name" value={name} onChange={(e) => setName(e.target.value)} style={{ flex: 1, padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }} />
        <input placeholder="City" value={city} onChange={(e) => setCity(e.target.value)} style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }} />
        <button type="submit" style={{ padding: '8px 14px', borderRadius: 6, border: 'none', background: '#2563eb', color: '#fff', cursor: 'pointer' }}>Register Academy</button>
      </form>
      <div style={{ padding: 14, background: '#fff', borderRadius: 8, border: '1px solid #e5e7eb' }}>
        {academies.map((a) => <div key={a.id} style={{ padding: '6px 0', borderBottom: '1px solid #f3f4f6' }}><strong>{a.name}</strong> ({a.city || 'N/A'})</div>)}
      </div>
    </div>
  );
}

export function MedicalRehabPage() {
  const { api } = useAuth();
  const [athleteId, setAthleteId] = useState('');
  const [clearances, setClearances] = useState<any[]>([]);

  const load = () => {
    if (athleteId) api.ops11.listClearances(athleteId).then(setClearances).catch(() => setClearances([]));
  };

  return (
    <div style={{ display: 'grid', gap: 16 }}>
      <h2 style={{ margin: 0 }}>Medical & Rehabilitation Clearances</h2>
      <div style={{ display: 'flex', gap: 8 }}>
        <input placeholder="Athlete UUID..." value={athleteId} onChange={(e) => setAthleteId(e.target.value)} style={{ flex: 1, padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }} />
        <button onClick={load} style={{ padding: '8px 14px', borderRadius: 6, border: 'none', background: '#111827', color: '#fff', cursor: 'pointer' }}>Load</button>
      </div>
      <div style={{ padding: 14, background: '#fff', borderRadius: 8, border: '1px solid #e5e7eb' }}>
        {clearances.map((c) => <div key={c.id} style={{ padding: '6px 0' }}>Severity: {c.severity} • Progress: {c.recovery_progress_pct}% • <strong>{c.clearance_status}</strong></div>)}
      </div>
    </div>
  );
}

export function SubscriptionsPage() {
  const { api } = useAuth();
  const [plans, setPlans] = useState<any[]>([]);
  useEffect(() => { api.ops11.listPlans().then(setPlans).catch(() => {}); }, []);
  return (
    <div style={{ display: 'grid', gap: 16 }}>
      <h2 style={{ margin: 0 }}>Club Subscription Plans</h2>
      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))', gap: 12 }}>
        {plans.map((p) => (
          <div key={p.id} style={{ padding: 14, background: '#fff', borderRadius: 8, border: '1px solid #e5e7eb' }}>
            <div style={{ fontWeight: 700 }}>{p.name}</div>
            <div>₹{p.monthly_price}/mo • Max {p.max_teams} teams</div>
          </div>
        ))}
      </div>
    </div>
  );
}

export function FinanceLedgerPage() {
  const { api } = useAuth();
  const [entries, setEntries] = useState<any[]>([]);
  useEffect(() => { api.ops11.listLedger().then(setEntries).catch(() => {}); }, []);
  return (
    <div style={{ display: 'grid', gap: 16 }}>
      <h2 style={{ margin: 0 }}>Advanced Payment Ledger</h2>
      <div style={{ padding: 14, background: '#fff', borderRadius: 8, border: '1px solid #e5e7eb' }}>
        {entries.map((e) => <div key={e.id} style={{ padding: '6px 0', borderBottom: '1px solid #f3f4f6' }}>{e.reference_id} • {e.entry_type} • ₹{e.amount} • {e.reconciled ? 'RECONCILED' : 'PENDING'}</div>)}
      </div>
    </div>
  );
}

export function TransferMarketPage() {
  const { api } = useAuth();
  const [listings, setListings] = useState<any[]>([]);
  useEffect(() => { api.ops11.listTransferListings().then(setListings).catch(() => {}); }, []);
  return (
    <div style={{ display: 'grid', gap: 16 }}>
      <h2 style={{ margin: 0 }}>Player Transfer Marketplace</h2>
      <div style={{ padding: 14, background: '#fff', borderRadius: 8, border: '1px solid #e5e7eb' }}>
        {listings.map((l) => <div key={l.id} style={{ padding: '6px 0' }}>Athlete: {l.athlete_id} • Asking: ₹{l.asking_fee} • {l.status}</div>)}
      </div>
    </div>
  );
}

export function VenueBookingPage() {
  const { api } = useAuth();
  const [venueId, setVenueId] = useState('');
  const [slotDate, setSlotDate] = useState('');
  const [msg, setMsg] = useState<string | null>(null);
  const book = async (e: React.FormEvent) => {
    e.preventDefault();
    await api.ops11.bookVenueSlot(venueId, { slotDate, startTime: '10:00', endTime: '12:00', totalFee: 2500 });
    setMsg('Venue slot booked!');
  };
  return (
    <div style={{ display: 'grid', gap: 16 }}>
      <h2 style={{ margin: 0 }}>Stadium & Venue Booking Marketplace</h2>
      {msg && <div style={{ padding: 8, background: '#ecfdf5', color: '#065f46', borderRadius: 6 }}>{msg}</div>}
      <form onSubmit={book} style={{ display: 'flex', gap: 8, padding: 14, background: '#fff', borderRadius: 8, border: '1px solid #e5e7eb' }}>
        <input required placeholder="Venue UUID..." value={venueId} onChange={(e) => setVenueId(e.target.value)} style={{ flex: 1, padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }} />
        <input type="date" required value={slotDate} onChange={(e) => setSlotDate(e.target.value)} style={{ padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }} />
        <button type="submit" style={{ padding: '8px 14px', borderRadius: 6, border: 'none', background: '#2563eb', color: '#fff', cursor: 'pointer' }}>Book Slot</button>
      </form>
    </div>
  );
}

export function MerchandiseShopPage() {
  const { api } = useAuth();
  const [products, setProducts] = useState<any[]>([]);
  const [msg, setMsg] = useState<string | null>(null);
  useEffect(() => { api.ops11.listShopProducts().then(setProducts).catch(() => {}); }, []);
  const buy = async (productId: string) => {
    await api.ops11.placeShopOrder(productId, 1);
    setMsg('Order placed!');
  };
  return (
    <div style={{ display: 'grid', gap: 16 }}>
      <h2 style={{ margin: 0 }}>Merchandise Marketplace</h2>
      {msg && <div style={{ padding: 8, background: '#ecfdf5', color: '#065f46', borderRadius: 6 }}>{msg}</div>}
      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))', gap: 12 }}>
        {products.map((p) => (
          <div key={p.id} style={{ padding: 14, background: '#fff', borderRadius: 8, border: '1px solid #e5e7eb', display: 'grid', gap: 6 }}>
            <strong>{p.name}</strong>
            <div>₹{p.price} • Stock: {p.stock_qty}</div>
            <button onClick={() => buy(p.id)} style={{ padding: '6px 10px', borderRadius: 6, border: 'none', background: '#7c3aed', color: '#fff', cursor: 'pointer' }}>Buy Now</button>
          </div>
        ))}
      </div>
    </div>
  );
}

export function SponsorshipContractsPage() {
  const { api } = useAuth();
  const [leagueId, setLeagueId] = useState('');
  const [contracts, setContracts] = useState<any[]>([]);
  const load = () => { if (leagueId) api.ops11.listSponsorshipContracts(leagueId).then(setContracts).catch(() => {}); };
  return (
    <div style={{ display: 'grid', gap: 16 }}>
      <h2 style={{ margin: 0 }}>Sponsorship Contracts</h2>
      <div style={{ display: 'flex', gap: 8 }}>
        <input placeholder="League UUID..." value={leagueId} onChange={(e) => setLeagueId(e.target.value)} style={{ flex: 1, padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }} />
        <button onClick={load} style={{ padding: '8px 14px', borderRadius: 6, border: 'none', background: '#111827', color: '#fff', cursor: 'pointer' }}>Load</button>
      </div>
      <div style={{ padding: 14, background: '#fff', borderRadius: 8, border: '1px solid #e5e7eb' }}>
        {contracts.map((c) => <div key={c.id} style={{ padding: '6px 0' }}><strong>{c.sponsor_name}</strong> ({c.package_tier}) • ₹{c.contract_value} • {c.status}</div>)}
      </div>
    </div>
  );
}

export function PrizeDistributionPage() {
  const { api } = useAuth();
  const [competitionId, setCompetitionId] = useState('');
  const [pools, setPools] = useState<any[]>([]);
  const load = () => { if (competitionId) api.ops11.listPrizePools(competitionId).then(setPools).catch(() => {}); };
  return (
    <div style={{ display: 'grid', gap: 16 }}>
      <h2 style={{ margin: 0 }}>Competition Prize Distribution</h2>
      <div style={{ display: 'flex', gap: 8 }}>
        <input placeholder="Competition UUID..." value={competitionId} onChange={(e) => setCompetitionId(e.target.value)} style={{ flex: 1, padding: 8, borderRadius: 6, border: '1px solid #d1d5db' }} />
        <button onClick={load} style={{ padding: '8px 14px', borderRadius: 6, border: 'none', background: '#111827', color: '#fff', cursor: 'pointer' }}>Load</button>
      </div>
      <div style={{ padding: 14, background: '#fff', borderRadius: 8, border: '1px solid #e5e7eb' }}>
        {pools.map((p) => <div key={p.id} style={{ padding: '6px 0' }}>Pool: ₹{p.total_pool} • Status: <strong>{p.status}</strong></div>)}
      </div>
    </div>
  );
}
