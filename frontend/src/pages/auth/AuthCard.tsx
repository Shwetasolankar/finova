import type { ReactNode } from 'react';

/** Shared frame for login, register and password pages. */
export function AuthCard({ title, subtitle, children }: { title: string; subtitle: string; children: ReactNode }) {
  return (
    <div className="grid min-h-screen place-items-center bg-gradient-to-br from-navy-900 via-navy-800 to-navy-950 px-4 py-10">
      <div className="w-full max-w-md space-y-6 rounded-card border border-line bg-surface p-8 shadow-xl">
        <div className="flex items-center gap-2.5">
          <span className="grid h-9 w-9 place-items-center rounded-lg bg-gradient-to-br from-brand-500 to-teal-500 text-lg font-extrabold text-white">F</span>
          <span className="text-lg font-bold tracking-tight">Finova</span>
        </div>
        <div>
          <h1 className="text-2xl font-bold">{title}</h1>
          <p className="mt-1 text-sm text-muted">{subtitle}</p>
        </div>
        {children}
      </div>
    </div>
  );
}
