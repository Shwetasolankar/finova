import { ArrowRight } from 'lucide-react';
import { useState } from 'react';
import { Button } from '../../components/ui/Button';
import { Field } from '../../components/ui/Field';
import { Modal } from '../../components/ui/Modal';
import { SelectField } from '../../components/ui/SelectField';
import { useToast } from '../../components/ui/Toast';
import { errorMessage, postData, type WalletDto } from '../../lib/api';
import { formatMoney } from '../../lib/format';
import { useRefreshMoney } from '../../lib/queries';
import { positiveMoney } from '../../lib/schemas';

interface Props { open: boolean; wallets: WalletDto[]; onClose: () => void }

/** Two steps: fill in the details, then review and confirm. A transfer only moves money between your own wallets. */
export function TransferModal({ open, wallets, onClose }: Props) {
  const toast = useToast();
  const refresh = useRefreshMoney();
  const [from, setFrom] = useState(String(wallets[0]?.id ?? ''));
  const [to, setTo] = useState(String(wallets[1]?.id ?? ''));
  const [amount, setAmount] = useState('');
  const [note, setNote] = useState('');
  const [step, setStep] = useState<'form' | 'confirm'>('form');
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const fromWallet = wallets.find((w) => String(w.id) === from);
  const toWallet = wallets.find((w) => String(w.id) === to);
  const options = wallets.map((w) => ({ value: String(w.id), label: `${w.name} (${formatMoney(w.balance, w.currency)})` }));

  const review = () => {
    if (!from || !to || from === to) return setError('Choose two different wallets.');
    const parsed = positiveMoney.safeParse(amount);
    if (!parsed.success) return setError(parsed.error.issues[0].message);
    if (fromWallet && toWallet && fromWallet.currency !== toWallet.currency) return setError('Transfers between different currencies are not supported.');
    setError(null);
    setStep('confirm');
  };

  const confirm = async () => {
    setBusy(true);
    setError(null);
    try {
      await postData('/transactions', {
        type: 'TRANSFER', walletId: Number(from), toWalletId: Number(to), amount: Number(amount),
        description: note.trim() || 'Transfer', occurredAt: new Date().toISOString(),
      });
      toast.success('Transfer completed.');
      await refresh();
      onClose();
    } catch (err) {
      setError(errorMessage(err));
      setStep('form');
    } finally {
      setBusy(false);
    }
  };

  return (
    <Modal open={open} title="Transfer money" onClose={onClose}>
      {step === 'form' ? (
        <div className="space-y-4">
          <SelectField label="From" value={from} onChange={(e) => setFrom(e.target.value)} options={options} />
          <SelectField label="To" value={to} onChange={(e) => setTo(e.target.value)} options={options} />
          <Field label="Amount" inputMode="decimal" value={amount} onChange={(e) => setAmount(e.target.value)} />
          <Field label="Note (optional)" value={note} onChange={(e) => setNote(e.target.value)} />
          {error && <p role="alert" className="rounded-lg bg-danger/10 px-3 py-2 text-sm text-danger">{error}</p>}
          <div className="flex justify-end gap-2">
            <Button variant="secondary" onClick={onClose}>Cancel</Button>
            <Button onClick={review}>Review transfer</Button>
          </div>
        </div>
      ) : (
        <div className="space-y-4">
          <p className="text-sm text-muted">Please check before you confirm:</p>
          <div className="flex items-center justify-between gap-2 rounded-lg bg-canvas p-4 text-sm font-medium">
            <span>{fromWallet?.name}</span><ArrowRight className="h-4 w-4 text-brand-500" aria-hidden /><span>{toWallet?.name}</span>
          </div>
          <p className="text-center text-2xl font-bold">{formatMoney(Number(amount), fromWallet?.currency ?? 'INR')}</p>
          {error && <p role="alert" className="text-sm text-danger">{error}</p>}
          <div className="flex justify-end gap-2">
            <Button variant="secondary" onClick={() => setStep('form')} disabled={busy}>Back</Button>
            <Button onClick={() => void confirm()} loading={busy}>Confirm transfer</Button>
          </div>
        </div>
      )}
    </Modal>
  );
}
