import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import * as api from '../../lib/api';
import { bank, card, cash } from '../../test/moneyFixtures';
import { renderWithAuth } from '../../test/renderWithAuth';
import { WalletsPage } from './WalletsPage';

const mockWallets = (list: api.WalletDto[]) => vi.spyOn(api, 'getData').mockResolvedValue(list as never);

describe('Wallets', () => {
  afterEach(() => vi.restoreAllMocks());

  it('lists wallets with balances and shows money owed on a credit card', async () => {
    mockWallets([cash, bank, card]);
    renderWithAuth(<WalletsPage />);
    expect(await screen.findByText('₹1,000.00')).toBeInTheDocument();
    expect(screen.getByText('₹5,000.50')).toBeInTheDocument();
    expect(screen.getByText('Amount owed')).toBeInTheDocument();
    expect(screen.getByText(/Available ₹48,800.00/)).toBeInTheDocument();      // limit 50,000 - 1,200 owed
  });

  it('shows an empty state without wallets', async () => {
    mockWallets([]);
    renderWithAuth(<WalletsPage />);
    expect(await screen.findByText('No wallets yet')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Transfer' })).toBeDisabled();
  });

  it('shows an error with retry', async () => {
    vi.spyOn(api, 'getData').mockRejectedValue(new Error('boom'));
    renderWithAuth(<WalletsPage />);
    expect(await screen.findByRole('alert')).toHaveTextContent('boom');
  });

  it('requires a wallet name', async () => {
    mockWallets([cash]);
    const post = vi.spyOn(api, 'postData');
    renderWithAuth(<WalletsPage />);
    await userEvent.click(await screen.findByRole('button', { name: /Add wallet/ }));
    await userEvent.click(screen.getByRole('button', { name: 'Create wallet' }));
    expect(await screen.findByText('Wallet name is required.')).toBeInTheDocument();
    expect(post).not.toHaveBeenCalled();
  });

  it('creates a cash wallet with money in it', async () => {
    mockWallets([cash]);
    const post = vi.spyOn(api, 'postData').mockResolvedValue(null as never);
    renderWithAuth(<WalletsPage />);
    await userEvent.click(await screen.findByRole('button', { name: /Add wallet/ }));
    const dialog = screen.getByRole('dialog');
    await userEvent.type(within(dialog).getByLabelText('Wallet name'), 'Savings');
    await userEvent.type(within(dialog).getByLabelText(/Money in it now/), '2500.75');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Create wallet' }));
    await waitFor(() => expect(post).toHaveBeenCalledWith('/wallets', { name: 'Savings', type: 'CASH', initialBalance: 2500.75, creditLimit: null }));
  });

  it('sends the amount owed on a credit card as a NEGATIVE balance', async () => {
    mockWallets([cash]);
    const post = vi.spyOn(api, 'postData').mockResolvedValue(null as never);
    renderWithAuth(<WalletsPage />);
    await userEvent.click(await screen.findByRole('button', { name: /Add wallet/ }));
    const dialog = screen.getByRole('dialog');
    await userEvent.type(within(dialog).getByLabelText('Wallet name'), 'HDFC Card');
    await userEvent.selectOptions(within(dialog).getByLabelText('Type'), 'CREDIT_CARD');
    await userEvent.type(within(dialog).getByLabelText(/Amount currently owed/), '1200');
    await userEvent.type(within(dialog).getByLabelText(/Credit limit/), '50000');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Create wallet' }));
    await waitFor(() => expect(post).toHaveBeenCalledWith('/wallets', { name: 'HDFC Card', type: 'CREDIT_CARD', initialBalance: -1200, creditLimit: 50000 }));
  });

  it('rejects amounts with more than two decimals', async () => {
    mockWallets([cash]);
    renderWithAuth(<WalletsPage />);
    await userEvent.click(await screen.findByRole('button', { name: /Add wallet/ }));
    const dialog = screen.getByRole('dialog');
    await userEvent.type(within(dialog).getByLabelText('Wallet name'), 'X');
    await userEvent.type(within(dialog).getByLabelText(/Money in it now/), '10.555');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Create wallet' }));
    expect(await within(dialog).findByText(/Enter an amount such as/)).toBeInTheDocument();
  });

  it('shows the server message inside the dialog (for example a duplicate name)', async () => {
    mockWallets([cash]);
    vi.spyOn(api, 'postData').mockRejectedValue(new Error('You already have a wallet with this name.'));
    renderWithAuth(<WalletsPage />);
    await userEvent.click(await screen.findByRole('button', { name: /Add wallet/ }));
    const dialog = screen.getByRole('dialog');
    await userEvent.type(within(dialog).getByLabelText('Wallet name'), 'Cash');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Create wallet' }));
    expect(await within(dialog).findByRole('alert')).toHaveTextContent('You already have a wallet with this name.');
  });

  it('archives a wallet', async () => {
    mockWallets([cash, bank]);
    const post = vi.spyOn(api, 'postData').mockResolvedValue(null as never);
    renderWithAuth(<WalletsPage />);
    await userEvent.click(await screen.findByRole('button', { name: 'Archive Bank' }));
    await waitFor(() => expect(post).toHaveBeenCalledWith('/wallets/2/archive'));
  });

  it('transfer: review step first, then confirm sends a TRANSFER', async () => {
    mockWallets([cash, bank]);
    const post = vi.spyOn(api, 'postData').mockResolvedValue(null as never);
    renderWithAuth(<WalletsPage />);
    await userEvent.click(await screen.findByRole('button', { name: 'Transfer' }));
    const dialog = screen.getByRole('dialog');
    await userEvent.type(within(dialog).getByLabelText('Amount'), '300');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Review transfer' }));
    expect(post).not.toHaveBeenCalled();                                    // nothing is sent before confirming
    expect(within(dialog).getByText('₹300.00')).toBeInTheDocument();
    await userEvent.click(within(dialog).getByRole('button', { name: 'Confirm transfer' }));
    await waitFor(() => expect(post).toHaveBeenCalledWith('/transactions', expect.objectContaining({ type: 'TRANSFER', walletId: 1, toWalletId: 2, amount: 300 })));
  });

  it('transfer: refuses the same wallet twice and a zero amount', async () => {
    mockWallets([cash, bank]);
    renderWithAuth(<WalletsPage />);
    await userEvent.click(await screen.findByRole('button', { name: 'Transfer' }));
    const dialog = screen.getByRole('dialog');
    await userEvent.type(within(dialog).getByLabelText('Amount'), '0');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Review transfer' }));
    expect(await within(dialog).findByRole('alert')).toHaveTextContent('Amount must be greater than zero.');
    await userEvent.selectOptions(within(dialog).getByLabelText('To'), '1');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Review transfer' }));
    expect(within(dialog).getByRole('alert')).toHaveTextContent('Choose two different wallets.');
  });
});
