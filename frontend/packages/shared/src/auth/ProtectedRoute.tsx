import React from 'react';
import { Navigate, useLocation } from 'react-router-dom';
import { ShieldAlert, LogOut } from 'lucide-react';
import { useAuth } from './AuthContext';

export const ROLE_PORTAL_PORTS: Record<string, { label: string; port: number }> = {
  SUPER_ADMIN: { label: 'Platform Admin Portal', port: 5173 },
  LEAGUE_ADMIN: { label: 'League Operations Portal', port: 5174 },
  CLUB_ADMIN: { label: 'Club & Squad Portal', port: 5175 },
  COACH: { label: 'Coach & Team Portal', port: 5176 },
  ATHLETE: { label: 'Athlete Self-Service Portal', port: 5177 },
  REFEREE: { label: 'Match Official Portal', port: 5178 },
};

export function ProtectedRoute({
  permission,
  children,
}: {
  permission?: string;
  children: React.ReactNode;
}) {
  const { isAuthenticated, hasRequiredRole, requiredRole, user, hasPermission, logout } = useAuth();
  const location = useLocation();

  if (!isAuthenticated) {
    return <Navigate to="/login" state={{ from: location }} replace />;
  }

  if (!hasRequiredRole) {
    return (
      <div className="lx-auth-shell">
        <div className="lx-card" style={{ maxWidth: 480, textAlign: 'center', padding: 32 }}>
          <div style={{ display: 'inline-flex', padding: 14, borderRadius: 999, background: '#fef2f2', color: '#dc2626', marginBottom: 16 }}>
            <ShieldAlert size={28} />
          </div>
          <h2 style={{ margin: '0 0 8px' }}>Role Access Restricted</h2>
          <p className="lx-muted" style={{ marginBottom: 16 }}>
            This portal requires role <strong>{requiredRole}</strong>. Signed in as{' '}
            <strong>{user?.email}</strong> with roles:{' '}
            <strong>{user?.roles?.length ? user.roles.join(', ') : 'NONE'}</strong>.
          </p>
          <div style={{ display: 'flex', flexDirection: 'column', gap: 8, marginBottom: 20 }}>
            {(user?.roles || []).map((r) => {
              const info = ROLE_PORTAL_PORTS[r];
              if (!info) return null;
              return (
                <a
                  key={r}
                  href={`http://localhost:${info.port}`}
                  className="lx-btn lx-btn-outline"
                  style={{ justifyContent: 'center' }}
                >
                  Open {info.label} (:{info.port})
                </a>
              );
            })}
          </div>
          <button type="button" className="lx-btn lx-btn-primary" onClick={() => void logout()} style={{ width: '100%', justifyContent: 'center' }}>
            <LogOut size={16} /> Sign Out
          </button>
        </div>
      </div>
    );
  }

  if (permission && !hasPermission(permission)) {
    return (
      <div className="lx-card" style={{ padding: 32, textAlign: 'center' }}>
        <h3>Permission Required</h3>
        <p className="lx-muted">
          Your current assignment does not include <code>{permission}</code>.
        </p>
      </div>
    );
  }

  return <>{children}</>;
}
