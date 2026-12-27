import { zodResolver } from '@hookform/resolvers/zod';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { Link } from 'react-router-dom';
import { Button } from '../../components/ui/Button';
import { Field } from '../../components/ui/Field';
import { errorMessage } from '../../lib/api';
import { useAuth } from '../../lib/auth';
import { registerSchema, type RegisterForm } from '../../lib/schemas';
import { AuthCard } from './AuthCard';

export function RegisterPage() {
  const { register: signUp } = useAuth();
  const [serverError, setServerError] = useState<string | null>(null);
  const [done, setDone] = useState(false);
  const { register, handleSubmit, formState: { errors, isSubmitting } } =
    useForm<RegisterForm>({ resolver: zodResolver(registerSchema) });

  const onSubmit = handleSubmit(async ({ fullName, email, password }) => {
    setServerError(null);
    try {
      await signUp({ fullName, email, password });
      setDone(true);
    } catch (err) {
      setServerError(errorMessage(err));
    }
  });

  if (done) {
    return (
      <AuthCard title="Account created" subtitle="You can log in now.">
        <Link to="/login" className="inline-flex w-full justify-center rounded-lg bg-brand-500 px-4 py-2 text-sm font-semibold text-white hover:bg-brand-600">Go to log in</Link>
      </AuthCard>
    );
  }

  return (
    <AuthCard title="Create your account" subtitle="Smart Finance. Smarter Decisions.">
      <form onSubmit={onSubmit} noValidate className="space-y-4">
        <Field label="Full name" autoComplete="name" error={errors.fullName?.message} {...register('fullName')} />
        <Field label="Email" type="email" autoComplete="email" error={errors.email?.message} {...register('email')} />
        <Field label="Password" type="password" autoComplete="new-password" error={errors.password?.message} {...register('password')} />
        <Field label="Confirm password" type="password" autoComplete="new-password" error={errors.confirmPassword?.message} {...register('confirmPassword')} />
        {serverError && <p role="alert" className="rounded-lg bg-danger/10 px-3 py-2 text-sm text-danger">{serverError}</p>}
        <Button type="submit" loading={isSubmitting} className="w-full">Create account</Button>
      </form>
      <p className="text-sm text-muted">Already have an account? <Link to="/login" className="text-brand-500 hover:underline">Log in</Link></p>
    </AuthCard>
  );
}
