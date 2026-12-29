import React from 'react';
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { MatchdayOperationsPage } from './pages/MatchdayOperationsPage';
import { OfficiatingCompliancePage, ClubOperationsPage } from '@leaguenex/shared';
import { Bell, Calendar, LayoutDashboard, MapPin, Radio, Search, Trophy, User } from 'lucide-react';
import {
  AuthProvider,
  PrizeDistributionPage,
  SponsorshipContractsPage,
  ForgotPasswordPage,
  IntelligenceSuitePage,
  ReportBuilderPage,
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
import { LeagueAdminDashboard } from './pages/LeagueAdminDashboard';
import { LeaguesAndSeasonsPage } from './pages/LeaguesAndSeasonsPage';
import { CompetitionsPage } from './pages/CompetitionsPage';
import { VenuesAndFixturesPage } from './pages/VenuesAndFixturesPage';
import { SponsorsAndAdsPage } from './pages/SponsorsAndAdsPage';

const BRANDING: PortalBranding = {
  appName: 'LEAGUENEX',
  subtitle: 'League Operations Portal',
  accentColor: '#2563eb',
  logoText: 'LG',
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
      { to: '/scheduler', label: 'Schedule & Reminders', icon: <Bell size={17} /> },
      { to: '/intelligence', label: 'Intelligence Suite', icon: <Bell size={17} /> },
      { to: '/bi-reports', label: 'BI & Report Builder', icon: <Bell size={17} /> },
      { to: '/matchday-ops', label: 'Matchday Operations', icon: <Bell size={17} /> },
      { to: '/live-scorecard', label: 'Live Scorecard', icon: <Bell size={17} /> },
      { to: '/communication', label: 'Announcements & Chat', icon: <Bell size={17} /> },
      { to: '/performance-points', label: 'Performance Points', icon: <Bell size={17} /> },
      { to: '/hub', label: 'Community & ML Hub', icon: <Bell size={17} /> },
    ],
  },
  {
    id: 'league',
    title: 'LEAGUE OPS',
    defaultOpen: true,
    items: [
      { to: '/leagues', label: 'Leagues & Seasons', icon: <Trophy size={17} />, permission: 'LEAGUE_READ' },
      { to: '/competitions', label: 'Competitions & Stages', icon: <Calendar size={17} />, permission: 'LEAGUE_READ' },
      { to: '/venues-fixtures', label: 'Venues & Fixtures', icon: <MapPin size={17} />, permission: 'LEAGUE_READ' },
    ],
  },
  {
    id: 'matches',
    title: 'MATCHES & STANDINGS',
    defaultOpen: true,
    items: [
      { to: '/matches', label: 'Live Matches & Verify', icon: <Radio size={17} />, permission: 'MATCH_OPERATE' },
      { to: '/sponsors-ads', label: 'Sponsors & Ads', icon: <Trophy size={17} /> },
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
    <AuthProvider requiredRole="LEAGUE_ADMIN" storagePrefix="lx_league_admin">
      <BrowserRouter>
        <Routes>
          <Route path="/login" element={<LoginPage branding={BRANDING} />} />
          <Route path="/register" element={<RegisterPage branding={BRANDING} />} />
          <Route path="/forgot-password" element={<ForgotPasswordPage branding={BRANDING} />} />

          <Route path="/" element={<PortalFrame><LeagueAdminDashboard /></PortalFrame>} />
          <Route path="/profile" element={<PortalFrame><ProfilePage /></PortalFrame>} />
          <Route path="/search" element={<PortalFrame><SearchPage /></PortalFrame>} />
          <Route path="/notifications" element={<PortalFrame><NotificationsPage /></PortalFrame>} />
          <Route path="/scheduler" element={<PortalFrame><SchedulerAutomationPage /></PortalFrame>} />
          <Route path="/intelligence" element={<PortalFrame><IntelligenceSuitePage /></PortalFrame>} />
          <Route path="/bi-reports" element={<PortalFrame><ReportBuilderPage /></PortalFrame>} />
          <Route path="/matchday-ops" element={<PortalFrame><MatchdayOperationsPage /></PortalFrame>} />
          <Route path="/officiating-compliance" element={<PortalFrame><OfficiatingCompliancePage mode="LEAGUE_ADMIN" /></PortalFrame>} />
          <Route path="/club-operations" element={<PortalFrame><ClubOperationsPage mode="LEAGUE_ADMIN" /></PortalFrame>} />
          <Route path="/live-scorecard" element={<PortalFrame><LiveScorecardPage /></PortalFrame>} />
          <Route path="/communication" element={<PortalFrame><TeamCommunicationPage /></PortalFrame>} />
          <Route path="/performance-points" element={<PortalFrame><PerformancePointsPage /></PortalFrame>} />
          <Route path="/hub" element={<PortalFrame><PlatformHubPage /></PortalFrame>} />
          <Route path="/leagues" element={<PortalFrame><LeaguesAndSeasonsPage /></PortalFrame>} />
          <Route path="/competitions" element={<PortalFrame><CompetitionsPage /></PortalFrame>} />
          <Route path="/venues-fixtures" element={<PortalFrame><VenuesAndFixturesPage /></PortalFrame>} />
          <Route path="/matches" element={<PortalFrame><MatchLiveConsolePage canVerify /></PortalFrame>} />
          <Route path="/sponsors-ads" element={<PortalFrame><SponsorsAndAdsPage /></PortalFrame>} />
          <Route path="/sponsorship/contracts" element={<PortalFrame><SponsorshipContractsPage /></PortalFrame>} />
          <Route path="/prizes/pools" element={<PortalFrame><PrizeDistributionPage /></PortalFrame>} />
          <Route path="/standings" element={<PortalFrame><StandingsRankingsPage canRecalculate /></PortalFrame>} />

          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </BrowserRouter>
    </AuthProvider>
  );
}
