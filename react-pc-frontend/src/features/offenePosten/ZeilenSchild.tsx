import type { LucideIcon } from 'lucide-react';
import type { ReactNode } from 'react';
import { cn } from '../../lib/utils';

export type SchildTon = 'rot' | 'amber' | 'grau';

const TOENE: Record<SchildTon, string> = {
    rot: 'bg-red-100 text-red-700',
    amber: 'bg-amber-100 text-amber-800',
    grau: 'bg-slate-100 text-slate-700',
};

/** Kleines rundes Schild in einer Tabellenzeile („Überfällig“, „Bitte prüfen“, Zahlungsart). */
export function ZeilenSchild({ ton, icon: Icon, title, children }: {
    ton: SchildTon;
    icon?: LucideIcon;
    title?: string;
    children: ReactNode;
}) {
    return (
        <span
            title={title}
            className={cn('inline-flex items-center gap-1 whitespace-nowrap rounded-full px-2 py-0.5 text-xs font-medium', TOENE[ton])}
        >
            {Icon && <Icon aria-hidden className="w-3 h-3" />}
            {children}
        </span>
    );
}
