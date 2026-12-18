import React, { useEffect, useState } from 'react';
import { useAuth } from '@leaguenex/shared';
import { CheckCircle2, CreditCard, QrCode, Ticket, XCircle } from 'lucide-react';

export function FanAdBanner() {
  const { api } = useAuth();
  const [ads, setAds] = useState<any[]>([]);
  const [idx, setIdx] = useState(0);

  useEffect(() => {
    api.advanced.listPublicAds().then(setAds).catch(() => setAds([]));
  }, []);

  useEffect(() => {
    if (ads.length <= 1) return;
    const timer = setInterval(() => setIdx((i) => (i + 1) % ads.length), 5000);
    return () => clearInterval(timer);
  }, [ads.length]);

  if (ads.length === 0) return null;
  const current = ads[idx % ads.length];

  return (
    <div style={{ marginBottom: 16, borderRadius: 10, overflow: 'hidden', border: '1px solid #e5e7eb', background: '#111827', color: '#fff', maxHeight: 110, display: 'flex', alignItems: 'center', justifyContent: 'space-between' }}>
      <img
        src={current.image_url}
        alt={current.title || 'League Sponsor'}
        style={{ width: '100%', height: 110, objectFit: 'cover', transition: 'opacity 0.4s ease' }}
      />
      {current.title && (
        <div style={{ position: 'absolute', padding: '4px 12px', background: 'rgba(0,0,0,0.65)', borderRadius: 6, marginLeft: 12, fontSize: 13, fontWeight: 600 }}>
          {current.title}
        </div>
      )}
    </div>
  );
}

