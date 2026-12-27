import { screen, within } from '@testing-library/react';
import * as api from '../lib/api';
import { emptyDashboard, filledDashboard } from '../test/fixtures';
import { renderWithAuth } from '../test/renderWithAuth';
import { DashboardPage } from './DashboardPage';

describe('Dashboard', () => {
  afterEach(() => vi.restoreAllMocks());

  it('shows a loading skeleton first', () => {
    vi.spyOn(api, 'getData').mockReturnValue(new Promise(() => {}));
    renderWithAuth(<DashboardPage />);
    expect(screen.getByLabelText('Loading dashboard')).toBeInTheDocument();
  });

  it('shows the numbers returned by the server', async () => {
    vi.spyOn(api, 'getData').mockResolvedValue(filledDashboard);
    renderWithAuth(<DashboardPage />);
    expect(await screen.findByText('₹6,000.50')).toBeInTheDocument();      // balance
    expect(screen.getByText('₹50,000.00')).toBeInTheDocument();            // income
    expect(screen.getByText('Savings rate 97%')).toBeInTheDocument();
    expect(screen.getByText('Lunch with team')).toBeInTheDocument();
    expect(screen.getByText('80% of expenses')).toBeInTheDocument();
    expect(screen.getByRole('progressbar', { name: 'Emergency fund progress' })).toHaveAttribute('aria-valuenow', '25');
  });

  it('marks overdue payments', async () => {
    vi.spyOn(api, 'getData').mockResolvedValue(filledDashboard);
    renderWithAuth(<DashboardPage />);
    const emi = (await screen.findByText('Bank loan')).closest('li') as HTMLElement;
    expect(within(emi).getByText(/Overdue since/)).toBeInTheDocument();
    expect(screen.getByText('Netflix').closest('li')).toHaveTextContent('Due');
  });

  it('shows empty states (no fake numbers) for a new account', async () => {
    vi.spyOn(api, 'getData').mockResolvedValue(emptyDashboard);
    renderWithAuth(<DashboardPage />);
    expect(await screen.findByText('No transactions yet')).toBeInTheDocument();
    expect(screen.getByText('Savings rate appears once you have income')).toBeInTheDocument();
    expect(screen.getByText('No expenses this month.')).toBeInTheDocument();
    expect(screen.getByText(/No active goals yet/)).toBeInTheDocument();
  });

  it('shows an error with retry when loading fails', async () => {
    vi.spyOn(api, 'getData').mockRejectedValue(new Error('boom'));
    renderWithAuth(<DashboardPage />);
    expect(await screen.findByRole('alert')).toHaveTextContent('boom');
  });
});
