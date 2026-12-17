import React, { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import { createLeaguenexApi, LeaguenexApi } from '../api';
import { createBrowserTokenStore, createHttpClient } from '../api/http';
import type { LoginRequest, RegisterRequest } from '../api/modules/auth.api';
import type { RoleCode, UserSummary } from '../types/common';
import { LeaguenexStompClient } from '../websocket/stompClient';

interface AuthContextValue {
  user: UserSummary | null;
  permissions: string[];
  isAuthenticated: boolean;
  isLoading: boolean;
  hasRequiredRole: boolean;
  requiredRole: RoleCode;
  api: LeaguenexApi;
  stomp: LeaguenexStompClient;
  unreadNotifications: number;
  refreshUnreadCount: () => Promise<void>;
  hasPermission: (permission: string) => boolean;
  login: (req: LoginRequest) => Promise<void>;
  register: (req: RegisterRequest) => Promise<void>;
  logout: () => Promise<void>;
  refreshProfile: () => Promise<void>;
}

const AuthContext = createContext<AuthContextValue | null>(null);

function decodePermissionsFromJwt(token: string | null): string[] {
  if (!token) return [];
  try {
    const parts = token.split('.');
    if (parts.length !== 3) return [];
    const payload = JSON.parse(atob(parts[1].replace(/-/g, '+').replace(/_/g, '/')));
    return Array.isArray(payload.permissions) ? payload.permissions.map(String) : [];
  } catch {
    return [];
  }
}

export function AuthProvider({
  requiredRole,
  storagePrefix,
  children,
}: {
  requiredRole: RoleCode;
  storagePrefix: string;
  children: React.ReactNode;
}) {
  const tokenStore = useMemo(() => createBrowserTokenStore(storagePrefix), [storagePrefix]);
  const [user, setUser] = useState<UserSummary | null>(() => {
    const raw = localStorage.getItem(`${storagePrefix}:user`);
    try {
      return raw ? (JSON.parse(raw) as UserSummary) : null;
    } catch {
      return null;
    }
  });
  const [permissions, setPermissions] = useState<string[]>(() =>
    decodePermissionsFromJwt(tokenStore.getAccessToken())
  );
  const [isLoading, setIsLoading] = useState<boolean>(false);
  const [unreadNotifications, setUnreadNotifications] = useState<number>(0);

  const handleSessionExpired = useCallback(() => {
    tokenStore.clear();
    setUser(null);
    setPermissions([]);
    setUnreadNotifications(0);
  }, [tokenStore]);

  const http = useMemo(
    () => createHttpClient(tokenStore, handleSessionExpired),
    [tokenStore, handleSessionExpired]
  );
  const api = useMemo(() => createLeaguenexApi(http), [http]);
  const stomp = useMemo(() => new LeaguenexStompClient(), []);

  const refreshUnreadCount = useCallback(async () => {
    if (!tokenStore.getAccessToken()) return;
    try {
      const res = await api.disciplineNotifyAnalytics.countUnreadNotifications();
      setUnreadNotifications(res.unreadCount ?? 0);
    } catch {
      // Ignore if backend is offline or notification count fails
    }
  }, [api, tokenStore]);

  const refreshProfile = useCallback(async () => {
    if (!tokenStore.getAccessToken()) return;
    setIsLoading(true);
    try {
      const me = await api.auth.getMe();
      setUser(me);
      localStorage.setItem(`${storagePrefix}:user`, JSON.stringify(me));
      setPermissions(decodePermissionsFromJwt(tokenStore.getAccessToken()));
      await refreshUnreadCount();
    } catch {
      // Keep current state; interceptor handles 401 expiry
    } finally {
      setIsLoading(false);
    }
  }, [api, tokenStore, storagePrefix, refreshUnreadCount]);

  useEffect(() => {
    const onStorage = (event: StorageEvent) => {
      if (
        event.key === null ||
        event.key === `${storagePrefix}:user` ||
        event.key === `${storagePrefix}:accessToken`
      ) {
        const rawUser = localStorage.getItem(`${storagePrefix}:user`);
        try {
          setUser(rawUser ? (JSON.parse(rawUser) as UserSummary) : null);
        } catch {
          setUser(null);
        }
        setPermissions(decodePermissionsFromJwt(tokenStore.getAccessToken()));
      }
    };
    window.addEventListener('storage', onStorage);
    return () => window.removeEventListener('storage', onStorage);
  }, [storagePrefix, tokenStore]);

  useEffect(() => {
    if (user && tokenStore.getAccessToken()) {
      void refreshUnreadCount();
      stomp.connect(
        () => tokenStore.getAccessToken(),
        () => {
          stomp.subscribeUserNotifications(() => {
            setUnreadNotifications((c) => c + 1);
          });
        }
      );
      return () => {
        stomp.disconnect();
      };
    }
    return undefined;
  }, [user, tokenStore, stomp, refreshUnreadCount]);

  const login = useCallback(
    async (req: LoginRequest) => {
      const res = await api.auth.login(req);
      tokenStore.setTokens(res);
      setUser(res.user);
      setPermissions(decodePermissionsFromJwt(res.accessToken));
      await refreshUnreadCount();
    },
    [api, tokenStore, refreshUnreadCount]
  );

  const register = useCallback(
    async (req: RegisterRequest) => {
      const res = await api.auth.register(req);
      tokenStore.setTokens(res);
      setUser(res.user);
      setPermissions(decodePermissionsFromJwt(res.accessToken));
    },
    [api, tokenStore]
  );

  const logout = useCallback(async () => {
    const refreshToken = tokenStore.getRefreshToken();
    try {
      if (refreshToken) {
        await api.auth.logout(refreshToken);
      }
    } catch {
      // Always clear local session even if remote logout fails
    } finally {
      stomp.disconnect();
      handleSessionExpired();
    }
  }, [api, tokenStore, stomp, handleSessionExpired]);

  const hasPermission = useCallback(
    (perm: string) => permissions.includes(perm),
    [permissions]
  );

  const hasRequiredRole = Boolean(user?.roles?.includes(requiredRole));

  const value: AuthContextValue = {
    user,
    permissions,
    isAuthenticated: Boolean(user && tokenStore.getAccessToken()),
    isLoading,
    hasRequiredRole,
    requiredRole,
    api,
    stomp,
    unreadNotifications,
    refreshUnreadCount,
    hasPermission,
    login,
    register,
    logout,
    refreshProfile,
  };

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error('useAuth must be used inside AuthProvider');
  }
  return ctx;
}
