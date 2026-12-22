import React from 'react';
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import {
  Activity,
  Bell,
  Building2,
  FolderLock,
  LayoutDashboard,
  Search,
  Settings,
  Shield,
  Trophy,
  User,
  Users,
} from 'lucide-react';
import {
  AuthProvider,
  FinanceLedgerPage,
  SubscriptionsPage,
  FileVaultPage,
  ForgotPasswordPage,
  IntelligenceSuitePage,
  ReportBuilderPage,
  LiveScorecardPage,
  LoginPage,
  PerformancePointsPage,
  MatchLiveConsolePage,
  NavGroup,
  NotificationsPage,
  PlatformHubPage,
  PortalBranding,
  PortalLayout,
  ProfilePage,
  ProtectedRoute,
  RegisterPage,
  SchedulerAutomationPage,
  SearchPage,
  StandingsRankingsPage,
  TeamCommunicationPage,
} from '@leaguenex/shared';
import { SuperAdminDashboard } from './pages/SuperAdminDashboard';
import { UsersAndRolesPage } from './pages/UsersAndRolesPage';
import { OrganizationsAndSportsPage } from './pages/OrganizationsAndSportsPage';
import { SystemOpsPage } from './pages/SystemOpsPage';
import { FanManagementPage } from './pages/FanManagementPage';

const BRANDING: PortalBranding = {
  appName: 'LEAGUENEX',
  subtitle: 'Platform Admin Portal',
  accentColor: '#f59e0b',
  logoText: 'LX',
};

const NAV_GROUPS: NavGroup[] = [
  {
    id: 'main',
    title: 'MAIN',
    defaultOpen: true,
    items: [
      { to: '/', label: 'Dashboard', icon: <LayoutDashboard size={17} /> },
      { to: '/profile', label: 'My Profile', icon: <User size={17} /> },
      { to: '/search', label: 'Global Search', icon: <Search size={17} /> },
      { to: '/notifications', label: 'Notifications', icon: <Bell size={17} /> },
      { to: '/scheduler', label: 'Scheduler & Reminders', icon: <Activity size={17} /> },
      { to: '/intelligence', label: 'Intelligence Suite', icon: <Trophy size={17} /> },
      { to: '/bi-reports', label: 'BI & Report Builder', icon: <Trophy size={17} /> },
      { to: '/live-scorecard', label: 'Live Scorecard', icon: <Activity size={17} /> },
      { to: '/communication', label: 'Announcements & Chat', icon: <Bell size={17} /> },
      { to: '/performance-points', label: 'Performance Points', icon: <Trophy size={17} /> },
      { to: '/hub', label: 'Community & ML Hub', icon: <Bell size={17} /> },
    ],
  },
  {
    id: 'identity',
    title: 'IDENTITY & ACCESS',
    defaultOpen: true,
    items: [
      { to: '/users', label: 'Users & Roles', icon: <Users size={17} />, permission: 'IDENTITY_MANAGE' },
      { to: '/fans', label: 'Global Fan Management', icon: <Users size={17} />, permission: 'IDENTITY_MANAGE' },
    ],
  },
  {
    id: 'platform',
    title: 'PLATFORM CONFIG',
    defaultOpen: true,
    items: [
      { to: '/orgs-sports', label: 'Orgs & Sports', icon: <Building2 size={17} />, permission: 'IDENTITY_MANAGE' },
      { to: '/system-ops', label: 'Settings, Audit & Outbox', icon: <Settings size={17} />, permission: 'IDENTITY_MANAGE' },
    ],
  },
  {
    id: 'security',
    title: 'FILES & OVERSIGHT',
    defaultOpen: false,
    items: [
      { to: '/files', label: 'File Vault & Scan', icon: <FolderLock size={17} />, permission: 'IDENTITY_MANAGE' },
      { to: '/matches', label: 'Match & Result Oversight', icon: <Activity size={17} />, permission: 'MATCH_OPERATE' },
      { to: '/standings', label: 'Standings & Rankings', icon: <Trophy size={17} /> },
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
    <AuthProvider requiredRole="SUPER_ADMIN" storagePrefix="lx_super_admin">
      <BrowserRouter>
        <Routes>
          <Route path="/login" element={<LoginPage branding={BRANDING} />} />
          <Route path="/register" element={<RegisterPage branding={BRANDING} />} />
          <Route path="/forgot-password" element={<ForgotPasswordPage branding={BRANDING} />} />

          <Route path="/" element={<PortalFrame><SuperAdminDashboard /></PortalFrame>} />
          <Route path="/profile" element={<PortalFrame><ProfilePage /></PortalFrame>} />
          <Route path="/search" element={<PortalFrame><SearchPage /></PortalFrame>} />
          <Route path="/notifications" element={<PortalFrame><NotificationsPage /></PortalFrame>} />
          <Route path="/scheduler" element={<PortalFrame><SchedulerAutomationPage /></PortalFrame>} />
          <Route path="/intelligence" element={<PortalFrame><IntelligenceSuitePage /></PortalFrame>} />
          <Route path="/bi-reports" element={<PortalFrame><ReportBuilderPage /></PortalFrame>} />
          <Route path="/live-scorecard" element={<PortalFrame><LiveScorecardPage /></PortalFrame>} />
          <Route path="/communication" element={<PortalFrame><TeamCommunicationPage /></PortalFrame>} />
          <Route path="/performance-points" element={<PortalFrame><PerformancePointsPage /></PortalFrame>} />
          <Route path="/hub" element={<PortalFrame><PlatformHubPage /></PortalFrame>} />
          <Route path="/users" element={<PortalFrame><UsersAndRolesPage /></PortalFrame>} />
          <Route path="/fans" element={<PortalFrame><FanManagementPage /></PortalFrame>} />
          <Route path="/orgs-sports" element={<PortalFrame><OrganizationsAndSportsPage /></PortalFrame>} />
          <Route path="/system-ops" element={<PortalFrame><SystemOpsPage /></PortalFrame>} />
          <Route path="/billing/plans" element={<PortalFrame><SubscriptionsPage /></PortalFrame>} />
          <Route path="/finance/ledger" element={<PortalFrame><FinanceLedgerPage /></PortalFrame>} />
          <Route path="/files" element={<PortalFrame><FileVaultPage canScan /></PortalFrame>} />
          <Route path="/matches" element={<PortalFrame><MatchLiveConsolePage canVerify /></PortalFrame>} />
          <Route path="/standings" element={<PortalFrame><StandingsRankingsPage canRecalculate /></PortalFrame>} />

          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </BrowserRouter>
    </AuthProvider>
  );
}
