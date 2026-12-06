import { createContext, useContext, useState, useCallback, useEffect, type ReactNode } from 'react';
import type { AuthUser } from '@/types';
import * as authService from '@/services/authService';
import * as profileService from '@/services/profileService';

interface AuthContextValue {
  user: AuthUser | null;
  isAuthenticated: boolean;
  profileCompleted: boolean;
  profileChecking: boolean;
  loading: boolean;
  login: (email: string, password: string) => Promise<AuthUser>;
  register: (data: authService.RegisterPayload) => Promise<AuthUser>;
  googleLogin: (idToken: string) => Promise<AuthUser>;
  logout: () => Promise<void>;
  refreshProfileStatus: () => Promise<boolean>;
  markProfileCompleted: () => void;
}

const AuthContext = createContext<AuthContextValue | undefined>(undefined);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<AuthUser | null>(() => authService.getCurrentUser());
  const [profileCompleted, setProfileCompleted] = useState<boolean>(() => {
    const u = authService.getCurrentUser();
    return u?.profileCompleted ?? true;
  });
  const [profileChecking, setProfileChecking] = useState<boolean>(() => !!authService.getCurrentUser());
  const [loading, setLoading] = useState(false);

  const refreshProfileStatus = useCallback(async (): Promise<boolean> => {
    if (!authService.getCurrentUser()) {
      setProfileCompleted(false);
      setProfileChecking(false);
      return false;
    }
    setProfileChecking(true);
    try {
      const status = await profileService.getProfileCompletionStatus();
      const completed = Boolean(status.profileCompleted);
      setProfileCompleted(completed);
      return completed;
    } catch {
      // Fallback to auth response flag if user-service is temporarily unreachable
      const current = authService.getCurrentUser();
      const fallback = current?.profileCompleted ?? true;
      setProfileCompleted(fallback);
      return fallback;
    } finally {
      setProfileChecking(false);
    }
  }, []);

  useEffect(() => {
    if (user) {
      void refreshProfileStatus();
    } else {
      setProfileCompleted(false);
      setProfileChecking(false);
    }
  }, [user?.id, refreshProfileStatus]);

  const resolveUserCompletion = async (u: AuthUser): Promise<AuthUser> => {
    try {
      const status = await profileService.getProfileCompletionStatus();
      const completed = Boolean(status.profileCompleted);
      setProfileCompleted(completed);
      return { ...u, profileCompleted: completed, profileStatus: completed ? 'ACTIVE' : 'PROFILE_INCOMPLETE' };
    } catch {
      const completed = u.profileCompleted ?? true;
      setProfileCompleted(completed);
      return u;
    }
  };

  const login = useCallback(async (email: string, password: string) => {
    setLoading(true);
    try {
      const u = await authService.login({ email, password });
      setUser(u);
      return await resolveUserCompletion(u);
    } finally {
      setLoading(false);
    }
  }, []);

  const register = useCallback(async (data: authService.RegisterPayload) => {
    setLoading(true);
    try {
      const u = await authService.register(data);
      setUser(u);
      return await resolveUserCompletion(u);
    } finally {
      setLoading(false);
    }
  }, []);

  const googleLogin = useCallback(async (idToken: string) => {
    setLoading(true);
    try {
      const u = await authService.googleLogin(idToken);
      setUser(u);
      return await resolveUserCompletion(u);
    } finally {
      setLoading(false);
    }
  }, []);

  const logout = useCallback(async () => {
    try {
      await authService.logout();
    } finally {
      setUser(null);
      setProfileCompleted(false);
      setProfileChecking(false);
    }
  }, []);

  const markProfileCompleted = useCallback(() => {
    setProfileCompleted(true);
    setProfileChecking(false);
  }, []);

  return (
    <AuthContext.Provider
      value={{
        user,
        isAuthenticated: !!user,
        profileCompleted,
        profileChecking,
        loading,
        login,
        register,
        googleLogin,
        logout,
        refreshProfileStatus,
        markProfileCompleted,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
}

// eslint-disable-next-line react-refresh/only-export-components
export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used within AuthProvider');
  return ctx;
}
