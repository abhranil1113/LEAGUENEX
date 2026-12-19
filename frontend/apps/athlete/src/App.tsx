import React from 'react';
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { Award, Bell, LayoutDashboard, Search, Trophy, User } from 'lucide-react';
import {
  AthleteHealthPage,
  AuthProvider,
  MedicalRehabPage,
  TrainingAttendancePage,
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
  StandingsRankingsPage,
} from '@leaguenex/shared';
import { AthleteDashboard } from './pages/AthleteDashboard';
import { AthleteSelfServicePage } from './pages/AthleteSelfServicePage';

const BRANDING: PortalBranding = {
  appName: 'LEAGUENEX',
  subtitle: 'Athlete Self-Service Portal',
  accentColor: '#0891b2',
  logoText: 'AT',
};

const NAV_GROUPS: NavGroup[] = [
  {
    id: 'main',
    title: 'MAIN',
    defaultOpen: true,
    items: [
      { to: '/', label: 'Dashboard', icon: <LayoutDashboard size={17} /> },
      { to: '/profile', label: 'Account & Sessions', icon: <User size={17} /> },
      { to: '/notifications', label: 'Notifications', icon: <Bell size={17} /> },
      { to: '/scheduler', label: 'My Schedule', icon: <Bell size={17} /> },
      { to: '/intelligence', label: 'Intelligence Suite', icon: <Bell size={17} /> },
      { to: '/live-scorecard', label: 'Live Scorecard', icon: <Bell size={17} /> },
      { to: '/communication', label: 'Team Chat & Announcements', icon: <Bell size={17} /> },
      { to: '/performance-points', label: 'My Performance Points', icon: <Bell size={17} /> },
      { to: '/hub', label: 'Community & ML Hub', icon: <Bell size={17} /> },
    ],
  },
  {
    id: 'career',
    title: 'MY CAREER',
    defaultOpen: true,
    items: [
      { to: '/athlete-career', label: 'Athlete Profile & History', icon: <Award size={17} />, permission: 'ATHLETE_READ' },
      { to: '/health', label: 'Health & Fitness', icon: <Award size={17} /> },
      { to: '/training-attendance', label: 'Training & Attendance', icon: <Award size={17} /> },
      { to: '/standings', label: 'Standings & Rankings', icon: <Trophy size={17} /> },
      { to: '/search', label: 'Search', icon: <Search size={17} /> },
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
    <AuthProvider requiredRole="ATHLETE" storagePrefix="lx_athlete">
      <BrowserRouter>
        <Routes>
          <Route path="/login" element={<LoginPage branding={BRANDING} />} />
          <Route path="/register" element={<RegisterPage branding={BRANDING} />} />
          <Route path="/forgot-password" element={<ForgotPasswordPage branding={BRANDING} />} />

          <Route path="/" element={<PortalFrame><AthleteDashboard /></PortalFrame>} />
          <Route path="/profile" element={<PortalFrame><ProfilePage /></PortalFrame>} />
          <Route path="/notifications" element={<PortalFrame><NotificationsPage /></PortalFrame>} />
          <Route path="/scheduler" element={<PortalFrame><SchedulerAutomationPage /></PortalFrame>} />
          <Route path="/intelligence" element={<PortalFrame><IntelligenceSuitePage /></PortalFrame>} />
          <Route path="/live-scorecard" element={<PortalFrame><LiveScorecardPage /></PortalFrame>} />
          <Route path="/communication" element={<PortalFrame><TeamCommunicationPage /></PortalFrame>} />
          <Route path="/performance-points" element={<PortalFrame><PerformancePointsPage /></PortalFrame>} />
          <Route path="/hub" element={<PortalFrame><PlatformHubPage /></PortalFrame>} />
          <Route path="/athlete-career" element={<PortalFrame><AthleteSelfServicePage /></PortalFrame>} />
          <Route path="/health" element={<PortalFrame><AthleteHealthPage /></PortalFrame>} />
          <Route path="/training-attendance" element={<PortalFrame><TrainingAttendancePage mode="ATHLETE" /></PortalFrame>} />
          <Route path="/medical/clearances" element={<PortalFrame><MedicalRehabPage /></PortalFrame>} />
          <Route path="/standings" element={<PortalFrame><StandingsRankingsPage /></PortalFrame>} />
          <Route path="/search" element={<PortalFrame><SearchPage /></PortalFrame>} />

          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </BrowserRouter>
    </AuthProvider>
  );
}
