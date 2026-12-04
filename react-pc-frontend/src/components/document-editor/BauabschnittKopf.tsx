import { useState } from 'react';
import { ChevronDown, ChevronUp, FolderOpen, Pencil, Plus, Trash2 } from 'lucide-react';
import { Button } from '../ui/button';
import { cn } from '../../lib/utils';
import type { DocBlock } from './types';

interface BauabschnittKopfProps {
    block: DocBlock;
    sectionPosition: string;
    isLocked: boolean;
    collapsed: boolean;
    onCollapsedChange: (collapsed: boolean) => void;
    /** Eine gezogene Karte würde in diesem Abschnitt landen. */
    isOver: boolean;
    /** Zugeklappt ist der Kopf die Ablagefläche (landet am Ende des Abschnitts). */
    ablageRef?: (node: HTMLElement | null) => void;
    anzahlKinder: number;
    onUpdate: (id: string, updates: Partial<DocBlock>) => void;
    onRemove: (id: string) => void;
    onAddIntoSection?: (sectionId: string) => void;
}

const ICON_KNOPF = 'h-7 w-7 p-0 rounded-md text-slate-400';

/**
 * Heller Kopf eines Bauabschnitts: Name (per Klick umbenennbar), Anzahl und die
 * Knöpfe Einfügen, Auf-/Zuklappen und Löschen. Zugeklappt nimmt er gezogene
 * Karten an.
 */
export function BauabschnittKopf({
    block, sectionPosition, isLocked, collapsed, onCollapsedChange, isOver, ablageRef,
    anzahlKinder, onUpdate, onRemove, onAddIntoSection,
}: BauabschnittKopfProps) {
    const [editing, setEditing] = useState(false);
    const [localLabel, setLocalLabel] = useState(block.sectionLabel || '');
    const ablageAktiv = collapsed && isOver;
    const name = block.sectionLabel?.trim() ?? '';

    const handleBlur = () => {
        setEditing(false);
        if (localLabel !== block.sectionLabel) onUpdate(block.id, { sectionLabel: localLabel });
    };

    return (
        <div
            ref={collapsed ? ablageRef : undefined}
            className={cn(
                'px-4 py-2.5 flex items-center justify-between gap-3 rounded-t-lg motion-safe:transition-colors',
                ablageAktiv ? 'bg-rose-50' : 'bg-white',
                collapsed && anzahlKinder === 0 && 'rounded-b-lg',
            )}
        >
            <div className="flex items-center gap-3 flex-1 min-w-0">
                <div className="w-7 h-7 rounded-md bg-rose-50 flex items-center justify-center flex-shrink-0">
                    <FolderOpen className="w-4 h-4 text-rose-500" aria-hidden="true" />
                </div>
                <div className="flex-1 min-w-0">
                    <div className="text-[11px] font-semibold uppercase tracking-wider text-slate-400">
                        Bauabschnitt {sectionPosition}
                    </div>
                    {editing && !isLocked ? (
                        <input
                            type="text"
                            value={localLabel}
                            onChange={(e) => setLocalLabel(e.target.value)}
                            onBlur={handleBlur}
                            onKeyDown={(e) => { if (e.key === 'Enter') (e.target as HTMLInputElement).blur(); }}
                            autoFocus
                            placeholder="z.B. Rohbauarbeiten, Stahlkonstruktion..."
                            data-verlauf-feld="sectionLabel"
                            data-eigenes-rueckgaengig="true"
                            className="w-full bg-transparent text-sm font-semibold text-slate-900 border-b border-rose-400 focus:outline-none placeholder:text-slate-400"
                        />
                    ) : (
                        <button
                            type="button"
                            disabled={isLocked}
                            aria-label={name ? `Bauabschnitt „${name}“ umbenennen` : 'Bauabschnitt benennen'}
                            onClick={(e) => {
                                e.stopPropagation();
                                setLocalLabel(block.sectionLabel || '');
                                setEditing(true);
                            }}
                            className="group/name max-w-full inline-flex items-center gap-1.5 text-left text-sm font-semibold rounded focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500/40 disabled:cursor-default"
                        >
                            <span className={cn('truncate', name ? 'text-slate-900' : 'text-slate-400 font-medium')}>
                                {name || 'Klicken zum Benennen…'}
                            </span>
                            {!isLocked && (
                                <Pencil
                                    className="w-3 h-3 flex-shrink-0 text-slate-400 opacity-0 group-hover/name:opacity-100 group-focus-visible/name:opacity-100"
                                    aria-hidden="true"
                                />
                            )}
                        </button>
                    )}
                </div>
            </div>
            <div className="flex items-center gap-1 flex-shrink-0">
                {ablageAktiv ? (
                    <span className="text-xs font-semibold text-rose-700 mr-1">Hier ablegen</span>
                ) : anzahlKinder > 0 && (
                    <span className="text-[11px] font-medium text-slate-400 tabular-nums mr-1">{anzahlKinder} Pos.</span>
                )}
                {!isLocked && onAddIntoSection && (
                    <Button
                        variant="ghost"
                        size="sm"
                        onClick={(e) => { e.stopPropagation(); onAddIntoSection(block.id); }}
                        aria-label="In diesen Bauabschnitt einfügen"
                        title="In diesen Bauabschnitt einfügen (Leistung, Stundensatz oder Textbaustein)"
                        className={cn(ICON_KNOPF, 'hover:text-rose-600 hover:bg-rose-50')}
                    >
                        <Plus className="w-3.5 h-3.5" aria-hidden="true" />
                    </Button>
                )}
                <Button
                    variant="ghost"
                    size="sm"
                    onClick={(e) => { e.stopPropagation(); onCollapsedChange(!collapsed); }}
                    aria-label={collapsed ? 'Aufklappen' : 'Zuklappen'}
                    aria-expanded={!collapsed}
                    title={collapsed ? 'Aufklappen' : 'Zuklappen'}
                    className={cn(ICON_KNOPF, 'hover:text-rose-600 hover:bg-rose-50')}
                >
                    {collapsed
                        ? <ChevronDown className="w-3.5 h-3.5" aria-hidden="true" />
                        : <ChevronUp className="w-3.5 h-3.5" aria-hidden="true" />}
                </Button>
                <Button
                    variant="ghost"
                    size="sm"
                    onClick={(e) => { e.stopPropagation(); onRemove(block.id); }}
                    disabled={isLocked}
                    aria-label="Bauabschnitt löschen"
                    title="Bauabschnitt löschen (die Positionen bleiben im Dokument)"
                    className={cn(ICON_KNOPF, 'hover:text-red-600 hover:bg-red-50')}
                >
                    <Trash2 className="w-3.5 h-3.5" aria-hidden="true" />
                </Button>
            </div>
        </div>
    );
}
