import { useQuery } from '@tanstack/react-query';
import { Link, useSearchParams } from 'react-router-dom';
import { Skeleton } from '../../components/ui/Skeleton';
import { errorMessage, postData } from '../../lib/api';
import { AuthCard } from './AuthCard';

export function VerifyEmailPage() {
  const token = useSearchParams()[0].get('token') ?? '';
  const verify = useQuery({
    queryKey: ['verify-email', token],
    queryFn: () => postData('/auth/verify-email', { token }),
    enabled: token.length > 0,
    retry: false,
    staleTime: Infinity,
  });

  return (
    <AuthCard title="Email verification" subtitle="Confirming your email address.">
      {!token && <p role="alert" className="text-sm text-danger">The verification link is incomplete.</p>}
      {token && verify.isPending && <Skeleton className="h-5 w-48" />}
      {verify.isSuccess && <p role="status" className="rounded-lg bg-teal-500/10 px-3 py-3 text-sm">Your email is verified.</p>}
      {verify.isError && <p role="alert" className="text-sm text-danger">{errorMessage(verify.error)}</p>}
      <Link to="/login" className="text-sm text-brand-500 hover:underline">Go to log in</Link>
    </AuthCard>
  );
}
