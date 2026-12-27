import { useQuery } from '@tanstack/react-query';
import { Card } from '../../components/ui/Card';
import { ErrorState } from '../../components/ui/ErrorState';
import { Skeleton } from '../../components/ui/Skeleton';
import { errorMessage, getData, type LoginActivityDto, type PageDto } from '../../lib/api';
import { browserName, formatDateTime } from '../../lib/format';

const REASONS: Record<string, string> = {
  BAD_CREDENTIALS: 'Wrong email or password',
  DEACTIVATED: 'Account deactivated',
  UNVERIFIED: 'Email not verified',
};

export function LoginHistory({ timezone }: { timezone: string }) {
  const query = useQuery({
    queryKey: ['login-activity'],
    queryFn: () => getData<PageDto<LoginActivityDto>>('/users/me/login-activity?page=0&size=10'),
    retry: false,
  });

  return (
    <Card>
      <h2 className="text-lg font-semibold">Login history</h2>
      <p className="mb-4 text-sm text-muted">Your 10 most recent login attempts. If you do not recognise one, change your password.</p>
      {query.isPending && <div aria-label="Loading login history" className="space-y-2"><Skeleton className="h-5 w-full" /><Skeleton className="h-5 w-full" /></div>}
      {query.isError && <ErrorState message={errorMessage(query.error)} onRetry={() => query.refetch()} />}
      {query.isSuccess && query.data.content.length === 0 && <p className="text-sm text-muted">No login attempts recorded yet.</p>}
      {query.isSuccess && query.data.content.length > 0 && (
        <div className="overflow-x-auto">
          <table className="w-full text-left text-sm">
            <thead className="text-xs uppercase text-muted"><tr><th className="py-2">When</th><th>Result</th><th>Browser</th><th>IP address</th></tr></thead>
            <tbody>
              {query.data.content.map((a, i) => (
                <tr key={`${a.createdAt}-${i}`} className="border-t border-line">
                  <td className="py-2">{formatDateTime(a.createdAt, timezone)}</td>
                  <td className={a.success ? 'text-teal-500' : 'text-danger'}>
                    {a.success ? 'Success' : `Failed: ${REASONS[a.failureReason ?? ''] ?? 'Unknown reason'}`}
                  </td>
                  <td>{browserName(a.userAgent)}</td>
                  <td>{a.ipAddress ?? '–'}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </Card>
  );
}
