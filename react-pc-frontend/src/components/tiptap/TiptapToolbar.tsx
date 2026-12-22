import React from 'react';
import type { Editor } from '@tiptap/react';
import {
    AlignCenter,
    AlignJustify,
    AlignLeft,
    AlignRight,
    Bold,
    Highlighter,
    Image as ImageIcon,
    Italic,
    List,
    ListOrdered,
    MousePointerClick,
    Redo,
    Type,
    Underline as UnderlineIcon,
    Undo,
    X,
} from 'lucide-react';
import { Button } from '../ui/button';
import { useBildEinfuegen } from './useBildEinfuegen';

const ToolbarButton: React.FC<{
    onClick: () => void;
    active?: boolean;
    disabled?: boolean;
    children: React.ReactNode;
    title?: string;
}> = ({ onClick, active, disabled, children, title }) => (
    <Button
        variant="ghost"
        size="sm"
        className={`text-rose-700 hover:bg-rose-100 ${active ? 'bg-rose-100' : ''}`}
        onClick={onClick}
        disabled={disabled}
        title={title}
    >
        {children}
    </Button>
);

const Trenner: React.FC = () => <span className="w-px h-6 bg-rose-200 mx-1" />;

const FarbWahl: React.FC<{
    icon: React.ReactNode;
    beschriftung: string;
    startfarbe: string;
    onFarbe: (farbe: string) => void;
}> = ({ icon, beschriftung, startfarbe, onFarbe }) => (
    <label
        className="inline-flex items-center gap-2 text-sm text-rose-700 cursor-pointer px-2 py-1 rounded hover:bg-rose-100"
        onMouseDown={(e) => e.preventDefault()} // Verhindert Fokus-Verlust vom Editor
    >
        {icon}
        {beschriftung}
        <input
            type="color"
            className="w-8 h-6 border border-rose-200 rounded cursor-pointer"
            defaultValue={startfarbe}
            onMouseDown={(e) => e.stopPropagation()}
            onChange={(e) => onFarbe(e.target.value)}
        />
    </label>
);

interface TiptapFormatLeisteProps {
    editor: Editor;
    /** Gesetzt = Knopf „Button“ (klickbarer Link-Button fuer E-Mail-Vorlagen) anbieten. */
    onEmailButton?: () => void;
}

/**
 * Die Formatierungsleiste selbst, fest eingebaut im TiptapEditor. Prueft
 * bewusst nicht auf `isDestroyed`: Beim ersten Rendern haengt der eigene Editor
 * noch nicht im DOM, und Tiptap meldet dann ebenfalls true.
 */
