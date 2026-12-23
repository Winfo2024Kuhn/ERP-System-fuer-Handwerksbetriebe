import { useState } from 'react';
import { Plus } from 'lucide-react';
import { useDroppable } from '@dnd-kit/core';
import { SortableContext } from '@dnd-kit/sortable';
import { cn } from '../../lib/utils';
import { ServiceBlock } from './ServiceBlock';
import { TextBlock } from './TextBlock';
import { SortableBlock } from './SortableBlock';
import { AlternativGruppeBox } from './AlternativGruppeBox';
import { BauabschnittKopf } from './BauabschnittKopf';
import { inhaltKurz } from './bauabschnittInhalt';
import { abschnittsAbwurfId } from './blockVerschieben';
import { KEINE_VERSCHIEBUNG } from './keineVerschiebung';
import { useZiehZustand } from './ziehZustand';
import { calculateSectionSubtotal, formatCurrency, gruppiereFuerAnzeige } from './helpers';
import type { TiptapAenderungsArt } from '../tiptapVerlauf';
import type { ChipArt } from './chip/chipPlatzhalter';
import type { DocBlock, EditorInstance } from './types';

/** Was ein Textbaustein im Bauabschnitt vom Editor braucht (wie auf oberster Ebene). */
export interface TextAnbindung {
    prepareContent: (text: string) => string;
    serializeContent: (html: string) => string;
    onChipClick?: (art: ChipArt, anker: DOMRect) => void;
    onInStammdatenSpeichern?: (id: string) => void;
}

interface SectionHeaderBlockProps {
    block: DocBlock;
    isLocked: boolean;
    isActive: boolean;
    activeEditorId: string | null;
    editorRefs: React.MutableRefObject<Record<string, EditorInstance | null>>;
    onUpdate: (id: string, updates: Partial<DocBlock>, art?: TiptapAenderungsArt) => void;
    onUpdateChild: (sectionId: string, childId: string, updates: Partial<DocBlock>, art?: TiptapAenderungsArt) => void;
    onRemove: (id: string) => void;
    onRemoveChild: (sectionId: string, childId: string) => void;
    onEjectChild: (sectionId: string, childId: string) => void;
    /** Setzt eine Leistung des Bauabschnitts auf "fest beauftragt" oder "optional". */
    onChildModusWechsel: (sectionId: string, childId: string, modus: 'fest' | 'optional') => void;
    /** Oeffnet den Dialog, in dem die Entweder-Oder-Gruppe zusammengestellt wird. */
    onAlternativOeffnen: (childId: string) => void;
    onFocus: (blockId: string) => void;
    onEditorFocus: (editor: EditorInstance | null) => void;
    getPositionString: (block: DocBlock) => string;
    sectionPosition: string;
    /** Oeffnet den AddTypeDialog mit dem angegebenen Anker (Leistung-Karte unterhalb). */
    onAddBelow?: (anchorId: string) => void;
    /** Oeffnet den AddTypeDialog mit "in diesen Bauabschnitt einfuegen" als Ziel. */
    onAddIntoSection?: (sectionId: string) => void;
    /** Benennt eine Entweder-Oder-Gruppe um (dokumentweit). */
    onGruppeUmbenennen?: (alt: string, neu: string) => void;
    /** Loest eine Entweder-Oder-Gruppe auf; die Varianten bleiben Optional-Positionen. */
    onGruppeAufloesen?: (name: string) => void;
    /** Standard false. Siehe TiptapEditorProps.verlaufsModus. */
    verlaufsModus?: boolean;
    /** Ob eine Leistung des Bauabschnitts in die Stammdaten gespeichert werden kann (siehe ServiceBlock). */
    kannLeistungInStammdatenSpeichern?: (child: DocBlock) => boolean;
    /** Oeffnet den Dialog „In Stammdaten speichern“ fuer eine Leistung des Bauabschnitts. */
    onLeistungInStammdatenSpeichern?: (childId: string) => void;
    /** Textbausteine im Bauabschnitt: ohne diese Angabe nur lesbar. */
    textAnbindung?: TextAnbindung;
}

