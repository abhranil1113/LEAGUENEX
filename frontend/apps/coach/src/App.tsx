import React from 'react';
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { SquadRosterPage } from '@leaguenex/shared';
import { Bell, LayoutDashboard, Radio, Search, Trophy, User, Users } from 'lucide-react';
import {
  AuthProvider,
  TacticalPlannerPage,
  TrainingAttendancePage,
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
  SearchPage,
  StandingsRankingsPage,
} from '@leaguenex/shared';
import { CoachDashboard } from './pages/CoachDashboard';
import { CoachRosterPage } from './pages/CoachRosterPage';

const BRANDING: PortalBranding = {
  appName: 'LEAGUENEX',
  subtitle: 'Coach & Team Portal',
  accentColor: '#9333ea',
  logoText: 'CH',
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
      { to: '/scheduler', label: 'Training Schedule', icon: <Bell size={17} /> },
      { to: '/intelligence', label: 'Intelligence Suite', icon: <Bell size={17} /> },
      { to: '/live-scorecard', label: 'Live Scorecard', icon: <Bell size={17} /> },
      { to: '/communication', label: 'Announcements & Chat', icon: <Bell size={17} /> },
      { to: '/performance-points', label: 'Performance Points', icon: <Bell size={17} /> },
      { to: '/hub', label: 'Community & ML Hub', icon: <Bell size={17} /> },
    ],
  },
  {
    id: 'team',
    title: 'TEAM & MATCH PREP',
    defaultOpen: true,
    items: [
      { to: '/roster', label: 'Teams & Rosters', icon: <Users size={17} />, permission: 'CLUB_READ' },
      { to: '/training-attendance', label: 'Training & Attendance', icon: <Users size={17} /> },
      { to: '/matches', label: 'Match Console & Lineups', icon: <Radio size={17} />, permission: 'MATCH_OPERATE' },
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
    <AuthProvider requiredRole="COACH" storagePrefix="lx_coach">
      <BrowserRouter>
        <Routes>
          <Route path="/login" element={<LoginPage branding={BRANDING} />} />
          <Route path="/register" element={<RegisterPage branding={BRANDING} />} />
          <Route path="/forgot-password" element={<ForgotPasswordPage branding={BRANDING} />} />

          <Route path="/" element={<PortalFrame><CoachDashboard /></PortalFrame>} />
          <Route path="/profile" element={<PortalFrame><ProfilePage /></PortalFrame>} />
          <Route path="/search" element={<PortalFrame><SearchPage /></PortalFrame>} />
          <Route path="/notifications" element={<PortalFrame><NotificationsPage /></PortalFrame>} />
          <Route path="/scheduler" element={<PortalFrame><SchedulerAutomationPage /></PortalFrame>} />
          <Route path="/intelligence" element={<PortalFrame><IntelligenceSuitePage /></PortalFrame>} />
          <Route path="/live-scorecard" element={<PortalFrame><LiveScorecardPage /></PortalFrame>} />
          <Route path="/communication" element={<PortalFrame><TeamCommunicationPage /></PortalFrame>} />
          <Route path="/performance-points" element={<PortalFrame><PerformancePointsPage /></PortalFrame>} />
          <Route path="/hub" element={<PortalFrame><PlatformHubPage /></PortalFrame>} />
          <Route path="/roster" element={<PortalFrame><CoachRosterPage /></PortalFrame>} />
          <Route path="/squad-roster" element={<PortalFrame><SquadRosterPage /></PortalFrame>} />
          <Route path="/training-attendance" element={<PortalFrame><TrainingAttendancePage mode="COACH" /></PortalFrame>} />
          <Route path="/tactics/planner" element={<PortalFrame><TacticalPlannerPage /></PortalFrame>} />
          <Route path="/matches" element={<PortalFrame><MatchLiveConsolePage /></PortalFrame>} />
          <Route path="/standings" element={<PortalFrame><StandingsRankingsPage /></PortalFrame>} />

          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </BrowserRouter>
    </AuthProvider>
  );
}
