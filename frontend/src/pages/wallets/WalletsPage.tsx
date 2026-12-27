import { ArrowLeftRight, Archive, ArchiveRestore, Pencil, Plus, Wallet as WalletIcon } from 'lucide-react';
import { useState } from 'react';
import { Button } from '../../components/ui/Button';
import { Card } from '../../components/ui/Card';
import { EmptyState } from '../../components/ui/EmptyState';
import { ErrorState } from '../../components/ui/ErrorState';
import { Skeleton } from '../../components/ui/Skeleton';
import { useToast } from '../../components/ui/Toast';
import { errorMessage, postData, type WalletDto } from '../../lib/api';
import { formatMoney } from '../../lib/format';
import { useRefreshMoney, useWallets } from '../../lib/queries';
import { TransferModal } from './TransferModal';
import { WalletFormModal } from './WalletFormModal';
import { walletTypeInfo } from './walletTypes';

function WalletCard({ wallet, onEdit, onToggleArchive }: { wallet: WalletDto; onEdit: () => void; onToggleArchive: () => void }) {
  const info = walletTypeInfo(wallet.type);
  const Icon = info.icon;
  const owed = wallet.type === 'CREDIT_CARD' && wallet.balance < 0;
  return (
    <Card className={`space-y-3 ${wallet.archived ? 'opacity-60' : ''}`}>
      <div className="flex items-start justify-between">
        <div className="flex items-center gap-3">
          <span className="grid h-10 w-10 place-items-center rounded-lg bg-brand-500/10 text-brand-500"><Icon className="h-5 w-5" aria-hidden /></span>
          <div><p className="font-semibold">{wallet.name}</p><p className="text-xs text-muted">{info.label}{wallet.archived ? ' · Archived' : ''}</p></div>
        </div>
        <div className="flex gap-1">
          <button aria-label={`Edit ${wallet.name}`} onClick={onEdit} className="rounded-lg p-2 text-muted hover:bg-line/50 hover:text-ink"><Pencil className="h-4 w-4" /></button>
          <button aria-label={`${wallet.archived ? 'Unarchive' : 'Archive'} ${wallet.name}`} onClick={onToggleArchive} className="rounded-lg p-2 text-muted hover:bg-line/50 hover:text-ink">
            {wallet.archived ? <ArchiveRestore className="h-4 w-4" /> : <Archive className="h-4 w-4" />}
          </button>
        </div>
      </div>
      <div>
        <p className={`text-2xl font-bold ${owed ? 'text-danger' : ''}`}>{formatMoney(wallet.balance, wallet.currency)}</p>
        {owed && <p className="text-xs text-muted">Amount owed</p>}
        {wallet.creditLimit !== null && (
          <p className="text-xs text-muted">Limit {formatMoney(wallet.creditLimit, wallet.currency)} · Available {formatMoney(wallet.creditLimit + wallet.balance, wallet.currency)}</p>
        )}
      </div>
    </Card>
  );
}

export function WalletsPage() {
  const query = useWallets();
  const toast = useToast();
  const refresh = useRefreshMoney();
  const [formFor, setFormFor] = useState<WalletDto | 'new' | null>(null);
  const [transferOpen, setTransferOpen] = useState(false);
  const [showArchived, setShowArchived] = useState(false);

  const all = query.data ?? [];
  const active = all.filter((w) => !w.archived);
  const archived = all.filter((w) => w.archived);

  const toggleArchive = async (w: WalletDto) => {
    try {
      await postData(`/wallets/${w.id}/${w.archived ? 'unarchive' : 'archive'}`);
      toast.success(w.archived ? 'Wallet restored.' : 'Wallet archived.');
      await refresh();
    } catch (err) {
      toast.error(errorMessage(err));
    }
  };

  return (
    <div className="mx-auto max-w-5xl space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div><h1 className="text-2xl font-bold">Wallets</h1><p className="text-sm text-muted">Where your money lives: cash, bank, UPI and cards.</p></div>
        <div className="flex gap-2">
          <Button variant="secondary" disabled={active.length < 2} onClick={() => setTransferOpen(true)}><ArrowLeftRight className="h-4 w-4" aria-hidden /> Transfer</Button>
          <Button onClick={() => setFormFor('new')}><Plus className="h-4 w-4" aria-hidden /> Add wallet</Button>
        </div>
      </div>

      {query.isPending && <div aria-label="Loading wallets" className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">{[0, 1, 2].map((i) => <Card key={i} className="space-y-3"><Skeleton className="h-10 w-40" /><Skeleton className="h-8 w-32" /></Card>)}</div>}
      {query.isError && <ErrorState message={errorMessage(query.error)} onRetry={() => query.refetch()} />}

      {query.isSuccess && active.length === 0 && (
        <EmptyState icon={WalletIcon} title="No wallets yet" description="Add a wallet such as Cash or your bank account. You need one before you can record income or expenses."
          action={<Button onClick={() => setFormFor('new')}>Add your first wallet</Button>} />
      )}
      {active.length > 0 && (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          {active.map((w) => <WalletCard key={w.id} wallet={w} onEdit={() => setFormFor(w)} onToggleArchive={() => void toggleArchive(w)} />)}
        </div>
      )}

      {archived.length > 0 && (
        <div className="space-y-3">
          <button className="text-sm text-brand-500 hover:underline" onClick={() => setShowArchived((s) => !s)}>
            {showArchived ? 'Hide' : 'Show'} archived wallets ({archived.length})
          </button>
          {showArchived && <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">{archived.map((w) => <WalletCard key={w.id} wallet={w} onEdit={() => setFormFor(w)} onToggleArchive={() => void toggleArchive(w)} />)}</div>}
        </div>
      )}

      {formFor !== null && <WalletFormModal key={formFor === 'new' ? 'new' : formFor.id} open wallet={formFor === 'new' ? null : formFor} onClose={() => setFormFor(null)} />}
      {transferOpen && <TransferModal open wallets={active} onClose={() => setTransferOpen(false)} />}
    </div>
  );
}
