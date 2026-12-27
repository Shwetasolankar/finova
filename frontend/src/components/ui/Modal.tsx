import { useEffect, useId, type ReactNode } from 'react';

interface Props { open: boolean; title: string; onClose: () => void; children: ReactNode; wide?: boolean }

/** A dialog for forms. Escape or clicking outside closes it. */
export function Modal({ open, title, onClose, children, wide = false }: Props) {
  const titleId = useId();
  useEffect(() => {
    if (!open) return;
    const onKey = (e: KeyboardEvent) => { if (e.key === 'Escape') onClose(); };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [open, onClose]);

  if (!open) return null;
  return (
    <div className="fixed inset-0 z-40 grid place-items-center overflow-y-auto p-4">
      <div className="fixed inset-0 bg-black/50" aria-hidden onClick={onClose} />
      <div role="dialog" aria-modal="true" aria-labelledby={titleId}
        className={`relative my-8 w-full space-y-4 rounded-card border border-line bg-surface p-6 shadow-xl ${wide ? 'max-w-xl' : 'max-w-md'}`}>
        <h2 id={titleId} className="text-lg font-semibold">{title}</h2>
        {children}
      </div>
    </div>
  );
}
