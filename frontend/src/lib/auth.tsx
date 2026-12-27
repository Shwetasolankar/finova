import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react';
import { getData, postData, refreshSession, setSessionExpiredHandler, type AuthResponse, type UserDto } from './api';
import { session } from './session';

export type AuthStatus = 'loading' | 'authenticated' | 'anonymous';

export interface AuthContextValue {
  status: AuthStatus;
  user: UserDto | null;
  login: (email: string, password: string) => Promise<void>;
  register: (input: { fullName: string; email: string; password: string }) => Promise<void>;
  logout: () => Promise<void>;
  /** Replaces the stored user after a profile change so the header updates. */
  updateUser: (user: UserDto) => void;
}

export const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [status, setStatus] = useState<AuthStatus>('loading');
  const [user, setUser] = useState<UserDto | null>(null);

  const endSession = useCallback(() => {
    session.clear();
    setUser(null);
    setStatus('anonymous');
  }, []);

  // On first load: if a refresh token exists, try to restore the session.
  useEffect(() => {
    setSessionExpiredHandler(endSession);
    let cancelled = false;
    (async () => {
      if (!session.getRefreshToken()) { setStatus('anonymous'); return; }
      try {
        if (!(await refreshSession())) throw new Error('refresh failed');
        const me = await getData<UserDto>('/auth/me');
        if (!cancelled) { setUser(me); setStatus('authenticated'); }
      } catch {
        if (!cancelled) endSession();
      }
    })();
    return () => { cancelled = true; };
  }, [endSession]);

  const login = useCallback(async (email: string, password: string) => {
    const data = await postData<AuthResponse>('/auth/login', { email, password });
    session.setAccessToken(data.accessToken);
    session.setRefreshToken(data.refreshToken);
    setUser(data.user);
    setStatus('authenticated');
  }, []);

  const register = useCallback(async (input: { fullName: string; email: string; password: string }) => {
    const timezone = Intl.DateTimeFormat().resolvedOptions().timeZone;
    await postData('/auth/register', { ...input, timezone });
  }, []);

  const logout = useCallback(async () => {
    const refreshToken = session.getRefreshToken();
    try {
      if (refreshToken) await postData('/auth/logout', { refreshToken });
    } catch { /* the local session ends either way */ }
    endSession();
  }, [endSession]);

  const updateUser = useCallback((next: UserDto) => setUser(next), []);

  const value = useMemo(
    () => ({ status, user, login, register, logout, updateUser }),
    [status, user, login, register, logout, updateUser],
  );
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used inside AuthProvider');
  return ctx;
}
