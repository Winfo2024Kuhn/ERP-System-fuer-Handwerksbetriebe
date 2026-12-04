import { useSortable } from '@dnd-kit/sortable';
import { GripVertical } from 'lucide-react';
import { cn } from '../../lib/utils';
import { useZiehZustand } from './ziehZustand';
import { griffBeschriftung } from './ziehAnsagen';
import type { DocBlock } from './types';

interface SortableBlockProps {
    block: DocBlock;
    children: React.ReactNode;
    isLocked: boolean;
    /**
     * `aussen`: Griff links neben der Karte (oberste Ebene).
     * `innen`: Griff im Rand des Bauabschnitts (Karten im Abschnitt).
     */
    griff?: 'aussen' | 'innen';
}

/**
 * Hülle einer ziehbaren Karte im Dokumenteditor: Griff links (sichtbar bei
 * Hover/Fokus), rose Einfügelinie, wenn die gezogene Karte hier landen würde,
 * und ein ruhiger Platzhalter am Ursprung. Die Karten selbst verschieben sich
 * beim Ziehen nicht – die Linie zeigt, wo es landet.
 */
export function SortableBlock({ block, children, isLocked, griff = 'aussen' }: SortableBlockProps) {
    const { attributes, listeners, setNodeRef, setActivatorNodeRef, isDragging } = useSortable({
        id: block.id,
        disabled: isLocked,
    });
    const zieh = useZiehZustand();

    const linie = zieh.aktivId !== null && zieh.aktivId !== block.id && zieh.ueberId === block.id
        ? (zieh.danach ? 'nach' : 'vor')
        : null;
    const innen = griff === 'innen';

    return (
        <div
            ref={setNodeRef}
            className={cn('relative', innen ? 'group/kind' : 'group/zieh')}
            data-block-id={block.id}
        >
            {linie && <Einfuegelinie seite={linie} />}
            {!isLocked && (
                <button
                    type="button"
                    ref={setActivatorNodeRef}
                    {...attributes}
                    {...listeners}
                    aria-label={griffBeschriftung(block)}
                    title={`${griffBeschriftung(block)} (ziehen oder Leertaste, dann Pfeiltasten)`}
                    className={cn(
                        'absolute top-3 z-10 flex h-8 w-6 items-center justify-center rounded-md text-slate-400',
                        'cursor-grab active:cursor-grabbing touch-none transition-colors',
                        'hover:bg-rose-50 hover:text-rose-600 focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500/40 focus-visible:opacity-100',
                        innen
                            ? '-left-7 opacity-0 group-hover/kind:opacity-100'
                            : '-left-8 opacity-0 group-hover/zieh:opacity-100',
                        isDragging && 'opacity-100',
                    )}
                >
                    <GripVertical className="h-4 w-4" aria-hidden="true" />
                </button>
            )}
            {/* Immer dieselben Hüllen, damit Editoren beim Ziehen nicht neu entstehen.
                Ursprung beim Ziehen: gleiche Höhe, Inhalt unsichtbar, ruhiger gestrichelter Rahmen. */}
            <div className={cn(isDragging && 'rounded-lg bg-slate-50 outline-2 outline-dashed outline-slate-300')}>
                <div className={cn(isDragging && 'invisible')} aria-hidden={isDragging || undefined}>{children}</div>
            </div>
        </div>
    );
}

function Einfuegelinie({ seite }: { seite: 'vor' | 'nach' }) {
    return (
        <div
            data-testid="einfuegelinie"
            aria-hidden="true"
            className={cn(
                'pointer-events-none absolute inset-x-0 z-20 h-0.5 rounded-full bg-rose-500',
                seite === 'vor' ? '-top-1.5' : '-bottom-1.5',
            )}
        >
            <span className="absolute -left-1 -top-[3px] h-2 w-2 rounded-full bg-rose-500" />
        </div>
    );
}
