import { zodResolver } from '@hookform/resolvers/zod';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { Button } from '../../components/ui/Button';
import { Field } from '../../components/ui/Field';
import { Modal } from '../../components/ui/Modal';
import { SelectField } from '../../components/ui/SelectField';
import { useToast } from '../../components/ui/Toast';
import { errorMessage, patchData, postData, type WalletDto } from '../../lib/api';
import { useRefreshMoney } from '../../lib/queries';
import { walletSchema, type WalletForm } from '../../lib/schemas';
import { WALLET_TYPES } from './walletTypes';

interface Props { open: boolean; wallet: WalletDto | null; onClose: () => void }

/** Creates a wallet, or (when `wallet` is given) renames it / changes a credit card limit. */
export function WalletFormModal({ open, wallet, onClose }: Props) {
  const toast = useToast();
  const refresh = useRefreshMoney();
  const [serverError, setServerError] = useState<string | null>(null);
  const editing = wallet !== null;
  const { register, handleSubmit, watch, formState: { errors, isSubmitting } } = useForm<WalletForm>({
    resolver: zodResolver(walletSchema),
    defaultValues: { name: wallet?.name ?? '', type: wallet?.type ?? 'CASH', initialBalance: '', creditLimit: wallet?.creditLimit?.toString() ?? '' },
  });
  const type = watch('type');
  const card = type === 'CREDIT_CARD';

  const onSubmit = handleSubmit(async (v) => {
    setServerError(null);
    try {
      const creditLimit = card && v.creditLimit ? Number(v.creditLimit) : null;
      if (editing) {
        await patchData(`/wallets/${wallet.id}`, { name: v.name, creditLimit });
        toast.success('Wallet updated.');
      } else {
        const amount = v.initialBalance ? Number(v.initialBalance) : 0;
        // For a credit card the number typed is the amount OWED, which is a negative balance.
        await postData('/wallets', { name: v.name, type: v.type, initialBalance: card ? -amount : amount, creditLimit });
        toast.success('Wallet created.');
      }
      await refresh();
      onClose();
    } catch (err) {
      setServerError(errorMessage(err));
    }
  });

  return (
    <Modal open={open} title={editing ? 'Edit wallet' : 'Add wallet'} onClose={onClose}>
      <form onSubmit={onSubmit} noValidate className="space-y-4">
        <Field label="Wallet name" error={errors.name?.message} {...register('name')} />
        {!editing && (
          <SelectField label="Type" options={WALLET_TYPES.map((t) => ({ value: t.value, label: t.label }))} {...register('type')} />
        )}
        {!editing && (
          <Field label={card ? 'Amount currently owed (0 if none)' : 'Money in it now (0 if empty)'} inputMode="decimal"
            error={errors.initialBalance?.message} {...register('initialBalance')} />
        )}
        {card && <Field label="Credit limit (optional)" inputMode="decimal" error={errors.creditLimit?.message} {...register('creditLimit')} />}
        {serverError && <p role="alert" className="rounded-lg bg-danger/10 px-3 py-2 text-sm text-danger">{serverError}</p>}
        <div className="flex justify-end gap-2">
          <Button variant="secondary" onClick={onClose}>Cancel</Button>
          <Button type="submit" loading={isSubmitting}>{editing ? 'Save' : 'Create wallet'}</Button>
        </div>
      </form>
    </Modal>
  );
}
