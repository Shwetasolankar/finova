import { zodResolver } from '@hookform/resolvers/zod';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { Link, useSearchParams } from 'react-router-dom';
import { Button } from '../../components/ui/Button';
import { Field } from '../../components/ui/Field';
import { errorMessage, postData } from '../../lib/api';
import { resetSchema, type ResetForm } from '../../lib/schemas';
import { AuthCard } from './AuthCard';

export function ResetPasswordPage() {
  const token = useSearchParams()[0].get('token') ?? '';
  const [serverError, setServerError] = useState<string | null>(null);
  const [done, setDone] = useState(false);
  const { register, handleSubmit, formState: { errors, isSubmitting } } =
    useForm<ResetForm>({ resolver: zodResolver(resetSchema) });

  const onSubmit = handleSubmit(async ({ newPassword }) => {
    setServerError(null);
    try {
      await postData('/auth/reset-password', { token, newPassword });
      setDone(true);
    } catch (err) {
      setServerError(errorMessage(err));
    }
  });

  if (!token) {
    return (
      <AuthCard title="Reset link missing" subtitle="Open the link from your email, or request a new one.">
        <Link to="/forgot-password" className="text-sm text-brand-500 hover:underline">Request a new link</Link>
      </AuthCard>
    );
  }

  return (
    <AuthCard title="Choose a new password" subtitle="You will be logged out on all devices.">
      {done ? (
        <>
          <p role="status" className="rounded-lg bg-teal-500/10 px-3 py-3 text-sm">Your password was changed.</p>
          <Link to="/login" className="text-sm text-brand-500 hover:underline">Go to log in</Link>
        </>
      ) : (
        <form onSubmit={onSubmit} noValidate className="space-y-4">
          <Field label="New password" type="password" autoComplete="new-password" error={errors.newPassword?.message} {...register('newPassword')} />
          <Field label="Confirm new password" type="password" autoComplete="new-password" error={errors.confirmPassword?.message} {...register('confirmPassword')} />
          {serverError && <p role="alert" className="rounded-lg bg-danger/10 px-3 py-2 text-sm text-danger">{serverError}</p>}
          <Button type="submit" loading={isSubmitting} className="w-full">Change password</Button>
        </form>
      )}
    </AuthCard>
  );
}
