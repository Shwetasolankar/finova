import { Hammer } from 'lucide-react';
import { EmptyState } from '../components/ui/EmptyState';
import type { NavItem } from '../layouts/nav';

/** Honest placeholder: this screen is not built yet and says in which phase it will be. */
export function ModulePage({ item }: { item: NavItem }) {
  return (
    <div className="mx-auto max-w-4xl space-y-6">
      <h1 className="text-2xl font-bold">{item.label}</h1>
      <EmptyState
        icon={Hammer}
        title={`${item.label} is not built yet`}
        description={`${item.summary} This screen is planned for Phase ${item.phase}.`}
      />
    </div>
  );
}
