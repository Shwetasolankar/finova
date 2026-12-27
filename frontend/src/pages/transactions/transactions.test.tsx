import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import * as api from '../../lib/api';
import { bank, cash, categories, expense, opening, pageOf, transfer } from '../../test/moneyFixtures';
import { renderWithAuth } from '../../test/renderWithAuth';
import { TransactionsPage } from './TransactionsPage';

function mockApi(page = pageOf([expense, transfer, opening])) {
  return vi.spyOn(api, 'getData').mockImplementation(async (url: string) => {
    if (url.startsWith('/wallets')) return [cash, bank] as never;
    if (url.startsWith('/categories')) return categories as never;
    return page as never;
  });
}
const lastTransactionsUrl = (spy: ReturnType<typeof mockApi>) =>
  spy.mock.calls.map((c) => c[0] as string).filter((u) => u.startsWith('/transactions')).at(-1) ?? '';

describe('Transactions', () => {
  afterEach(() => vi.restoreAllMocks());

  it('lists transactions, shows transfers as A → B, and gives the opening balance no edit buttons', async () => {
    mockApi();
    renderWithAuth(<TransactionsPage />);
    expect(await screen.findByText('Lunch')).toBeInTheDocument();
    expect(screen.getByText('−₹250.50')).toBeInTheDocument();
    expect(screen.getByText('Opening balance')).toBeInTheDocument();
    expect(screen.getByLabelText('to')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Edit Lunch' })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Edit Opening balance/ })).not.toBeInTheDocument();
  });

  it('shows an empty state, and a different one when filters hide everything', async () => {
    const spy = mockApi(pageOf([]));
    renderWithAuth(<TransactionsPage />);
    expect(await screen.findByText('No transactions yet')).toBeInTheDocument();
    await userEvent.selectOptions(screen.getByLabelText('Type'), 'EXPENSE');
    expect(await screen.findByText('No transactions match your filters')).toBeInTheDocument();
    expect(lastTransactionsUrl(spy)).toContain('type=EXPENSE');
  });

  it('sends filters, search text, dates and sort to the server', async () => {
    const spy = mockApi();
    renderWithAuth(<TransactionsPage />);
    await screen.findByText('Lunch');
    await userEvent.selectOptions(screen.getByLabelText('Wallet'), '1');
    await userEvent.selectOptions(screen.getByLabelText('Sort by'), 'amount,desc');
    await userEvent.type(screen.getByLabelText('From'), '2026-12-01');
    await userEvent.type(screen.getByLabelText(/Search description/), '100% off');
    await userEvent.click(screen.getByRole('button', { name: 'Search' }));
    await waitFor(() => {
      const url = lastTransactionsUrl(spy);
      expect(url).toContain('walletId=1');
      expect(url).toContain('sort=amount%2Cdesc');
      expect(url).toContain('from=2026-12-01');
      expect(url).toContain('q=100%25+off');
    });
  });

  it('goes to the next page', async () => {
    const spy = mockApi(pageOf([expense], { totalPages: 3, totalElements: 25 }));
    renderWithAuth(<TransactionsPage />);
    expect(await screen.findByText(/Page 1 of 3/)).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Next' }));
    await waitFor(() => expect(lastTransactionsUrl(spy)).toContain('page=1'));
  });

  it('shows an error with retry', async () => {
    vi.spyOn(api, 'getData').mockImplementation(async (url: string) => {
      if (url.startsWith('/transactions')) throw new Error('boom');
      return [] as never;
    });
    renderWithAuth(<TransactionsPage />);
    expect(await screen.findByRole('alert')).toHaveTextContent('boom');
  });

  it('adds an expense: amount and date are converted correctly', async () => {
    mockApi();
    const post = vi.spyOn(api, 'postData').mockResolvedValue(null as never);
    renderWithAuth(<TransactionsPage />);
    await userEvent.click(await screen.findByRole('button', { name: /Add transaction/ }));
    const dialog = screen.getByRole('dialog');
    await userEvent.selectOptions(within(dialog).getByLabelText('Wallet'), '1');
    await userEvent.selectOptions(within(dialog).getByLabelText('Category'), '1');
    await userEvent.type(within(dialog).getByLabelText('Amount'), '250.50');
    await userEvent.type(within(dialog).getByLabelText('Description'), 'Dinner');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Add transaction' }));
    await waitFor(() => expect(post).toHaveBeenCalled());
    const [url, body] = post.mock.calls[0] as [string, Record<string, unknown>];
    expect(url).toBe('/transactions');
    expect(body).toMatchObject({ type: 'EXPENSE', walletId: 1, toWalletId: null, categoryId: 1, amount: 250.5, description: 'Dinner' });
    expect(String(body.occurredAt)).toMatch(/^\d{4}-\d\d-\d\dT.*Z$/);
  });

  it('only offers categories that match the type', async () => {
    mockApi();
    renderWithAuth(<TransactionsPage />);
    await userEvent.click(await screen.findByRole('button', { name: /Add transaction/ }));
    const dialog = screen.getByRole('dialog');
    const category = within(dialog).getByLabelText('Category');
    expect(within(category).getByText('Food & Dining')).toBeInTheDocument();
    expect(within(category).queryByText('Salary')).not.toBeInTheDocument();
    await userEvent.click(within(dialog).getByLabelText('Income'));
    expect(within(within(dialog).getByLabelText('Category')).getByText('Salary')).toBeInTheDocument();
  });

  it('rejects zero, negative and 3-decimal amounts and a missing wallet', async () => {
    mockApi();
    const post = vi.spyOn(api, 'postData');
    renderWithAuth(<TransactionsPage />);
    await userEvent.click(await screen.findByRole('button', { name: /Add transaction/ }));
    const dialog = screen.getByRole('dialog');
    const amount = within(dialog).getByLabelText('Amount');
    const submit = () => userEvent.click(within(dialog).getByRole('button', { name: 'Add transaction' }));

    await submit();
    expect(await within(dialog).findByText('Choose a wallet.')).toBeInTheDocument();
    await userEvent.type(amount, '0');
    await submit();
    expect(await within(dialog).findByText('Amount must be greater than zero.')).toBeInTheDocument();
    await userEvent.clear(amount); await userEvent.type(amount, '-5');
    await submit();
    expect(await within(dialog).findByText(/Enter an amount such as/)).toBeInTheDocument();
    await userEvent.clear(amount); await userEvent.type(amount, '1.234');
    await submit();
    expect(await within(dialog).findByText(/Enter an amount such as/)).toBeInTheDocument();
    expect(post).not.toHaveBeenCalled();
  });

  it('transfer needs two different wallets', async () => {
    mockApi();
    const post = vi.spyOn(api, 'postData');
    renderWithAuth(<TransactionsPage />);
    await userEvent.click(await screen.findByRole('button', { name: /Add transaction/ }));
    const dialog = screen.getByRole('dialog');
    await userEvent.click(within(dialog).getByLabelText('Transfer'));
    await userEvent.selectOptions(within(dialog).getByLabelText('From wallet'), '1');
    await userEvent.selectOptions(within(dialog).getByLabelText('To wallet'), '1');
    await userEvent.type(within(dialog).getByLabelText('Amount'), '10');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Add transaction' }));
    expect(await within(dialog).findByText('Choose two different wallets.')).toBeInTheDocument();
    expect(post).not.toHaveBeenCalled();
  });

  it('shows the server message when a rule is broken (for example not enough balance)', async () => {
    mockApi();
    vi.spyOn(api, 'postData').mockRejectedValue(new Error('Not enough balance in "Cash".'));
    renderWithAuth(<TransactionsPage />);
    await userEvent.click(await screen.findByRole('button', { name: /Add transaction/ }));
    const dialog = screen.getByRole('dialog');
    await userEvent.selectOptions(within(dialog).getByLabelText('Wallet'), '1');
    await userEvent.type(within(dialog).getByLabelText('Amount'), '999999');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Add transaction' }));
    expect(await within(dialog).findByRole('alert')).toHaveTextContent('Not enough balance in "Cash".');
  });

  it('editing keeps the type fixed and saves with PUT', async () => {
    mockApi();
    const put = vi.spyOn(api, 'putData').mockResolvedValue(null as never);
    renderWithAuth(<TransactionsPage />);
    await userEvent.click(await screen.findByRole('button', { name: 'Edit Lunch' }));
    const dialog = screen.getByRole('dialog');
    expect(within(dialog).queryByLabelText('Transfer')).not.toBeInTheDocument();    // no type switch when editing
    const amount = within(dialog).getByLabelText('Amount');
    expect(amount).toHaveValue('250.50');
    await userEvent.clear(amount); await userEvent.type(amount, '300');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Save changes' }));
    await waitFor(() => expect(put).toHaveBeenCalledWith('/transactions/5', expect.objectContaining({ type: 'EXPENSE', amount: 300, walletId: 1 })));
  });

  it('deleting asks for confirmation first', async () => {
    mockApi();
    const del = vi.spyOn(api, 'deleteData').mockResolvedValue(undefined);
    renderWithAuth(<TransactionsPage />);
    await userEvent.click(await screen.findByRole('button', { name: 'Delete Lunch' }));
    expect(del).not.toHaveBeenCalled();
    await userEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Delete' }));
    await waitFor(() => expect(del).toHaveBeenCalledWith('/transactions/5'));
  });
});
