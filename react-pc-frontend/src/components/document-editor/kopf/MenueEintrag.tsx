import type { LucideIcon } from 'lucide-react';
import { DropdownMenuItem } from '../../ui/dropdown-menu';

interface MenueEintragProps {
    Icon: LucideIcon;
    label: string;
    /** Kurze Erklärung unter dem Namen (z. B. der frühere Tooltip). */
    beschreibung?: string;
    onSelect: () => void;
    disabled?: boolean;
}

/** Ein Eintrag in den Menüs der Editor-Kopfleiste: Symbol, Name, optional eine Erklärzeile. */
export function MenueEintrag({ Icon, label, beschreibung, onSelect, disabled }: MenueEintragProps) {
    return (
        <DropdownMenuItem onSelect={onSelect} disabled={disabled} className={beschreibung ? 'items-start gap-3 py-2' : 'gap-2.5'}>
            <Icon className={beschreibung ? 'mt-0.5 text-slate-500' : 'text-slate-500'} aria-hidden="true" />
            {beschreibung ? (
                <span className="flex min-w-0 flex-col">
                    <span className="font-medium text-slate-900">{label}</span>
                    <span className="text-xs text-slate-500">{beschreibung}</span>
                </span>
            ) : label}
        </DropdownMenuItem>
    );
}

/** Warum Drucken und Versenden gesperrt sind, solange schon ein PDF entsteht. */
export const PDF_ENTSTEHT = 'Geht gleich wieder. Gerade entsteht ein PDF.';

/** Gleiche Optik für alle Knöpfe der Editor-Kopfleiste. */
export const KOPF_KNOPF = 'h-7 px-2 text-[11px] gap-1 rounded-md text-slate-600 hover:text-slate-900';
