/**
 * Where the login tokens live.
 * - Access token (15 min): memory only, lost on page reload.
 * - Refresh token (7 days): localStorage, so reloading the page keeps you logged in.
 * Trade-off: localStorage can be read by injected scripts (XSS). React escapes output by default and we
 * set no HTML from user input, but an httpOnly cookie is the stricter option if we harden this later.
 */
const REFRESH_KEY = 'finova-refresh-token';
let accessToken: string | null = null;

export const session = {
  getAccessToken: () => accessToken,
  setAccessToken: (token: string | null) => { accessToken = token; },
  getRefreshToken(): string | null {
    try { return localStorage.getItem(REFRESH_KEY); } catch { return null; }
  },
  setRefreshToken(token: string | null) {
    try {
      if (token) localStorage.setItem(REFRESH_KEY, token);
      else localStorage.removeItem(REFRESH_KEY);
    } catch { /* storage unavailable */ }
  },
  clear() {
    accessToken = null;
    this.setRefreshToken(null);
  },
};
