import { forwardRef, useId, type TextareaHTMLAttributes } from 'react';

interface Props extends TextareaHTMLAttributes<HTMLTextAreaElement> { label: string; error?: string }

export const TextAreaField = forwardRef<HTMLTextAreaElement, Props>(function TextAreaField({ label, error, className = '', ...rest }, ref) {
  const id = useId();
  return (
    <div className="space-y-1.5">
      <label htmlFor={id} className="text-sm font-medium">{label}</label>
      <textarea ref={ref} id={id} rows={2} aria-invalid={error ? true : undefined}
        className={`w-full rounded-lg border bg-surface px-3 py-2 text-sm outline-none focus:border-brand-500 ${error ? 'border-danger' : 'border-line'} ${className}`} {...rest} />
      {error && <p className="text-xs text-danger">{error}</p>}
    </div>
  );
});
