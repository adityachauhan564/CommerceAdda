import { createContext, useCallback, useContext, useEffect, useState, type ReactNode } from "react";
import { useQueryClient } from "@tanstack/react-query";
import { configureApiAuth, setApiAccessToken } from "@/lib/apiClient";
import { authApi } from "@/services/api";
import type { AuthResponse, UserRole, UserSummary } from "@/types/api";

interface AuthContextValue {
  user: UserSummary | null;
  accessToken: string | null;
  isAuthenticated: boolean;
  isInitializing: boolean;
  login: (email: string, password: string) => Promise<UserSummary>;
  register: (payload: {
    email: string;
    password: string;
    fullName: string;
    phone?: string;
  }) => Promise<UserSummary>;
  logout: () => Promise<void>;
  refreshSession: () => Promise<string | null>;
  hasRole: (role: UserRole) => boolean;
  hasAnyRole: (roles: UserRole[]) => boolean;
}

const SESSION_FLAG_KEY = "commerceadda_has_session";
const USER_STORAGE_KEY = "commerceadda_user";

const AuthContext = createContext<AuthContextValue | null>(null);

function loadStoredUser(): UserSummary | null {
  try {
    const raw = window.localStorage.getItem(USER_STORAGE_KEY);
    return raw ? (JSON.parse(raw) as UserSummary) : null;
  } catch {
    return null;
  }
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const queryClient = useQueryClient();
  const [accessToken, setAccessToken] = useState<string | null>(null);
  const [user, setUser] = useState<UserSummary | null>(() => loadStoredUser());
  const [isInitializing, setIsInitializing] = useState<boolean>(
    () => typeof window !== "undefined" && window.localStorage.getItem(SESSION_FLAG_KEY) === "1"
  );

  const applyAuth = useCallback((auth: AuthResponse) => {
    setAccessToken(auth.accessToken);
    setUser(auth.user);
    setApiAccessToken(auth.accessToken);
    window.localStorage.setItem(SESSION_FLAG_KEY, "1");
    window.localStorage.setItem(USER_STORAGE_KEY, JSON.stringify(auth.user));
  }, []);

  const clearAuth = useCallback(() => {
    setAccessToken(null);
    setUser(null);
    setApiAccessToken(null);
    window.localStorage.removeItem(SESSION_FLAG_KEY);
    window.localStorage.removeItem(USER_STORAGE_KEY);
    queryClient.clear();
  }, [queryClient]);

  const refreshSession = useCallback(async (): Promise<string | null> => {
    try {
      const res = await authApi.refresh();
      applyAuth(res);
      return res.accessToken;
    } catch {
      clearAuth();
      return null;
    }
  }, [applyAuth, clearAuth]);

  useEffect(() => {
    configureApiAuth({
      getAccessToken: () => accessToken,
      onRefresh: refreshSession,
      onAuthFailure: clearAuth,
    });
  }, [accessToken, refreshSession, clearAuth]);

  useEffect(() => {
    if (!isInitializing) {
      return;
    }
    let mounted = true;
    refreshSession().finally(() => {
      if (mounted) {
        setIsInitializing(false);
      }
    });
    return () => {
      mounted = false;
    };
  }, [isInitializing, refreshSession]);

  const login = async (email: string, password: string) => {
    const res = await authApi.login({ email, password });
    applyAuth(res);
    return res.user;
  };

  const register = async (payload: {
    email: string;
    password: string;
    fullName: string;
    phone?: string;
  }) => {
    const res = await authApi.register(payload);
    applyAuth(res);
    return res.user;
  };

  const logout = async () => {
    try {
      await authApi.logout();
    } catch {
      // Clear local session regardless of network failure
    }
    clearAuth();
  };

  const hasRole = (role: UserRole) => Boolean(user?.roles.includes(role));
  const hasAnyRole = (roles: UserRole[]) => Boolean(user?.roles.some((r) => roles.includes(r)));

  return (
    <AuthContext.Provider
      value={{
        user,
        accessToken,
        isAuthenticated: Boolean(user && accessToken),
        isInitializing,
        login,
        register,
        logout,
        refreshSession,
        hasRole,
        hasAnyRole,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error("useAuth must be used within AuthProvider");
  }
  return ctx;
}