export const TiptapFormatLeiste: React.FC<TiptapFormatLeisteProps> = ({ editor, onEmailButton }) => {
    const { dateiFeldRef, oeffneDateiauswahl, beiDateiauswahl } = useBildEinfuegen(editor);

    // Ein Editor im Verlaufsmodus (verlaufsModus=true, StarterKit ohne History)
    // hat gar kein undo-Kommando - editor.can().undo() wuerde dann eine TypeError
    // werfen. Ohne diese Pruefung stuerzt die globale Leiste des Dokumenteditors
    // ab, sobald ein Verlaufsmodus-Editor den Fokus haelt.
    const hatEigenenVerlauf = typeof editor.commands.undo === 'function';

    return (
        <div className="flex flex-wrap gap-1 items-center bg-rose-50 border border-rose-100 rounded-lg px-3 py-2">
            {/* Undo/Redo - nur, wenn der Editor ueberhaupt einen eigenen Verlauf hat */}
            {hatEigenenVerlauf && (
                <>
                    <ToolbarButton
                        onClick={() => editor.chain().focus().undo().run()}
                        disabled={!editor.can().undo()}
                        title="Rückgängig (Ctrl+Z)"
                    >
                        <Undo className="w-4 h-4" />
                    </ToolbarButton>
                    <ToolbarButton
                        onClick={() => editor.chain().focus().redo().run()}
                        disabled={!editor.can().redo()}
                        title="Wiederholen (Ctrl+Y)"
                    >
                        <Redo className="w-4 h-4" />
                    </ToolbarButton>

                    <Trenner />
                </>
            )}

            {/* Text formatting */}
            <ToolbarButton
                onClick={() => editor.chain().focus().toggleBold().run()}
                active={editor.isActive('bold')}
                title="Fett (Ctrl+B)"
            >
                <Bold className="w-4 h-4" /> Fett
            </ToolbarButton>
            <ToolbarButton
                onClick={() => editor.chain().focus().toggleItalic().run()}
                active={editor.isActive('italic')}
                title="Kursiv (Ctrl+I)"
            >
                <Italic className="w-4 h-4" /> Kursiv
            </ToolbarButton>
            <ToolbarButton
                onClick={() => editor.chain().focus().toggleUnderline().run()}
                active={editor.isActive('underline')}
                title="Unterstrichen (Ctrl+U)"
            >
                <UnderlineIcon className="w-4 h-4" /> Unterstrichen
            </ToolbarButton>

            <Trenner />

            {/* Lists */}
            <ToolbarButton
                onClick={() => editor.chain().focus().toggleBulletList().run()}
                active={editor.isActive('bulletList')}
                title="Aufzählung"
            >
                <List className="w-4 h-4" /> Liste
            </ToolbarButton>
            <ToolbarButton
                onClick={() => editor.chain().focus().toggleOrderedList().run()}
                active={editor.isActive('orderedList')}
                title="Nummerierte Liste"
            >
                <ListOrdered className="w-4 h-4" /> Nummeriert
            </ToolbarButton>

            <Trenner />

            {/* Alignment */}
            <ToolbarButton
                onClick={() => editor.chain().focus().setTextAlign('left').run()}
                active={editor.isActive({ textAlign: 'left' })}
                title="Linksbündig"
            >
                <AlignLeft className="w-4 h-4" />
            </ToolbarButton>
            <ToolbarButton
                onClick={() => editor.chain().focus().setTextAlign('center').run()}
                active={editor.isActive({ textAlign: 'center' })}
                title="Zentriert"
            >
                <AlignCenter className="w-4 h-4" />
            </ToolbarButton>
            <ToolbarButton
                onClick={() => editor.chain().focus().setTextAlign('right').run()}
                active={editor.isActive({ textAlign: 'right' })}
                title="Rechtsbündig"
            >
                <AlignRight className="w-4 h-4" />
            </ToolbarButton>
            <ToolbarButton
                onClick={() => editor.chain().focus().setTextAlign('justify').run()}
                active={editor.isActive({ textAlign: 'justify' })}
                title="Blocksatz"
            >
                <AlignJustify className="w-4 h-4" />
            </ToolbarButton>

            <Trenner />

            {/* Colors - ohne focus(), damit die Selektion beim Farbwaehlen bestehen bleibt */}
            <FarbWahl
                icon={<Type className="w-4 h-4" />}
                beschriftung="Textfarbe"
                startfarbe="#be123c"
                onFarbe={(farbe) => editor.chain().setColor(farbe).run()}
            />
            <FarbWahl
                icon={<Highlighter className="w-4 h-4" />}
                beschriftung="Hintergrund"
                startfarbe="#fee2e2"
                onFarbe={(farbe) => editor.chain().toggleHighlight({ color: farbe }).run()}
            />

            <Trenner />

            {/* Image */}
            <ToolbarButton onClick={oeffneDateiauswahl} title="Bild einfügen">
                <ImageIcon className="w-4 h-4" /> Bild
            </ToolbarButton>
            <input
                ref={dateiFeldRef}
                type="file"
                accept="image/*"
                className="hidden"
                onChange={beiDateiauswahl}
                multiple
            />
            {onEmailButton && (
                <ToolbarButton
                    onClick={onEmailButton}
                    title="Button mit Link einfügen, z. B. zur Google-Bewertung"
                >
                    <MousePointerClick className="w-4 h-4" /> Button
                </ToolbarButton>
            )}

            <Trenner />

            {/* Clear formatting */}
            <ToolbarButton
                onClick={() => editor.chain().focus().unsetAllMarks().clearNodes().run()}
                title="Formatierung entfernen"
            >
                <X className="w-4 h-4" /> Reset
            </ToolbarButton>
        </div>
    );
};

/**
 * Eigenstaendige Leiste fuer den zuletzt fokussierten Editor (Dokumenteditor).
 * Ohne Editor zeigt sie einen Hinweis statt der Knoepfe.
 */
export const TiptapToolbar: React.FC<{ editor: Editor | null }> = ({ editor }) => {
    // Die Leiste bekommt den zuletzt fokussierten Editor von aussen. Wird dessen
    // Block geloescht oder zugeklappt, baut Tiptap den Editor ab, die Referenz
    // bleibt aber stehen - editor.commands wirft dann "Cannot read properties
    // of null (reading 'commands')". Ein abgebauter Editor zaehlt wie keiner.
    // (Hier reicht isDestroyed: Diese Leiste sieht nur Editoren, die schon
    // im DOM haengen; vor dem Einhaengen meldet Tiptap ebenfalls true.)
    if (!editor || editor.isDestroyed) {
        return (
            <div className="flex flex-wrap gap-1 items-center bg-slate-100 border border-slate-200 rounded-lg px-3 py-2">
                <span className="text-slate-400 text-sm">Klick auf einen Textblock, um ihn zu bearbeiten …</span>
            </div>
        );
    }

    return <TiptapFormatLeiste editor={editor} />;
};
