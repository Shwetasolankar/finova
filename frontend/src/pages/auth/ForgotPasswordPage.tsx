import { zodResolver } from '@hookform/resolvers/zod';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { Link } from 'react-router-dom';
import { Button } from '../../components/ui/Button';
import { Field } from '../../components/ui/Field';
import { errorMessage, postData } from '../../lib/api';
import { forgotSchema, type ForgotForm } from '../../lib/schemas';
import { AuthCard } from './AuthCard';

export function ForgotPasswordPage() {
  const [serverError, setServerError] = useState<string | null>(null);
  const [sent, setSent] = useState(false);
  const { register, handleSubmit, formState: { errors, isSubmitting } } =
    useForm<ForgotForm>({ resolver: zodResolver(forgotSchema) });

  const onSubmit = handleSubmit(async ({ email }) => {
    setServerError(null);
    try {
      await postData('/auth/forgot-password', { email });
      setSent(true);
    } catch (err) {
      setServerError(errorMessage(err));
    }
  });

  return (
    <AuthCard title="Forgot your password?" subtitle="Enter your email and we will send a reset link.">
      {sent ? (
        <p role="status" className="rounded-lg bg-teal-500/10 px-3 py-3 text-sm">
          If an account exists for that email, a reset link has been sent.
        </p>
      ) : (
        <form onSubmit={onSubmit} noValidate className="space-y-4">
          <Field label="Email" type="email" autoComplete="email" error={errors.email?.message} {...register('email')} />
          {serverError && <p role="alert" className="rounded-lg bg-danger/10 px-3 py-2 text-sm text-danger">{serverError}</p>}
          <Button type="submit" loading={isSubmitting} className="w-full">Send reset link</Button>
        </form>
      )}
      <Link to="/login" className="text-sm text-brand-500 hover:underline">Back to log in</Link>
    </AuthCard>
  );
}
