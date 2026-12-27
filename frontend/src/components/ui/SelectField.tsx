import { forwardRef, useId, type SelectHTMLAttributes } from 'react';

interface Props extends SelectHTMLAttributes<HTMLSelectElement> {
  label: string;
  error?: string;
  options: { value: string; label: string }[];
}

export const SelectField = forwardRef<HTMLSelectElement, Props>(function SelectField({ label, error, options, className = '', ...rest }, ref) {
  const id = useId();
  return (
    <div className="space-y-1.5">
      <label htmlFor={id} className="text-sm font-medium">{label}</label>
      <select
        ref={ref}
        id={id}
        aria-invalid={error ? true : undefined}
        className={`w-full rounded-lg border bg-surface px-3 py-2 text-sm outline-none focus:border-brand-500 ${error ? 'border-danger' : 'border-line'} ${className}`}
        {...rest}
      >
        {options.map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}
      </select>
      {error && <p className="text-xs text-danger">{error}</p>}
    </div>
  );
});
