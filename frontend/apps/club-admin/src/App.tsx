import React from 'react';
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { SquadRosterPage, ClubOperationsPage } from '@leaguenex/shared';
import { ArrowLeftRight, Bell, FolderLock, LayoutDashboard, Search, Shield, User, Users } from 'lucide-react';
import {
  AcademyOpsPage,
  AuthProvider,
  TransferMarketPage,
  VenueBookingPage,
  TrainingAttendancePage,
  FileVaultPage,
  ForgotPasswordPage,
  IntelligenceSuitePage,
  LiveScorecardPage,
  LoginPage,
  PerformancePointsPage,
  TeamCommunicationPage,
  NavGroup,
  NotificationsPage,
  PlatformHubPage,
  SchedulerAutomationPage,
  PortalBranding,
  PortalLayout,
  ProfilePage,
  ProtectedRoute,
  RegisterPage,
  SearchPage,
} from '@leaguenex/shared';
import { ClubAdminDashboard } from './pages/ClubAdminDashboard';
import { ClubsAndTeamsPage } from './pages/ClubsAndTeamsPage';
import { AthletesAndRegistrationsPage } from './pages/AthletesAndRegistrationsPage';
import { ContractsAndTransfersPage } from './pages/ContractsAndTransfersPage';

const BRANDING: PortalBranding = {
  appName: 'LEAGUENEX',
  subtitle: 'Club & Squad Portal',
  accentColor: '#16a34a',
  logoText: 'CB',
};

const NAV_GROUPS: NavGroup[] = [
  {
    id: 'main',
    title: 'MAIN',
    defaultOpen: true,
    items: [
      { to: '/', label: 'Dashboard', icon: <LayoutDashboard size={17} /> },
      { to: '/profile', label: 'My Profile', icon: <User size={17} /> },
      { to: '/search', label: 'Search', icon: <Search size={17} /> },
      { to: '/notifications', label: 'Notifications', icon: <Bell size={17} /> },
      { to: '/scheduler', label: 'Club Schedule', icon: <Bell size={17} /> },
      { to: '/intelligence', label: 'Intelligence Suite', icon: <Bell size={17} /> },
      { to: '/live-scorecard', label: 'Live Scorecard', icon: <Bell size={17} /> },
      { to: '/communication', label: 'Announcements & Chat', icon: <Bell size={17} /> },
      { to: '/performance-points', label: 'Performance Points', icon: <Bell size={17} /> },
      { to: '/hub', label: 'Community & ML Hub', icon: <Bell size={17} /> },
    ],
  },
  {
    id: 'club',
    title: 'CLUB & ATHLETES',
    defaultOpen: true,
    items: [
      { to: '/clubs', label: 'Clubs & Teams', icon: <Shield size={17} />, permission: 'CLUB_READ' },
      { to: '/athletes', label: 'Athletes & Registrations', icon: <Users size={17} />, permission: 'ATHLETE_READ' },
      { to: '/training-attendance', label: 'Training & Attendance', icon: <Users size={17} />, permission: 'CLUB_READ' },
    ],
  },
  {
    id: 'deals',
    title: 'CONTRACTS & TRANSFERS',
    defaultOpen: true,
    items: [
      { to: '/transfers', label: 'Contracts & Transfers', icon: <ArrowLeftRight size={17} />, permission: 'CLUB_READ' },
      { to: '/files', label: 'Club File Vault', icon: <FolderLock size={17} />, permission: 'CLUB_WRITE' },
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
    <AuthProvider requiredRole="CLUB_ADMIN" storagePrefix="lx_club_admin">
      <BrowserRouter>
        <Routes>
          <Route path="/login" element={<LoginPage branding={BRANDING} />} />
          <Route path="/register" element={<RegisterPage branding={BRANDING} />} />
          <Route path="/forgot-password" element={<ForgotPasswordPage branding={BRANDING} />} />

          <Route path="/" element={<PortalFrame><ClubAdminDashboard /></PortalFrame>} />
          <Route path="/profile" element={<PortalFrame><ProfilePage /></PortalFrame>} />
          <Route path="/search" element={<PortalFrame><SearchPage /></PortalFrame>} />
          <Route path="/notifications" element={<PortalFrame><NotificationsPage /></PortalFrame>} />
          <Route path="/scheduler" element={<PortalFrame><SchedulerAutomationPage /></PortalFrame>} />
          <Route path="/intelligence" element={<PortalFrame><IntelligenceSuitePage /></PortalFrame>} />
          <Route path="/live-scorecard" element={<PortalFrame><LiveScorecardPage /></PortalFrame>} />
          <Route path="/communication" element={<PortalFrame><TeamCommunicationPage /></PortalFrame>} />
          <Route path="/performance-points" element={<PortalFrame><PerformancePointsPage /></PortalFrame>} />
          <Route path="/hub" element={<PortalFrame><PlatformHubPage /></PortalFrame>} />
          <Route path="/clubs" element={<PortalFrame><ClubsAndTeamsPage /></PortalFrame>} />
          <Route path="/athletes" element={<PortalFrame><AthletesAndRegistrationsPage /></PortalFrame>} />
          <Route path="/squad-roster" element={<PortalFrame><SquadRosterPage /></PortalFrame>} />
          <Route path="/club-operations" element={<PortalFrame><ClubOperationsPage mode="CLUB_ADMIN" /></PortalFrame>} />
          <Route path="/transfers" element={<PortalFrame><ContractsAndTransfersPage /></PortalFrame>} />
          <Route path="/training-attendance" element={<PortalFrame><TrainingAttendancePage mode="CLUB_ADMIN" /></PortalFrame>} />
          <Route path="/academy" element={<PortalFrame><AcademyOpsPage /></PortalFrame>} />
          <Route path="/transfers/market" element={<PortalFrame><TransferMarketPage /></PortalFrame>} />
          <Route path="/venues/book" element={<PortalFrame><VenueBookingPage /></PortalFrame>} />
          <Route path="/files" element={<PortalFrame><FileVaultPage defaultOwnerType="CLUB" /></PortalFrame>} />

          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </BrowserRouter>
    </AuthProvider>
  );
}