export function FanTicketingPage() {
  const { user, api } = useAuth();
  const [matches, setMatches] = useState<any[]>([]);
  const [selectedMatchId, setSelectedMatchId] = useState<string>('');
  const [seats, setSeats] = useState<any[]>([]);
  const [selectedSeatIds, setSelectedSeatIds] = useState<string[]>([]);
  const [bookings, setBookings] = useState<any[]>([]);
  const [paymentResult, setPaymentResult] = useState<{ status: 'success' | 'failed'; data?: any; message?: string } | null>(null);
  const [busy, setBusy] = useState(false);

  const loadBookings = () => {
    if (user) {
      api.advanced.myBookings().then(setBookings).catch(() => setBookings([]));
    }
  };

  useEffect(() => {
    api.fanPortal.listPublicMatches({ size: 20 }).then((r: any) => setMatches((r.content as any[]) || [])).catch(() => {});
    loadBookings();
  }, [user]);

  useEffect(() => {
    if (!selectedMatchId) { setSeats([]); return; }
    setSelectedSeatIds([]);
    api.advanced.getMatchSeatMap(selectedMatchId).then(setSeats).catch(() => setSeats([]));
  }, [selectedMatchId]);

  const toggleSeat = (seatId: string, avail: string) => {
    if (avail !== 'AVAILABLE') return;
    setSelectedSeatIds((prev) => prev.includes(seatId) ? prev.filter((id) => id !== seatId) : [...prev, seatId]);
  };

  const selectedTotal = seats
    .filter((s) => selectedSeatIds.includes(s.seat_id))
    .reduce((sum, s) => sum + Number(s.price || 0), 0);

  const loadRazorpayScript = (): Promise<boolean> =>
    new Promise((resolve) => {
      if ((window as any).Razorpay) { resolve(true); return; }
      const script = document.createElement('script');
      script.src = 'https://checkout.razorpay.com/v1/checkout.js';
      script.onload = () => resolve(true);
      script.onerror = () => resolve(false);
      document.body.appendChild(script);
    });

  const proceedToPayment = async () => {
    if (!selectedMatchId || selectedSeatIds.length === 0) return;
    setBusy(true);
    setPaymentResult(null);
    try {
      const loaded = await loadRazorpayScript();
      if (!loaded || !(window as any).Razorpay) {
        setPaymentResult({
          status: 'failed',
          message: 'Unable to load Razorpay Checkout script. Please check your connection and retry.',
        });
        return;
      }
      const order = await api.advanced.createTicketBooking(selectedMatchId, selectedSeatIds);
      const rzpKey = String(order.razorpayKeyId || '');
      const RazorpayCtor = (window as any).Razorpay;
      if (RazorpayCtor && rzpKey) {
        const rzp = new RazorpayCtor({
          key: rzpKey,
          amount: Math.round(Number(order.amount) * 100),
          currency: order.currency || 'INR',
          name: 'LEAGUENEX',
          description: `Match Ticket Booking ${order.bookingReference}`,
          order_id: order.razorpayOrderId,
          handler: async (resp: any) => {
            try {
              const verified = await api.advanced.verifyRazorpayPayment(String(order.bookingId), {
                razorpayOrderId: resp.razorpay_order_id,
                razorpayPaymentId: resp.razorpay_payment_id,
                razorpaySignature: resp.razorpay_signature,
              });
              setPaymentResult({ status: 'success', data: verified });
              loadBookings();
            } catch (err: any) {
              setPaymentResult({ status: 'failed', message: err?.message || 'Payment verification failed' });
            }
          },
        });
        rzp.open();
      } else {
        setPaymentResult({
          status: 'failed',
          message: `Order ${order.razorpayOrderId} created. Load Razorpay Checkout script (checkout.razorpay.com/v1/checkout.js) with RAZORPAY_KEY configured to complete payment.`,
        });
      }
    } catch (err: any) {
      setPaymentResult({ status: 'failed', message: err?.message || 'Failed to initiate booking' });
    } finally {
      setBusy(false);
    }
  };

  const cancel = async (bookingId: string) => {
    await api.advanced.cancelBooking(bookingId);
    loadBookings();
  };

  return (
    <div style={{ display: 'grid', gap: 20 }}>
      <FanAdBanner />
      <h2 style={{ margin: 0, display: 'flex', alignItems: 'center', gap: 8 }}><Ticket size={20} /> Match Tickets & Stadium Seating</h2>

      <div style={{ display: 'flex', gap: 10, alignItems: 'center' }}>
        <select value={selectedMatchId} onChange={(e) => setSelectedMatchId(e.target.value)} style={{ padding: 10, borderRadius: 8, border: '1px solid #d1d5db', minWidth: 300 }}>
          <option value="">Select an upcoming match...</option>
          {matches.map((m) => (
            <option key={m.id} value={m.id}>{m.homeTeamName || 'Home'} vs {m.awayTeamName || 'Away'} ({m.status})</option>
          ))}
        </select>
      </div>

      {seats.length > 0 && (
        <div style={{ padding: 16, background: '#fff', borderRadius: 10, border: '1px solid #e5e7eb' }}>
          <h3 style={{ marginTop: 0 }}>Interactive Stadium Seat Map</h3>
          <div style={{ display: 'flex', flexWrap: 'wrap', gap: 6 }}>
            {seats.map((s) => {
              const isSelected = selectedSeatIds.includes(s.seat_id);
              const bg = isSelected ? '#7c3aed' : s.availability_status === 'AVAILABLE' ? '#ecfdf5' : '#f3f4f6';
              const color = isSelected ? '#fff' : s.availability_status === 'AVAILABLE' ? '#065f46' : '#9ca3af';
              return (
                <button
                  key={s.seat_id}
                  disabled={s.availability_status !== 'AVAILABLE'}
                  onClick={() => toggleSeat(s.seat_id, s.availability_status)}
                  title={`${s.section_name} (${s.category}) - ₹${s.price}`}
                  style={{ padding: '6px 10px', borderRadius: 6, border: '1px solid #d1d5db', background: bg, color, fontSize: 12, cursor: s.availability_status === 'AVAILABLE' ? 'pointer' : 'not-allowed' }}
                >
                  {s.row_label}{s.seat_number} ({s.category}) ₹{s.price}
                </button>
              );
            })}
          </div>
          <div style={{ marginTop: 14, display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <div>Selected: <strong>{selectedSeatIds.length}</strong> seats • Total: <strong>₹{selectedTotal.toFixed(2)}</strong></div>
            <button
              disabled={busy || !user || selectedSeatIds.length === 0}
              onClick={proceedToPayment}
              style={{ padding: '10px 16px', borderRadius: 8, border: 'none', background: '#7c3aed', color: '#fff', fontWeight: 600, cursor: 'pointer', display: 'inline-flex', alignItems: 'center', gap: 6 }}
            >
              <CreditCard size={16} /> {busy ? 'Processing...' : 'Proceed to Razorpay Payment'}
            </button>
          </div>
        </div>
      )}

      {paymentResult && (
        <div style={{ padding: 14, borderRadius: 10, background: paymentResult.status === 'success' ? '#ecfdf5' : '#fef2f2', color: paymentResult.status === 'success' ? '#065f46' : '#991b1b', display: 'flex', alignItems: 'center', gap: 8 }}>
          {paymentResult.status === 'success' ? <CheckCircle2 size={18} /> : <XCircle size={18} />}
          <span>{paymentResult.status === 'success' ? `Booking Confirmed! Ref: ${paymentResult.data?.bookingReference} • QR: ${paymentResult.data?.qrToken}` : paymentResult.message}</span>
        </div>
      )}

      <div style={{ padding: 16, background: '#fff', borderRadius: 10, border: '1px solid #e5e7eb' }}>
        <h3 style={{ marginTop: 0, display: 'flex', alignItems: 'center', gap: 8 }}><QrCode size={18} /> My Bookings & QR Tickets</h3>
        {bookings.length === 0 ? <p style={{ color: '#6b7280' }}>No bookings yet.</p> : bookings.map((b) => (
          <div key={b.id} style={{ padding: '10px 0', borderBottom: '1px solid #f3f4f6', display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <div>
              <strong>{b.booking_reference}</strong> • ₹{b.total_amount} • <span>{b.booking_status}</span>
              {b.qr_token && <div style={{ fontSize: 12, color: '#6b7280' }}>QR Token: {b.qr_token}</div>}
            </div>
            {b.booking_status === 'CONFIRMED' && (
              <button onClick={() => cancel(b.id)} style={{ padding: '6px 10px', borderRadius: 6, border: '1px solid #ef4444', background: '#fff', color: '#ef4444', cursor: 'pointer' }}>Cancel & Refund</button>
            )}
          </div>
        ))}
      </div>
    </div>
  );
}
