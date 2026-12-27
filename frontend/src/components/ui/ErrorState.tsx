import { AlertTriangle } from 'lucide-react';
import { Button } from './Button';

export function ErrorState({ message, onRetry }: { message: string; onRetry?: () => void }) {
  return (
    <div role="alert" className="flex flex-col items-start gap-3 rounded-card border border-danger/40 bg-danger/5 p-5">
      <div className="flex items-center gap-2 font-semibold text-danger">
        <AlertTriangle className="h-5 w-5" aria-hidden /> Could not load this
      </div>
      <p className="text-sm text-muted">{message}</p>
      {onRetry && <Button variant="secondary" onClick={onRetry}>Try again</Button>}
    </div>
  );
}