export function SectionHeaderBlock({
    block,
    isLocked,
    isActive,
    activeEditorId,
    editorRefs,
    onUpdate,
    onUpdateChild,
    onRemove,
    onRemoveChild,
    onEjectChild,
    onChildModusWechsel,
    onAlternativOeffnen,
    onFocus,
    onEditorFocus,
    getPositionString,
    sectionPosition,
    onAddBelow,
    onAddIntoSection,
    onGruppeUmbenennen,
    onGruppeAufloesen,
    verlaufsModus,
    kannLeistungInStammdatenSpeichern,
    onLeistungInStammdatenSpeichern,
    textAnbindung,
}: SectionHeaderBlockProps) {
    // Beim Oeffnen ist jeder Bauabschnitt zu — bei 20 Positionen ist die
    // Uebersicht sonst weg. Reine Ansichtssache, wird nicht persistiert.
    const [collapsed, setCollapsed] = useState(true);

    const { setNodeRef } = useDroppable({ id: abschnittsAbwurfId(block.id) });
    const zieh = useZiehZustand();
    // Hervorheben, wenn die gezogene Karte in diesem Abschnitt landen würde.
    const isOver = zieh.aktivId !== null && zieh.zielBehaelter === block.id;

    const children = block.children || [];
    const subtotal = calculateSectionSubtotal(block);

    /**
     * Rendert ein Kind des Bauabschnitts (Leistung oder Textbaustein) mit
     * eigenem Griff. Ausgelagert, weil eine Leistung entweder direkt in der
     * Liste steht oder — als Variante einer Auswahl — in der AlternativGruppeBox.
     */
    const renderChild = (child: DocBlock) => {
        const auswerfen = isLocked ? undefined : () => onEjectChild(block.id, child.id);
        return (
            <SortableBlock key={child.id} block={child} isLocked={isLocked} griff="innen">
                {child.type === 'TEXT' ? (
                    <TextBlock
                        block={child}
                        isLocked={isLocked || !textAnbindung}
                        isActive={activeEditorId === child.id}
                        editorRefs={editorRefs}
                        onEditorReady={(key, editor) => { editorRefs.current[key] = editor; }}
                        onUpdate={(id, updates, art) => onUpdateChild(block.id, id, updates, art)}
                        onRemove={(id) => onRemoveChild(block.id, id)}
                        onFocus={onFocus}
                        onEditorFocus={onEditorFocus}
                        prepareContent={textAnbindung?.prepareContent ?? (t => t)}
                        serializeContent={textAnbindung?.serializeContent ?? (h => h)}
                        onChipClick={textAnbindung?.onChipClick}
                        onAddBelow={onAddBelow}
                        verlaufsModus={verlaufsModus}
                        onInStammdatenSpeichern={textAnbindung?.onInStammdatenSpeichern}
                        onAuswerfen={auswerfen}
                    />
                ) : (
                    <ServiceBlock
                        block={child}
                        positionNumber={getPositionString(child)}
                        isLocked={isLocked}
                        isActive={activeEditorId === child.id}
                        editorRefs={editorRefs}
                        onEditorReady={(key, editor) => { editorRefs.current[key] = editor; }}
                        onUpdate={(id, updates, art) => onUpdateChild(block.id, id, updates, art)}
                        onRemove={(id) => onRemoveChild(block.id, id)}
                        onModusWechsel={(id, modus) => onChildModusWechsel(block.id, id, modus)}
                        onAlternativOeffnen={onAlternativOeffnen}
                        onFocus={onFocus}
                        onEditorFocus={onEditorFocus}
                        onAddBelow={onAddBelow}
                        verlaufsModus={verlaufsModus}
                        kannInStammdatenSpeichern={kannLeistungInStammdatenSpeichern?.(child) ?? false}
                        onInStammdatenSpeichern={onLeistungInStammdatenSpeichern}
                        onAuswerfen={auswerfen}
                    />
                )}
            </SortableBlock>
        );
    };

    return (
        <div
            className={cn(
                "bg-white rounded-lg border border-l-[3px] shadow-sm motion-safe:transition-[border-color,box-shadow]",
                isOver
                    ? "border-rose-400 border-l-rose-500 ring-2 ring-rose-400/30"
                    : isActive
                        ? "border-rose-200 border-l-rose-500 ring-2 ring-rose-500/30"
                        : "border-slate-200 border-l-rose-300 hover:border-slate-300 hover:border-l-rose-300"
            )}
            onClick={(e) => {
                // Klick in eine Karte des Abschnitts: die Karte wird aktiv, nicht der Abschnitt.
                const karte = (e.target as HTMLElement).closest('[data-block-id]');
                if (karte && karte.getAttribute('data-block-id') !== block.id && e.currentTarget.contains(karte)) return;
                onFocus(block.id);
            }}
        >
            <BauabschnittKopf
                block={block}
                sectionPosition={sectionPosition}
                isLocked={isLocked}
                collapsed={collapsed}
                onCollapsedChange={setCollapsed}
                isOver={isOver}
                ablageRef={setNodeRef}
                anzahlKinder={children.length}
                onUpdate={onUpdate}
                onRemove={onRemove}
                onAddIntoSection={onAddIntoSection}
            />

            {/* Collapsed Summary */}
            {collapsed && children.length > 0 && (
                <div className="px-4 py-2 bg-slate-50/60 border-t border-slate-200 flex items-center justify-between rounded-b-lg">
                    <span className="text-xs text-slate-500">
                        {inhaltKurz(children)}
                    </span>
                    <span className="text-xs font-semibold text-slate-900 tabular-nums">
                        {formatCurrency(subtotal)} €
                    </span>
                </div>
            )}

            {/* Children + Drop Zone (when expanded) */}
            {!collapsed && (
                <div ref={collapsed ? undefined : setNodeRef} className="bg-slate-50/60 border-t border-slate-200 min-h-[1px] rounded-b-lg">
                    {/* Children: eigener Sortierbereich, links Platz für die Griffe */}
                    {children.length > 0 && (
                        <SortableContext items={children.map(c => c.id)} strategy={KEINE_VERSCHIEBUNG}>
                        <div className="pl-9 pr-3 pt-3 space-y-2.5">
                            {gruppiereFuerAnzeige(children).map(eintrag => (
                                eintrag.art === 'gruppe' ? (
                                    <AlternativGruppeBox
                                        key={eintrag.positionen[0].id}
                                        name={eintrag.name}
                                        isLocked={isLocked || !onGruppeUmbenennen}
                                        onUmbenennen={(alt, neu) => onGruppeUmbenennen?.(alt, neu)}
                                        onAufloesen={(name) => onGruppeAufloesen?.(name)}
                                    >
                                        {eintrag.positionen.map(v => renderChild(v))}
                                    </AlternativGruppeBox>
                                ) : renderChild(eintrag.block)
                            ))}
                        </div>
                        </SortableContext>
                    )}

                    {/* Drop Zone + "+"-Button */}
                    {!isLocked && (
                        <div className={cn(
                            "mx-3 my-3 py-3 border-2 border-dashed rounded-lg flex items-center justify-center gap-3 transition-colors",
                            isOver
                                ? "border-rose-400 bg-rose-50 text-rose-600"
                                : children.length === 0
                                    ? "border-slate-300 text-slate-400"
                                    : "border-slate-200 text-slate-400 hover:border-slate-300"
                        )}>
                            {isOver ? (
                                <p className="text-xs font-medium">Hier ablegen</p>
                            ) : (
                                <>
                                    <p className="text-xs">
                                        {children.length === 0 ? 'Bauabschnitt befüllen:' : 'Weitere Position hinzufügen:'}
                                    </p>
                                    {onAddIntoSection && (
                                        <button
                                            type="button"
                                            onClick={(e) => { e.stopPropagation(); onAddIntoSection(block.id); }}
                                            className="inline-flex items-center gap-1 px-3 py-1 rounded-full bg-rose-600 text-white text-xs font-semibold hover:bg-rose-700 shadow-sm transition-colors"
                                            title="Leistung, Stundensatz oder Textbaustein einfügen"
                                        >
                                            <Plus className="w-3.5 h-3.5" />
                                            Einfügen
                                        </button>
                                    )}
                                    <span className="text-[10px] text-slate-400">oder per Drag &amp; Drop</span>
                                </>
                            )}
                        </div>
                    )}

                    {/* Auto-Subtotal */}
                    {children.length > 0 && (
                        <div className="px-3 pb-3">
                            <div className="flex items-center justify-between px-4 py-2.5 bg-rose-50 border border-rose-200 rounded-lg">
                                <span className="text-xs font-semibold text-rose-700 uppercase tracking-wide">
                                    Zwischensumme {block.sectionLabel || ''}
                                </span>
                                <span className="text-sm font-bold text-slate-900 tabular-nums">
                                    {formatCurrency(subtotal)} €
                                </span>
                            </div>
                        </div>
                    )}
                </div>
            )}
        </div>
    );
}
