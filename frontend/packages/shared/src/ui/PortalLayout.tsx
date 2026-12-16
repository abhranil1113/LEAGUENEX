import React, { useState } from 'react';
import { NavLink, useLocation } from 'react-router-dom';
import { Bell, ChevronDown, ChevronUp, LogOut, Menu } from 'lucide-react';
import { useAuth } from '../auth/AuthContext';
import type { GenericRecord } from '../types/common';

export interface NavItem {
  to: string;
  label: string;
  icon: React.ReactNode;
  permission?: string;
}

export interface NavGroup {
  id: string;
  title: string;
  defaultOpen?: boolean;
  items: NavItem[];
}

export interface PortalBranding {
  appName: string;
  subtitle: string;
  accentColor: string;
  logoText: string;
}

export function PortalLayout({
  branding,
  groups,
  pageTitle,
  children,
}: {
  branding: PortalBranding;
  groups: NavGroup[];
  pageTitle?: string;
  children: React.ReactNode;
}) {
  const { user, hasPermission, unreadNotifications, refreshUnreadCount, logout, api } = useAuth();
  const location = useLocation();
  const [sidebarOpen, setSidebarOpen] = useState(false);
  const [notifOpen, setNotifOpen] = useState(false);
  const [recentNotifs, setRecentNotifs] = useState<GenericRecord[]>([]);
  const [expanded, setExpanded] = useState<Record<string, boolean>>(() => {
    const initial: Record<string, boolean> = {};
    for (const g of groups) {
      initial[g.id] = g.defaultOpen ?? true;
    }
    return initial;
  });

  const visibleGroups = groups
    .map((g) => ({
      ...g,
      items: g.items.filter((item) => !item.permission || hasPermission(item.permission)),
    }))
    .filter((g) => g.items.length > 0);

  const currentNavItem = visibleGroups
    .flatMap((g) => g.items)
    .find((item) => item.to === location.pathname || (item.to !== '/' && location.pathname.startsWith(item.to)));

  const resolvedTitle = pageTitle || currentNavItem?.label || 'Dashboard';

  const initials = `${user?.firstName?.[0] || 'L'}${user?.lastName?.[0] || 'X'}`.toUpperCase();

  const toggleBell = async () => {
    const next = !notifOpen;
    setNotifOpen(next);
    if (next) {
      try {
        const res = await api.disciplineNotifyAnalytics.listNotifications({ page: 0, size: 5 });
        setRecentNotifs(res.content || []);
        await refreshUnreadCount();
      } catch {
        setRecentNotifs([]);
      }
    }
  };

  return (
    <div className="lx-shell">
      <aside className={`lx-sidebar ${sidebarOpen ? 'open' : ''}`}>
        <div className="lx-brand">
          <div className="lx-brand-logo" style={{ background: branding.accentColor }}>
            {branding.logoText}
          </div>
          <div className="lx-brand-title">{branding.appName}</div>
          <div className="lx-brand-subtitle">{branding.subtitle}</div>
        </div>

        <div className="lx-user-pill">
          <div className="lx-avatar">
            {initials}
            <span className="lx-online-dot" />
          </div>
          <div style={{ minWidth: 0 }}>
            <div style={{ fontSize: 13.5, fontWeight: 700, whiteSpace: 'nowrap', overflow: 'hidden', textOverflow: 'ellipsis' }}>
              {user?.firstName} {user?.lastName}
            </div>
            <div className="lx-muted" style={{ fontSize: 11.5, whiteSpace: 'nowrap', overflow: 'hidden', textOverflow: 'ellipsis' }}>
              {user?.roles?.[0] || 'USER'}
            </div>
          </div>
        </div>

        <nav className="lx-nav-groups" aria-label="Portal Navigation">
          {visibleGroups.map((group) => {
            const isOpen = expanded[group.id] ?? true;
            return (
              <div key={group.id}>
                <button
                  type="button"
                  className="lx-nav-group-btn"
                  aria-expanded={isOpen}
                  onClick={() => setExpanded((prev) => ({ ...prev, [group.id]: !isOpen }))}
                >
                  <span>{group.title}</span>
                  {isOpen ? <ChevronUp size={14} /> : <ChevronDown size={14} />}
                </button>
                {isOpen && (
                  <div className="lx-nav-items">
                    {group.items.map((item) => (
                      <NavLink
                        key={item.to}
                        to={item.to}
                        end={item.to === '/'}
                        onClick={() => setSidebarOpen(false)}
                        className={({ isActive }) => `lx-nav-link ${isActive ? 'active' : ''}`}
                      >
                        {({ isActive }) => (
                          <>
                            <span className="lx-nav-link-left">
                              {item.icon}
                              <span>{item.label}</span>
                            </span>
                            {isActive && <span className="lx-active-dot" />}
                          </>
                        )}
                      </NavLink>
                    ))}
                  </div>
                )}
              </div>
            );
          })}
        </nav>

        <div className="lx-sidebar-footer">
          <button type="button" className="lx-signout-btn" onClick={() => void logout()}>
            <LogOut size={16} />
            <span>Sign Out</span>
          </button>
          <div className="lx-muted" style={{ fontSize: 11, textAlign: 'center', marginTop: 10 }}>
            © 2026 LEAGUENEX
          </div>
        </div>
      </aside>

      <div className="lx-main">
        <header className="lx-topbar">
          <div style={{ display: 'flex', alignItems: 'center', gap: 12 }}>
            <button
              type="button"
              className="lx-icon-btn"
              onClick={() => setSidebarOpen((v) => !v)}
              aria-label="Toggle navigation"
            >
              <Menu size={18} />
            </button>
            <div>
              <h1 className="lx-page-title">{resolvedTitle}</h1>
              <p className="lx-page-subtitle">Welcome back, {user?.firstName || 'Operator'}</p>
            </div>
          </div>

          <div className="lx-topbar-right">
            <button type="button" className="lx-icon-btn" onClick={() => void toggleBell()} aria-label="Notifications">
              <Bell size={18} />
              {unreadNotifications > 0 && <span className="lx-badge-count">{unreadNotifications}</span>}
            </button>
            {notifOpen && (
              <div
                className="lx-card"
                style={{ position: 'absolute', top: 46, right: 0, width: 320, zIndex: 60, padding: 14 }}
              >
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 8 }}>
                  <strong>Recent Notifications</strong>
                  <NavLink to="/notifications" onClick={() => setNotifOpen(false)} style={{ fontSize: 12, color: '#2563eb' }}>
                    View all
                  </NavLink>
                </div>
                {recentNotifs.length === 0 ? (
                  <p className="lx-muted" style={{ margin: 0 }}>No notifications</p>
                ) : (
                  <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
                    {recentNotifs.map((n) => (
                      <div key={String(n.id)} style={{ borderBottom: '1px solid #f1f5f9', paddingBottom: 6 }}>
                        <div style={{ fontSize: 13, fontWeight: 600 }}>{String(n.title || '')}</div>
                        <div className="lx-muted" style={{ fontSize: 12 }}>{String(n.message || '')}</div>
                      </div>
                    ))}
                  </div>
                )}
              </div>
            )}
            <div style={{ textAlign: 'right' }}>
              <div style={{ fontSize: 13, fontWeight: 700 }}>{user?.firstName} {user?.lastName}</div>
              <div className="lx-muted" style={{ fontSize: 11.5 }}>{user?.email}</div>
            </div>
            <div className="lx-avatar">{initials}</div>
          </div>
        </header>

        <main className="lx-content">{children}</main>
      </div>
    </div>
  );
}
