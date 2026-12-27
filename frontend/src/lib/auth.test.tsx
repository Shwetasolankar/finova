import { act, render, screen, waitFor } from '@testing-library/react';
import { AuthProvider, useAuth } from './auth';
import * as api from './api';
import { session } from './session';

const user = { id: 1, email: 'a@x.com', fullName: 'Asha', timezone: 'Asia/Kolkata', currency: 'INR',
  status: 'ACTIVE', emailVerified: true, roles: ['USER'], createdAt: '' };

function Probe() {
  const { status, user: u, login, logout } = useAuth();
  return (
    <div>
      <p data-testid="status">{status}</p>
      <p data-testid="name">{u?.fullName ?? '-'}</p>
      <button onClick={() => void login('a@x.com', 'Secret123')}>login</button>
      <button onClick={() => void logout()}>logout</button>
    </div>
  );
}

describe('AuthProvider', () => {
  beforeEach(() => session.clear());
  afterEach(() => vi.restoreAllMocks());

  it('is anonymous when no refresh token is stored', async () => {
    render(<AuthProvider><Probe /></AuthProvider>);
    await waitFor(() => expect(screen.getByTestId('status')).toHaveTextContent('anonymous'));
  });

  it('login stores tokens and logout clears them', async () => {
    vi.spyOn(api, 'postData').mockImplementation(async (url: string) => {
      if (url === '/auth/login') return { accessToken: 'access-1', refreshToken: 'refresh-1', tokenType: 'Bearer', expiresInSeconds: 900, user } as never;
      return null as never;
    });
    render(<AuthProvider><Probe /></AuthProvider>);
    await waitFor(() => expect(screen.getByTestId('status')).toHaveTextContent('anonymous'));

    await act(async () => { screen.getByText('login').click(); });
    await waitFor(() => expect(screen.getByTestId('status')).toHaveTextContent('authenticated'));
    expect(screen.getByTestId('name')).toHaveTextContent('Asha');
    expect(session.getAccessToken()).toBe('access-1');
    expect(session.getRefreshToken()).toBe('refresh-1');

    await act(async () => { screen.getByText('logout').click(); });
    await waitFor(() => expect(screen.getByTestId('status')).toHaveTextContent('anonymous'));
    expect(session.getAccessToken()).toBeNull();
    expect(session.getRefreshToken()).toBeNull();
  });
});
