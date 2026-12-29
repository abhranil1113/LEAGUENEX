import React from 'react';
import { Navigate, Route, Routes } from 'react-router-dom';
import { Compass, LayoutDashboard, Radio, Search, ShoppingBag, Ticket, TrendingUp, Trophy, User, Vote } from 'lucide-react';
import {
  AuthProvider,
  ForgotPasswordPage,
  LoginPage,
  NavGroup,
  PortalBranding,
  PortalLayout,
  ProfilePage,
  ProtectedRoute,
  SearchPage,
  StandingsRankingsPage,
} from '@leaguenex/shared';
import {
  FanDashboardPage,
  FanDirectoryPage,
  FanMatchCentrePage,
  FanPollsPage,
  FanProfilePage,
  FanRegisterPage,
} from './pages/FanPortalPages';
import { FanTicketingPage } from './pages/FanTicketingPage';
import { WinPredictorPage } from './pages/WinPredictorPage';
import { FanAchievementsPage, PrivateFantasyLeaguesPage } from './pages/FanAchievementsAndLeaguesPages';
import { FanEngagementPage } from './pages/FanEngagementPage';
import { MerchandiseShopPage } from '@leaguenex/shared';

const BRANDING: PortalBranding = {
  appName: 'LEAGUENEX',
  subtitle: 'Fans Portal',
  accentColor: '#7c3aed',
  logoText: 'FN',
};

const NAV_GROUPS: NavGroup[] = [
  {
    id: 'main',
    title: 'FAN HUB',
    defaultOpen: true,
    items: [
      { to: '/', label: 'Fan Hub', icon: <LayoutDashboard size={17} /> },
      { to: '/matches', label: 'Match Centre', icon: <Radio size={17} /> },
      { to: '/tickets', label: 'Match Tickets', icon: <Ticket size={17} /> },
      { to: '/shop', label: 'Merchandise Shop', icon: <ShoppingBag size={17} /> },
      { to: '/win-predictor', label: 'Match Win Predictor', icon: <TrendingUp size={17} /> },
      { to: '/achievements', label: 'Achievements', icon: <TrendingUp size={17} /> },
      { to: '/private-leagues', label: 'Private Leagues', icon: <TrendingUp size={17} /> },
      { to: '/engagement', label: 'Loyalty & Communities', icon: <Trophy size={17} /> },
      { to: '/polls', label: 'Fan Polls', icon: <Vote size={17} /> },
      { to: '/directory', label: 'Clubs, Teams & Athletes', icon: <Compass size={17} /> },
      { to: '/standings', label: 'Standings & Rankings', icon: <Trophy size={17} /> },
      { to: '/search', label: 'Search', icon: <Search size={17} /> },
    ],
  },
  {
    id: 'account',
    title: 'ACCOUNT',
    defaultOpen: true,
    items: [
      { to: '/fan-profile', label: 'Fan Profile', icon: <User size={17} /> },
      { to: '/profile', label: 'Sessions & Security', icon: <User size={17} /> },
    ],
  },
];

export default function App() {
  return (
    <AuthProvider requiredRole={'FAN' as any} storagePrefix="fan">
      <Routes>
        <Route path="/login" element={<LoginPage branding={BRANDING} />} />
        <Route path="/register" element={<FanRegisterPage />} />
        <Route path="/forgot-password" element={<ForgotPasswordPage branding={BRANDING} />} />
        <Route
          path="/*"
          element={
            <PortalLayout branding={BRANDING} groups={NAV_GROUPS}>
              <Routes>
                <Route path="/" element={<FanDashboardPage />} />
                <Route path="/matches" element={<FanMatchCentrePage />} />
                <Route path="/tickets" element={<FanTicketingPage />} />
                <Route path="/win-predictor" element={<WinPredictorPage />} />
                <Route path="/achievements" element={<FanAchievementsPage />} />
                <Route path="/private-leagues" element={<PrivateFantasyLeaguesPage />} />
                <Route path="/engagement" element={<FanEngagementPage />} />
                <Route path="/shop" element={<MerchandiseShopPage />} />
                <Route path="/polls" element={<FanPollsPage />} />
                <Route path="/directory" element={<FanDirectoryPage />} />
                <Route path="/standings" element={<StandingsRankingsPage />} />
                <Route path="/search" element={<SearchPage />} />
                <Route path="/fan-profile" element={<ProtectedRoute><FanProfilePage /></ProtectedRoute>} />
                <Route path="/profile" element={<ProtectedRoute><ProfilePage /></ProtectedRoute>} />
                <Route path="*" element={<Navigate to="/" replace />} />
              </Routes>
            </PortalLayout>
          }
        />
      </Routes>
    </AuthProvider>
  );
}
