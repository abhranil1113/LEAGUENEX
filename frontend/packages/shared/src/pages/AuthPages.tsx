import React, { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext';
import { ApiClientError } from '../api/http';
import type { PortalBranding } from '../ui/PortalLayout';

export function LoginPage({
  branding,
  allowSignup = true,
}: {
  branding: PortalBranding;
  allowSignup?: boolean;
}) {
  const { login } = useAuth();
  const navigate = useNavigate();
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const onSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    if (!email.trim() || !password) {
      setError('Email and password are required');
      return;
    }
    setBusy(true);
    try {
      await login({ email: email.trim(), password, deviceLabel: branding.appName });
      navigate('/');
    } catch (err) {
      setError(err instanceof ApiClientError ? err.message : 'Unable to sign in');
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="lx-auth-shell">
      <div className="lx-card" style={{ width: '100%', maxWidth: 420, padding: 28 }}>
        <div className="lx-brand">
          <div className="lx-brand-logo" style={{ background: branding.accentColor }}>
            {branding.logoText}
          </div>
          <div className="lx-brand-title">{branding.appName}</div>
          <div className="lx-brand-subtitle">{branding.subtitle}</div>
        </div>
        {error && <div className="lx-alert lx-alert-error">{error}</div>}
        <form onSubmit={onSubmit} style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
          <div>
            <label className="lx-label" htmlFor="login-email">Email</label>
            <input
              id="login-email"
              type="email"
              className="lx-input"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              placeholder="name@leaguenex.local"
              required
            />
          </div>
          <div>
            <label className="lx-label" htmlFor="login-password">Password</label>
            <input
              id="login-password"
              type="password"
              className="lx-input"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              required
            />
          </div>
          <button type="submit" className="lx-btn lx-btn-primary" disabled={busy} style={{ justifyContent: 'center', padding: 11 }}>
            {busy ? 'Signing in...' : 'Sign In'}
          </button>
        </form>
        <div style={{ display: 'flex', justifyContent: 'space-between', marginTop: 16, fontSize: 13 }}>
          <Link to="/forgot-password" style={{ color: '#2563eb' }}>Forgot password?</Link>
          {allowSignup && <Link to="/register" style={{ color: '#2563eb' }}>Create account</Link>}
        </div>
      </div>
    </div>
  );
}

export function RegisterPage({ branding }: { branding: PortalBranding }) {
  const { register } = useAuth();
  const navigate = useNavigate();
  const [form, setForm] = useState({ email: '', password: '', firstName: '', lastName: '', phoneNumber: '' });
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const onSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    if (form.password.length < 8) {
      setError('Password must be at least 8 characters and include upper, lower, digit, and special character');
      return;
    }
    setBusy(true);
    try {
      await register(form);
      navigate('/');
    } catch (err) {
      if (err instanceof ApiClientError && err.validationErrors) {
        setError(Object.values(err.validationErrors).join('; '));
      } else {
        setError(err instanceof ApiClientError ? err.message : 'Registration failed');
      }
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="lx-auth-shell">
      <div className="lx-card" style={{ width: '100%', maxWidth: 440, padding: 28 }}>
        <h2 style={{ marginTop: 0 }}>{branding.appName} — Sign Up</h2>
        {error && <div className="lx-alert lx-alert-error">{error}</div>}
        <form onSubmit={onSubmit} style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 10 }}>
            <div>
              <label className="lx-label">First Name</label>
              <input className="lx-input" value={form.firstName} onChange={(e) => setForm({ ...form, firstName: e.target.value })} required />
            </div>
            <div>
              <label className="lx-label">Last Name</label>
              <input className="lx-input" value={form.lastName} onChange={(e) => setForm({ ...form, lastName: e.target.value })} required />
            </div>
          </div>
          <div>
            <label className="lx-label">Email</label>
            <input type="email" className="lx-input" value={form.email} onChange={(e) => setForm({ ...form, email: e.target.value })} required />
          </div>
          <div>
            <label className="lx-label">Phone Number</label>
            <input className="lx-input" value={form.phoneNumber} onChange={(e) => setForm({ ...form, phoneNumber: e.target.value })} />
          </div>
          <div>
            <label className="lx-label">Password</label>
            <input type="password" className="lx-input" value={form.password} onChange={(e) => setForm({ ...form, password: e.target.value })} required />
          </div>
          <button type="submit" className="lx-btn lx-btn-primary" disabled={busy} style={{ justifyContent: 'center' }}>
            {busy ? 'Creating account...' : 'Register'}
          </button>
        </form>
        <div style={{ marginTop: 14, fontSize: 13 }}>
          <Link to="/login" style={{ color: '#2563eb' }}>Back to Sign In</Link>
        </div>
      </div>
    </div>
  );
}

export function ForgotPasswordPage({ branding }: { branding: PortalBranding }) {
  const { api } = useAuth();
  const [email, setEmail] = useState('');
  const [token, setToken] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [step, setStep] = useState<'request' | 'reset'>('request');
  const [msg, setMsg] = useState<string | null>(null);
  const [err, setErr] = useState<string | null>(null);

  const handleRequest = async (e: React.FormEvent) => {
    e.preventDefault();
    setErr(null);
    try {
      await api.auth.forgotPassword(email.trim());
      setMsg('If the email exists, a password reset token has been dispatched out-of-band.');
      setStep('reset');
    } catch (error) {
      setErr(error instanceof ApiClientError ? error.message : 'Request failed');
    }
  };

  const handleReset = async (e: React.FormEvent) => {
    e.preventDefault();
    setErr(null);
    try {
      await api.auth.resetPassword(token.trim(), newPassword);
      setMsg('Password reset successful. You may now sign in.');
    } catch (error) {
      setErr(error instanceof ApiClientError ? error.message : 'Reset failed');
    }
  };

  return (
    <div className="lx-auth-shell">
      <div className="lx-card" style={{ width: '100%', maxWidth: 420, padding: 28 }}>
        <h2 style={{ marginTop: 0 }}>{branding.appName} — Password Recovery</h2>
        {msg && <div className="lx-alert lx-alert-success">{msg}</div>}
        {err && <div className="lx-alert lx-alert-error">{err}</div>}
        {step === 'request' ? (
          <form onSubmit={handleRequest} style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
            <div>
              <label className="lx-label">Account Email</label>
              <input type="email" className="lx-input" value={email} onChange={(e) => setEmail(e.target.value)} required />
            </div>
            <button type="submit" className="lx-btn lx-btn-primary">Send Reset Token</button>
          </form>
        ) : (
          <form onSubmit={handleReset} style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
            <div>
              <label className="lx-label">Reset Token</label>
              <input className="lx-input" value={token} onChange={(e) => setToken(e.target.value)} required />
            </div>
            <div>
              <label className="lx-label">New Password</label>
              <input type="password" className="lx-input" value={newPassword} onChange={(e) => setNewPassword(e.target.value)} required />
            </div>
            <button type="submit" className="lx-btn lx-btn-primary">Reset Password</button>
          </form>
        )}
        <div style={{ marginTop: 14, fontSize: 13 }}>
          <Link to="/login" style={{ color: '#2563eb' }}>Back to Sign In</Link>
        </div>
      </div>
    </div>
  );
}
