import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render } from '@testing-library/react';
import type { ReactElement } from 'react';
import { MemoryRouter } from 'react-router-dom';
import type { UserDto } from '../lib/api';
import { ToastProvider } from '../components/ui/Toast';
import { AuthContext, type AuthContextValue } from '../lib/auth';
import { ThemeProvider } from '../lib/theme';

export const testUser: UserDto = {
  id: 1, email: 'asha@example.com', fullName: 'Asha Patil', timezone: 'Asia/Kolkata', currency: 'INR',
  status: 'ACTIVE', emailVerified: true, roles: ['USER'], createdAt: '2026-01-01T00:00:00Z',
};

export function fakeAuth(overrides: Partial<AuthContextValue> = {}): AuthContextValue {
  return {
    status: 'authenticated', user: testUser,
    login: vi.fn().mockResolvedValue(undefined),
    register: vi.fn().mockResolvedValue(undefined),
    logout: vi.fn().mockResolvedValue(undefined),
    updateUser: vi.fn(),
    ...overrides,
  };
}

/** Renders a screen with router, query client, theme and a fake logged-in/out auth state. */
export function renderWithAuth(ui: ReactElement, auth: AuthContextValue = fakeAuth(), path = '/') {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <ThemeProvider>
        <ToastProvider>
          <AuthContext.Provider value={auth}>
            <MemoryRouter initialEntries={[path]}>{ui}</MemoryRouter>
          </AuthContext.Provider>
        </ToastProvider>
      </ThemeProvider>
    </QueryClientProvider>,
  );
}
