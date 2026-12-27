import { useQuery } from '@tanstack/react-query';
import { ArrowRight, Pencil, Plus, Receipt, Search, Trash2 } from 'lucide-react';
import { useState } from 'react';
import { Button } from '../../components/ui/Button';
import { Card } from '../../components/ui/Card';
import { ConfirmDialog } from '../../components/ui/ConfirmDialog';
import { EmptyState } from '../../components/ui/EmptyState';
import { ErrorState } from '../../components/ui/ErrorState';
import { Field } from '../../components/ui/Field';
import { SelectField } from '../../components/ui/SelectField';
import { Skeleton } from '../../components/ui/Skeleton';
import { useToast } from '../../components/ui/Toast';
import { deleteData, errorMessage, getData, type PageDto, type TransactionDto } from '../../lib/api';
import { useAuth } from '../../lib/auth';
import { formatDateTime, formatMoney } from '../../lib/format';
import { useCategories, useRefreshMoney, useWallets } from '../../lib/queries';
import { TransactionFormModal } from './TransactionFormModal';

interface Filters { type: string; walletId: string; categoryId: string; from: string; to: string; q: string; sort: string }
const EMPTY: Filters = { type: '', walletId: '', categoryId: '', from: '', to: '', q: '', sort: 'occurredAt,desc' };
const PAGE_SIZE = 10;

const SORTS = [
  { value: 'occurredAt,desc', label: 'Newest first' }, { value: 'occurredAt,asc', label: 'Oldest first' },
  { value: 'amount,desc', label: 'Highest amount' }, { value: 'amount,asc', label: 'Lowest amount' },
];

function toQuery(f: Filters, page: number): string {
  const p = new URLSearchParams({ page: String(page), size: String(PAGE_SIZE), sort: f.sort });
  (['type', 'walletId', 'categoryId', 'from', 'to', 'q'] as const).forEach((k) => { if (f[k].trim()) p.set(k, f[k].trim()); });
  return p.toString();
}

