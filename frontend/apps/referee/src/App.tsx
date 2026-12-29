import React from 'react';
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { OfficiatingCompliancePage } from '@leaguenex/shared';
import { Bell, LayoutDashboard, Radio, ShieldAlert, User } from 'lucide-react';
import {
  AuthProvider,
  RefereeOpsPage,
  ForgotPasswordPage,
  IntelligenceSuitePage,
  LiveScorecardPage,
  LoginPage,
  PerformancePointsPage,
  TeamCommunicationPage,
  MatchLiveConsolePage,
  NavGroup,
  NotificationsPage,
  PlatformHubPage,
  SchedulerAutomationPage,
  PortalBranding,
  PortalLayout,
  ProfilePage,
  ProtectedRoute,
  RegisterPage,
} from '@leaguenex/shared';
import { RefereeDashboard } from './pages/RefereeDashboard';
import { RefereeDisciplinePage } from './pages/RefereeDisciplinePage';

const BRANDING: PortalBranding = {
  appName: 'LEAGUENEX',
  subtitle: 'Match Official Portal',
  accentColor: '#dc2626',
  logoText: 'RF',
};

const NAV_GROUPS: NavGroup[] = [
  {
    id: 'main',
    title: 'MAIN',
    defaultOpen: true,
    items: [
      { to: '/', label: 'Dashboard', icon: <LayoutDashboard size={17} /> },
      { to: '/profile', label: 'My Profile', icon: <User size={17} /> },
      { to: '/notifications', label: 'Notifications', icon: <Bell size={17} /> },
      { to: '/scheduler', label: 'My Assignments & Reminders', icon: <Bell size={17} /> },
      { to: '/intelligence', label: 'Intelligence Suite', icon: <Bell size={17} /> },
      { to: '/live-scorecard', label: 'Live Scorecard', icon: <Bell size={17} /> },
      { to: '/communication', label: 'Announcements & Chat', icon: <Bell size={17} /> },
      { to: '/performance-points', label: 'Performance Points', icon: <Bell size={17} /> },
      { to: '/hub', label: 'Community & ML Hub', icon: <Bell size={17} /> },
    ],
  },
  {
    id: 'officiating',
    title: 'OFFICIATING',
    defaultOpen: true,
    items: [
      { to: '/live-matches', label: 'Live Match Scorer', icon: <Radio size={17} />, permission: 'MATCH_OPERATE' },
      { to: '/discipline', label: 'Reports & Discipline', icon: <ShieldAlert size={17} />, permission: 'DISCIPLINE_MANAGE' },
    ],
  },
];

function PortalFrame({ children }: { children: React.ReactNode }) {
  return (
    <ProtectedRoute>
      <PortalLayout branding={BRANDING} groups={NAV_GROUPS}>
        {children}
      </PortalLayout>
    </ProtectedRoute>
  );
}

export function App() {
  return (
    <AuthProvider requiredRole="REFEREE" storagePrefix="lx_referee">
      <BrowserRouter>
        <Routes>
          <Route path="/login" element={<LoginPage branding={BRANDING} />} />
          <Route path="/register" element={<RegisterPage branding={BRANDING} />} />
          <Route path="/forgot-password" element={<ForgotPasswordPage branding={BRANDING} />} />

          <Route path="/" element={<PortalFrame><RefereeDashboard /></PortalFrame>} />
          <Route path="/profile" element={<PortalFrame><ProfilePage /></PortalFrame>} />
          <Route path="/notifications" element={<PortalFrame><NotificationsPage /></PortalFrame>} />
          <Route path="/scheduler" element={<PortalFrame><SchedulerAutomationPage /></PortalFrame>} />
          <Route path="/intelligence" element={<PortalFrame><IntelligenceSuitePage /></PortalFrame>} />
          <Route path="/live-scorecard" element={<PortalFrame><LiveScorecardPage /></PortalFrame>} />
          <Route path="/communication" element={<PortalFrame><TeamCommunicationPage /></PortalFrame>} />
          <Route path="/performance-points" element={<PortalFrame><PerformancePointsPage /></PortalFrame>} />
          <Route path="/hub" element={<PortalFrame><PlatformHubPage /></PortalFrame>} />
          <Route path="/live-matches" element={<PortalFrame><MatchLiveConsolePage /></PortalFrame>} />
          <Route path="/discipline" element={<PortalFrame><RefereeDisciplinePage /></PortalFrame>} />
          <Route path="/referees/ops" element={<PortalFrame><RefereeOpsPage mode="REFEREE" /></PortalFrame>} />
          <Route path="/officiating-compliance" element={<PortalFrame><OfficiatingCompliancePage mode="REFEREE" /></PortalFrame>} />

          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </BrowserRouter>
    </AuthProvider>
  );
}
