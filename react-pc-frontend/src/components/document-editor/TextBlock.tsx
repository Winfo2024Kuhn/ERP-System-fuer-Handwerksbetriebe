import { ArrowUpFromLine, BookmarkPlus, FileText, Trash2, Plus } from 'lucide-react';
import { TiptapEditor } from '../TiptapEditor';
import { KartenAktion, KartenAktionsLeiste } from './KartenAktionen';
import { cn } from '../../lib/utils';
import type { TiptapAenderungsArt } from '../tiptapVerlauf';
import { CHIP_SELEKTOR, chipArtVon, type ChipArt } from './chip/chipPlatzhalter';
import type { DocBlock, EditorInstance } from './types';

interface TextBlockProps {
    block: DocBlock;
    isLocked: boolean;
    isActive: boolean;
    editorRefs: React.MutableRefObject<Record<string, EditorInstance | null>>;
    onEditorReady: (editorKey: string, editor: EditorInstance | null) => void;
    onUpdate: (id: string, updates: Partial<DocBlock>, art?: TiptapAenderungsArt) => void;
    onRemove: (id: string) => void;
    onFocus: (blockId: string) => void;
    onEditorFocus: (editor: EditorInstance | null) => void;
    /** Bereitet block.content fuer den Editor auf: geschuetzte Platzhalter ({{ZAHLUNGSZIEL}} …) → Chip, restliche Platzhalter → Klartext. */
    prepareContent: (text: string) => string;
    /** Serialisiert Editor-HTML zurueck fuer block.content: Chip → Platzhalter. */
    serializeContent: (html: string) => string;
    /** Klick auf einen Chip: oeffnet das passende Popover (Anker = Chip-Position). */
    onChipClick?: (art: ChipArt, anker: DOMRect) => void;
    /** Optional: oeffnet den AddTypeDialog mit dieser Karte als Anker (Insert direkt darunter). */
    onAddBelow?: (anchorId: string) => void;
    /** Standard false. Siehe TiptapEditorProps.verlaufsModus. */
    verlaufsModus?: boolean;
    /** Oeffnet „In Stammdaten speichern“ fuer diesen Textbaustein. */
    onInStammdatenSpeichern?: (id: string) => void;
    /** Nur im Bauabschnitt: holt den Textbaustein auf die oberste Ebene. */
    onAuswerfen?: () => void;
}

export function TextBlock({
    block,
    isLocked,
    isActive,
    editorRefs,
    onEditorReady,
    onUpdate,
    onRemove,
    onFocus,
    onEditorFocus,
    prepareContent,
    serializeContent,
    onChipClick,
    onAddBelow,
    verlaufsModus,
    onInStammdatenSpeichern,
    onAuswerfen,
}: TextBlockProps) {
    return (
        <div className="group/card">
        <div
            className={cn(
                "bg-white rounded-lg border shadow-sm motion-safe:transition-[border-color,box-shadow]",
                isActive
                    ? "border-rose-200 ring-2 ring-rose-500/30"
                    : "border-slate-200 hover:border-slate-300"
            )}
            onMouseDown={(e) => {
                // Auf mousedown statt click: der erste Klick in einen noch nicht
                // aktiven Textbaustein geht beim Fokussieren des Editors
                // verloren, das Popover braeuchte dann zwei Klicks.
                if (e.button !== 0) return;
                if (isLocked || !onChipClick) return;
                // Der Chip ist `contenteditable="false"`, weshalb ProseMirror den
                // Editor-Bereich als Ziel meldet — deshalb zusaetzlich ueber die
                // Klickposition suchen. `elementFromPoint` gibt es in jsdom nicht,
                // daher optional aufrufen (und erst nach den Wachen oben, damit
                // normales Tippen keinen Treffertest ausloest).
                const chip = (e.target as HTMLElement).closest?.(CHIP_SELEKTOR)
                    ?? document.elementFromPoint?.(e.clientX, e.clientY)?.closest(CHIP_SELEKTOR);
                const art = chip && chipArtVon(chip);
                if (!art) return;
                // Ohne das holt sich der Editor beim Loslassen den Fokus und das
                // frisch geoeffnete Eingabefeld im Popover verliert ihn sofort wieder.
                e.preventDefault();
                onChipClick(art, chip.getBoundingClientRect());
            }}
            onClick={() => onFocus(block.id)}
        >
            <div className="p-4">
                {/* Header */}
                <div className="flex items-center justify-between mb-2 min-h-8">
                    <div className="flex items-center gap-2">
                        <div className="p-1 bg-rose-50 rounded">
                            <FileText className="w-3.5 h-3.5 text-rose-400" />
                        </div>
                        <span className="text-[11px] font-semibold text-slate-400 uppercase tracking-wider">
                            Textbaustein
                        </span>
                    </div>
                    {!isLocked && (
                        <KartenAktionsLeiste aktiv={isActive} art="Textbaustein">
                            {onInStammdatenSpeichern && (
                                <KartenAktion symbol={BookmarkPlus} beschriftung="In Stammdaten speichern" onClick={() => onInStammdatenSpeichern(block.id)} />
                            )}
                            {onAuswerfen && (
                                <KartenAktion symbol={ArrowUpFromLine} beschriftung="Aus Bauabschnitt entfernen" onClick={onAuswerfen} />
                            )}
                            <KartenAktion symbol={Trash2} beschriftung="Textbaustein löschen" onClick={() => onRemove(block.id)} gefahr />
                        </KartenAktionsLeiste>
                    )}
                </div>

                {/* Editor */}
                <div className="ml-0.5 doc-pdf-metrics doc-pdf-metrics--voll" data-verlauf-feld="content">
                    <TiptapEditor
                        value={prepareContent(block.content || '')}
                        onChange={(val, art) => onUpdate(block.id, { content: serializeContent(val) }, art)}
                        readOnly={isLocked}
                        hideToolbar={true}
                        compactMode={true}
                        onFocus={() => {
                            onFocus(block.id);
                            onEditorFocus(editorRefs.current[block.id]);
                        }}
                        onEditorReady={(editor) => onEditorReady(block.id, editor)}
                        verlaufsModus={verlaufsModus}
                    />
                </div>
            </div>
        </div>
        {/* "+"-Button: fuegt direkt unter diesem Textbaustein ein neues Element ein. */}
        {!isLocked && onAddBelow && (
            <AddBelowButton onClick={() => onAddBelow(block.id)} />
        )}
        </div>
    );
}

/**
 * Schmale "+"-Pille unter einer Karte, oeffnet den AddTypeDialog.
 * Sichtbar bei Hover ueber die Karte (Wrapper mit group/card-Klasse) oder
 * wenn ein Kind den Fokus haelt.
 */
export function AddBelowButton({ onClick }: { onClick: () => void }) {
    return (
        <div className="flex justify-center -mt-1 mb-1 opacity-0 group-hover/card:opacity-100 focus-within:opacity-100 transition-opacity">
            <button
                type="button"
                onClick={(e) => { e.stopPropagation(); onClick(); }}
                title="Direkt darunter Leistung, Stundensatz oder Textbaustein einfügen"
                className="inline-flex items-center gap-1 px-2.5 py-1 rounded-full border border-dashed border-rose-300 bg-white text-rose-600 text-[11px] font-medium hover:bg-rose-50 hover:border-rose-500 transition-colors"
            >
                <Plus className="w-3 h-3" />
                Hier einfügen
            </button>
        </div>
    );
}
