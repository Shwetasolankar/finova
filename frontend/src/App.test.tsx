import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { App } from './App';
import * as api from './lib/api';
import { emptyDashboard } from './test/fixtures';
import { fakeAuth, renderWithAuth } from './test/renderWithAuth';

describe('App shell (logged in)', () => {
  afterEach(() => vi.restoreAllMocks());

  it('shows the sidebar navigation and the user name', () => {
    vi.spyOn(api, 'getData').mockResolvedValue(emptyDashboard);
    renderWithAuth(<App />);
    const nav = screen.getByRole('navigation', { name: 'Main' });
    expect(nav).toHaveTextContent('Transactions');
    expect(nav).toHaveTextContent('Wallets');
    expect(screen.getByText('Asha Patil')).toBeInTheDocument();
  });

  it('shows an error state with retry when the API is down', async () => {
    vi.spyOn(api, 'getData').mockRejectedValue(new Error('Cannot reach the FINOVA server.'));
    renderWithAuth(<App />);
    expect(await screen.findByRole('alert')).toHaveTextContent('Cannot reach the FINOVA server.');
    expect(screen.getByRole('button', { name: 'Try again' })).toBeInTheDocument();
  });

  it('says honestly that unbuilt screens are not built yet', () => {
    renderWithAuth(<App />, fakeAuth(), '/notifications');
    expect(screen.getByText('Notifications is not built yet')).toBeInTheDocument();
    expect(screen.getByText(/planned for Phase 14/)).toBeInTheDocument();
  });

  it('opens the settings screen', async () => {
    vi.spyOn(api, 'getData').mockResolvedValue({ content: [], page: 0, size: 10, totalElements: 0, totalPages: 0 });
    renderWithAuth(<App />, fakeAuth(), '/settings');
    expect(await screen.findByRole('heading', { name: 'Settings' })).toBeInTheDocument();
  });

  it('toggles dark mode', async () => {
    vi.spyOn(api, 'getData').mockResolvedValue(emptyDashboard);
    renderWithAuth(<App />);
    await userEvent.click(screen.getByRole('button', { name: 'Switch to dark mode' }));
    expect(document.documentElement).toHaveClass('dark');
    await userEvent.click(screen.getByRole('button', { name: 'Switch to light mode' }));
    expect(document.documentElement).not.toHaveClass('dark');
  });

  it('logs out when the log out button is pressed', async () => {
    vi.spyOn(api, 'getData').mockResolvedValue(emptyDashboard);
    const auth = fakeAuth();
    renderWithAuth(<App />, auth);
    await userEvent.click(screen.getByRole('button', { name: 'Log out' }));
    expect(auth.logout).toHaveBeenCalled();
  });
});
