import { zodResolver } from '@hookform/resolvers/zod';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { Button } from '../../components/ui/Button';
import { Field } from '../../components/ui/Field';
import { errorMessage } from '../../lib/api';
import { useAuth } from '../../lib/auth';
import { loginSchema, type LoginForm } from '../../lib/schemas';
import { AuthCard } from './AuthCard';

export function LoginPage() {
  const { login } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const [serverError, setServerError] = useState<string | null>(null);
  const { register, handleSubmit, formState: { errors, isSubmitting } } =
    useForm<LoginForm>({ resolver: zodResolver(loginSchema) });

  const from = (location.state as { from?: string } | null)?.from ?? '/';

  const onSubmit = handleSubmit(async (values) => {
    setServerError(null);
    try {
      await login(values.email, values.password);
      navigate(from, { replace: true });
    } catch (err) {
      setServerError(errorMessage(err));
    }
  });

  return (
    <AuthCard title="Welcome back" subtitle="Log in to see your money at a glance.">
      <form onSubmit={onSubmit} noValidate className="space-y-4">
        <Field label="Email" type="email" autoComplete="email" error={errors.email?.message} {...register('email')} />
        <Field label="Password" type="password" autoComplete="current-password" error={errors.password?.message} {...register('password')} />
        {serverError && <p role="alert" className="rounded-lg bg-danger/10 px-3 py-2 text-sm text-danger">{serverError}</p>}
        <Button type="submit" loading={isSubmitting} className="w-full">Log in</Button>
      </form>
      <div className="flex justify-between text-sm">
        <Link to="/forgot-password" className="text-brand-500 hover:underline">Forgot password?</Link>
        <Link to="/register" className="text-brand-500 hover:underline">Create an account</Link>
      </div>
    </AuthCard>
  );
}
