import { zodResolver } from '@hookform/resolvers/zod';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { Button } from '../../components/ui/Button';
import { Field } from '../../components/ui/Field';
import { Modal } from '../../components/ui/Modal';
import { SelectField } from '../../components/ui/SelectField';
import { TextAreaField } from '../../components/ui/TextAreaField';
import { useToast } from '../../components/ui/Toast';
import { errorMessage, postData, putData, type TransactionDto } from '../../lib/api';
import { useAuth } from '../../lib/auth';
import { isoToZonedLocal, nowLocal, zonedLocalToIso } from '../../lib/datetime';
import { useCategories, useRefreshMoney, useWallets } from '../../lib/queries';
import { transactionSchema, type TransactionForm } from '../../lib/schemas';

const PAYMENT_METHODS = ['', 'Cash', 'UPI', 'Debit card', 'Credit card', 'Net banking', 'Other'];
const TYPES: { value: TransactionForm['type']; label: string }[] = [
  { value: 'EXPENSE', label: 'Expense' }, { value: 'INCOME', label: 'Income' }, { value: 'TRANSFER', label: 'Transfer' },
];

interface Props { open: boolean; transaction: TransactionDto | null; onClose: () => void }

/** Adds a transaction, or edits one (its type is then fixed). Dates are typed in the user's own timezone. */
export function TransactionFormModal({ open, transaction, onClose }: Props) {
  const { user } = useAuth();
  const timezone = user?.timezone ?? 'UTC';
  const toast = useToast();
  const refresh = useRefreshMoney();
  const wallets = useWallets();
  const categories = useCategories();
  const [serverError, setServerError] = useState<string | null>(null);
  const editing = transaction !== null;

  const usable = (wallets.data ?? []).filter((w) => !w.archived || w.id === transaction?.walletId || w.id === transaction?.toWalletId);
  const { register, handleSubmit, watch, formState: { errors, isSubmitting } } = useForm<TransactionForm>({
    resolver: zodResolver(transactionSchema),
    defaultValues: transaction
      ? {
          type: transaction.type as TransactionForm['type'], walletId: String(transaction.walletId),
          toWalletId: transaction.toWalletId ? String(transaction.toWalletId) : '',
          categoryId: transaction.categoryId ? String(transaction.categoryId) : '', amount: transaction.amount.toFixed(2),
          occurredAt: isoToZonedLocal(transaction.occurredAt, timezone), description: transaction.description ?? '',
          merchant: transaction.merchant ?? '', paymentMethod: transaction.paymentMethod ?? '', notes: transaction.notes ?? '',
        }
      : { type: 'EXPENSE', walletId: '', toWalletId: '', categoryId: '', amount: '', occurredAt: nowLocal(timezone), description: '', merchant: '', paymentMethod: '', notes: '' },
  });
  const type = watch('type');
  const kindCategories = (categories.data ?? []).filter((c) => c.kind === type);
  const walletOptions = [{ value: '', label: 'Choose…' }, ...usable.map((w) => ({ value: String(w.id), label: w.name }))];

  const onSubmit = handleSubmit(async (v) => {
    setServerError(null);
    const body = {
      type: v.type, walletId: Number(v.walletId), toWalletId: v.type === 'TRANSFER' ? Number(v.toWalletId) : null,
      categoryId: v.type !== 'TRANSFER' && v.categoryId ? Number(v.categoryId) : null, amount: Number(v.amount),
      description: v.description || null, merchant: v.merchant || null, paymentMethod: v.paymentMethod || null, notes: v.notes || null,
      occurredAt: zonedLocalToIso(v.occurredAt, timezone),
    };
    try {
      if (editing) await putData(`/transactions/${transaction.id}`, body);
      else await postData('/transactions', body);
      toast.success(editing ? 'Transaction updated.' : 'Transaction added.');
      await refresh();
      onClose();
    } catch (err) {
      setServerError(errorMessage(err));
    }
  });

  return (
    <Modal open={open} wide title={editing ? 'Edit transaction' : 'Add transaction'} onClose={onClose}>
      <form onSubmit={onSubmit} noValidate className="grid gap-4 sm:grid-cols-2">
        {!editing && (
          <fieldset className="sm:col-span-2">
            <legend className="mb-1.5 text-sm font-medium">Type</legend>
            <div className="flex gap-2">
              {TYPES.map((t) => (
                <label key={t.value} className={`flex-1 cursor-pointer rounded-lg border px-3 py-2 text-center text-sm font-medium ${type === t.value ? 'border-brand-500 bg-brand-500/10 text-brand-500' : 'border-line'}`}>
                  <input type="radio" value={t.value} className="sr-only" {...register('type')} />{t.label}
                </label>
              ))}
            </div>
          </fieldset>
        )}
        <SelectField label={type === 'TRANSFER' ? 'From wallet' : 'Wallet'} options={walletOptions} error={errors.walletId?.message} {...register('walletId')} />
        {type === 'TRANSFER'
          ? <SelectField label="To wallet" options={walletOptions} error={errors.toWalletId?.message} {...register('toWalletId')} />
          : <SelectField label="Category" options={[{ value: '', label: 'No category' }, ...kindCategories.map((c) => ({ value: String(c.id), label: c.name }))]} {...register('categoryId')} />}
        <Field label="Amount" inputMode="decimal" error={errors.amount?.message} {...register('amount')} />
        <Field label="Date and time" type="datetime-local" error={errors.occurredAt?.message} {...register('occurredAt')} />
        <Field label="Description" error={errors.description?.message} {...register('description')} />
        {type !== 'TRANSFER' && <Field label="Merchant" error={errors.merchant?.message} {...register('merchant')} />}
        {type !== 'TRANSFER' && <SelectField label="Payment method" options={PAYMENT_METHODS.map((m) => ({ value: m, label: m || 'Not specified' }))} {...register('paymentMethod')} />}
        <div className="sm:col-span-2"><TextAreaField label="Notes" error={errors.notes?.message} {...register('notes')} /></div>
        {serverError && <p role="alert" className="rounded-lg bg-danger/10 px-3 py-2 text-sm text-danger sm:col-span-2">{serverError}</p>}
        <div className="flex justify-end gap-2 sm:col-span-2">
          <Button variant="secondary" onClick={onClose}>Cancel</Button>
          <Button type="submit" loading={isSubmitting}>{editing ? 'Save changes' : 'Add transaction'}</Button>
        </div>
      </form>
    </Modal>
  );
}