export function TransactionsPage() {
  const { user } = useAuth();
  const timezone = user?.timezone ?? 'UTC';
  const toast = useToast();
  const refresh = useRefreshMoney();
  const wallets = useWallets();
  const categories = useCategories();
  const [filters, setFilters] = useState<Filters>(EMPTY);
  const [draftSearch, setDraftSearch] = useState('');
  const [page, setPage] = useState(0);
  const [formFor, setFormFor] = useState<TransactionDto | 'new' | null>(null);
  const [toDelete, setToDelete] = useState<TransactionDto | null>(null);
  const [deleting, setDeleting] = useState(false);

  const queryString = toQuery(filters, page);
  const list = useQuery({
    queryKey: ['transactions', queryString],
    queryFn: () => getData<PageDto<TransactionDto>>(`/transactions?${queryString}`),
    retry: false,
    placeholderData: (prev) => prev,
  });

  const filtered = Object.entries(filters).some(([k, v]) => k !== 'sort' && v !== '');
  const set = (patch: Partial<Filters>) => { setFilters((f) => ({ ...f, ...patch })); setPage(0); };
  const noWallets = wallets.isSuccess && wallets.data.every((w) => w.archived);

  const confirmDelete = async () => {
    if (!toDelete) return;
    setDeleting(true);
    try {
      await deleteData(`/transactions/${toDelete.id}`);
      toast.success('Transaction deleted.');
      await refresh();
      setToDelete(null);
    } catch (err) {
      toast.error(errorMessage(err));
      setToDelete(null);
    } finally {
      setDeleting(false);
    }
  };

  const walletOptions = [{ value: '', label: 'All wallets' }, ...(wallets.data ?? []).map((w) => ({ value: String(w.id), label: w.name }))];
  const categoryOptions = [{ value: '', label: 'All categories' }, ...(categories.data ?? []).map((c) => ({ value: String(c.id), label: c.name }))];
  const rows = list.data?.content ?? [];

  return (
    <div className="mx-auto max-w-6xl space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div><h1 className="text-2xl font-bold">Transactions</h1><p className="text-sm text-muted">Everything you earned and spent.</p></div>
        <Button onClick={() => setFormFor('new')} disabled={noWallets}><Plus className="h-4 w-4" aria-hidden /> Add transaction</Button>
      </div>

      <Card>
        <form className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4" onSubmit={(e) => { e.preventDefault(); set({ q: draftSearch }); }} role="search" aria-label="Filter transactions">
          <SelectField label="Type" value={filters.type} onChange={(e) => set({ type: e.target.value })}
            options={[{ value: '', label: 'All types' }, { value: 'INCOME', label: 'Income' }, { value: 'EXPENSE', label: 'Expense' }, { value: 'TRANSFER', label: 'Transfer' }]} />
          <SelectField label="Wallet" value={filters.walletId} onChange={(e) => set({ walletId: e.target.value })} options={walletOptions} />
          <SelectField label="Category" value={filters.categoryId} onChange={(e) => set({ categoryId: e.target.value })} options={categoryOptions} />
          <SelectField label="Sort by" value={filters.sort} onChange={(e) => set({ sort: e.target.value })} options={SORTS} />
          <Field label="From" type="date" value={filters.from} onChange={(e) => set({ from: e.target.value })} />
          <Field label="To" type="date" value={filters.to} onChange={(e) => set({ to: e.target.value })} />
          <div className="sm:col-span-2"><Field label="Search description, merchant or notes" value={draftSearch} onChange={(e) => setDraftSearch(e.target.value)} /></div>
          <div className="flex items-center gap-2 sm:col-span-2 lg:col-span-4">
            <Button type="submit" variant="secondary"><Search className="h-4 w-4" aria-hidden /> Search</Button>
            {filtered && <Button variant="ghost" onClick={() => { setFilters(EMPTY); setDraftSearch(''); setPage(0); }}>Clear filters</Button>}
          </div>
        </form>
      </Card>

      {list.isPending && <div aria-label="Loading transactions" className="space-y-2">{[0, 1, 2, 3].map((i) => <Skeleton key={i} className="h-12 w-full" />)}</div>}
      {list.isError && <ErrorState message={errorMessage(list.error)} onRetry={() => list.refetch()} />}

      {list.isSuccess && rows.length === 0 && (
        filtered
          ? <EmptyState icon={Search} title="No transactions match your filters" description="Try different dates or clear the filters." action={<Button variant="secondary" onClick={() => { setFilters(EMPTY); setDraftSearch(''); }}>Clear filters</Button>} />
          : <EmptyState icon={Receipt} title="No transactions yet" description={noWallets ? 'Create a wallet first, then add your first income or expense.' : 'Add your first income or expense and it will show up here.'} />
      )}

      {rows.length > 0 && (
        <Card className="overflow-x-auto p-0">
          <table className="w-full text-left text-sm">
            <thead className="border-b border-line text-xs uppercase text-muted">
              <tr><th className="px-4 py-3">Date</th><th>Description</th><th>Category</th><th>Wallet</th><th className="text-right">Amount</th><th className="px-4"><span className="sr-only">Actions</span></th></tr>
            </thead>
            <tbody>
              {rows.map((t) => {
                const opening = t.type === 'OPENING';
                const sign = t.type === 'INCOME' ? '+' : t.type === 'EXPENSE' ? '−' : '';
                return (
                  <tr key={t.id} className="border-b border-line last:border-0">
                    <td className="whitespace-nowrap px-4 py-3">{formatDateTime(t.occurredAt, timezone)}</td>
                    <td>{opening ? 'Opening balance' : t.description ?? t.merchant ?? t.type}{t.merchant && t.description && <span className="block text-xs text-muted">{t.merchant}</span>}</td>
                    <td>{t.categoryName ? <span className="inline-flex items-center gap-1.5"><span className="h-2 w-2 rounded-full" style={{ backgroundColor: t.categoryColor ?? '#94A3B8' }} aria-hidden />{t.categoryName}</span> : t.type === 'TRANSFER' ? 'Transfer' : '–'}</td>
                    <td>{t.type === 'TRANSFER' ? <span className="inline-flex items-center gap-1">{t.walletName}<ArrowRight className="h-3 w-3" aria-label="to" />{t.toWalletName}</span> : t.walletName}</td>
                    <td className={`whitespace-nowrap text-right font-medium ${t.type === 'INCOME' ? 'text-teal-500' : ''}`}>{sign}{formatMoney(t.amount, user?.currency ?? 'INR')}</td>
                    <td className="whitespace-nowrap px-4 text-right">
                      {!opening && <>
                        <button aria-label={`Edit ${t.description ?? t.type}`} className="rounded-lg p-2 text-muted hover:bg-line/50 hover:text-ink" onClick={() => setFormFor(t)}><Pencil className="h-4 w-4" /></button>
                        <button aria-label={`Delete ${t.description ?? t.type}`} className="rounded-lg p-2 text-muted hover:bg-danger/10 hover:text-danger" onClick={() => setToDelete(t)}><Trash2 className="h-4 w-4" /></button>
                      </>}
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </Card>
      )}

      {list.data && list.data.totalPages > 1 && (
        <div className="flex items-center justify-between text-sm">
          <span className="text-muted">Page {list.data.page + 1} of {list.data.totalPages} · {list.data.totalElements} transactions</span>
          <div className="flex gap-2">
            <Button variant="secondary" disabled={page === 0} onClick={() => setPage((p) => p - 1)}>Previous</Button>
            <Button variant="secondary" disabled={page + 1 >= list.data.totalPages} onClick={() => setPage((p) => p + 1)}>Next</Button>
          </div>
        </div>
      )}

      {formFor !== null && <TransactionFormModal key={formFor === 'new' ? 'new' : formFor.id} open transaction={formFor === 'new' ? null : formFor} onClose={() => setFormFor(null)} />}
      <ConfirmDialog open={toDelete !== null} danger loading={deleting} title="Delete this transaction?"
        description="The money is returned to the wallet. This cannot be undone." confirmLabel="Delete" onConfirm={() => void confirmDelete()} onCancel={() => setToDelete(null)} />
    </div>
  );
}
