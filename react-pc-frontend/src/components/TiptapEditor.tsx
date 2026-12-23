import React, { useEffect, useRef, useState } from 'react';
import { useEditor, EditorContent } from '@tiptap/react';
import type { Extensions } from '@tiptap/core';
import StarterKit from '@tiptap/starter-kit';
import TextAlign from '@tiptap/extension-text-align';
import Highlight from '@tiptap/extension-highlight';
import { TextStyle } from '@tiptap/extension-text-style';
import Color from '@tiptap/extension-color';
import Underline from '@tiptap/extension-underline';
import { GESCHUETZTE_CHIPS } from './document-editor/chip/geschuetzterChip';
import { aenderungsArtVon, setzeInhaltVonAussen, type TiptapAenderungsArt } from './tiptapVerlauf';
import { EmailButton, type EmailButtonAttribute } from '../features/email/emailButtonExtension';
import { EmailButtonDialog } from '../features/email/EmailButtonDialog';
import { ResizableImage } from './tiptap/resizableImageExtension';
import { TiptapFormatLeiste } from './tiptap/TiptapToolbar';
import { fuegeBildAusZwischenablageEin, legeBilderAb } from './tiptap/useBildEinfuegen';

interface TiptapEditorProps {
    value: string;
    /** `art` ist nur im Verlaufsmodus aussagekraeftig; im Standardmodus immer 'sonstiges'. */
    onChange: (value: string, art: TiptapAenderungsArt) => void;
    hideToolbar?: boolean;
    compactMode?: boolean; // Kompakt, wächst mit dem Inhalt (z. B. Positionen im Dokumenteditor)
    readOnly?: boolean;
    onFocus?: () => void;
    onEditorReady?: (editor: ReturnType<typeof useEditor>) => void;
    /**
     * Standard false. true = eigener Tiptap-Verlauf aus (StarterKit ohne
     * History), externe `value`-Aenderungen ohne Rueckmeldung ueber onChange,
     * Cursor springt an die geaenderte Stelle. Wird beim Erzeugen des Editors
     * ausgewertet (StarterKit-Konfiguration) - jede rufende Stelle setzt sie
     * konstant, ein Wechsel zur Laufzeit ist nicht vorgesehen.
     */
    verlaufsModus?: boolean;
    /**
     * Standard false. true = Toolbar bietet "Button" an (klickbarer Link-Button
     * fuer E-Mail-Vorlagen). Wie verlaufsModus nur beim Erzeugen ausgewertet.
     */
    emailButtons?: boolean;
    /**
     * Zusaetzliche Tiptap-Erweiterungen (z. B. Platzhalter-Chips im
     * Textbaustein-Dialog). Wie verlaufsModus nur beim Erzeugen ausgewertet –
     * die rufende Stelle uebergibt eine feste Liste.
     */
    zusatzErweiterungen?: Extensions;
}

/** Offener Button-Dialog: `pos` null = neu einfügen, sonst vorhandenen Button ändern. */
interface ButtonDialogZustand {
    pos: number | null;
    vorhanden: EmailButtonAttribute | null;
}

const KEINE_ZUSATZ_ERWEITERUNGEN: Extensions = [];

export const TiptapEditor: React.FC<TiptapEditorProps> = ({ value, onChange, hideToolbar = false, compactMode = false, readOnly = false, onFocus, onEditorReady, verlaufsModus = false, emailButtons = false, zusatzErweiterungen = KEINE_ZUSATZ_ERWEITERUNGEN }) => {
    /** Tracks the value the editor was initialized with so the first sync can be skipped
     *  (avoids an unnecessary setContent → getHTML round-trip that can normalize away
     *  inline styles such as color, text-align, etc.; font-size/-family are dropped on purpose)  */
    const editorInitValueRef = useRef(value);
    const editorReadyRef = useRef(false);
    const [buttonDialog, setButtonDialog] = useState<ButtonDialogZustand | null>(null);

    const editor = useEditor({
        extensions: [
            StarterKit.configure({
                heading: false,
                // Diese Formate bietet die Toolbar nirgends an - sie waren nur
                // ueber Markdown-Tippregeln erreichbar ("> ", "```", "`x`",
                // "---"). Die Beschreibungs-Safelist im Backend
                // (ArtikelService.BESCHREIBUNG_SAFELIST) und der PDF-Druck
                // kennen sie nicht: Der Nutzer haette seine Struktur beim
                // Speichern kommentarlos verloren. Was der Editor nicht
                // erzeugen kann, muss auch niemand still wegsanitisieren.
                blockquote: false,
                codeBlock: false,
                code: false,
                horizontalRule: false,
                // Verlaufsmodus: eigener Tiptap-Verlauf aus. Der Dokumentverlauf
                // (useDokumentVerlauf) uebernimmt Rueckgaengig/Wiederholen dann
                // feldübergreifend - zwei Verlaeufe uebereinander wuerden sich
                // gegenseitig ins Gehege kommen.
                ...(verlaufsModus ? { undoRedo: false } : {}),
            }),
            Underline,
            TextStyle,
            Color,
            Highlight.configure({ multicolor: true }),
            TextAlign.configure({
                types: ['paragraph', 'heading'],
            }),
            ResizableImage.configure({
                inline: true,
                allowBase64: true,
            }),
            ...GESCHUETZTE_CHIPS,
            ...(emailButtons
                ? [EmailButton.configure({
                    onBearbeiten: (vorhanden, pos) => setButtonDialog({ pos, vorhanden }),
                })]
                : []),
            ...zusatzErweiterungen,
        ],
        content: value,
        editable: !readOnly,
        onUpdate: ({ editor: ed, transaction, appendedTransactions }) => {
            // setEditable meldet beim Öffnen und Sperren ein Update ohne Textänderung.
            // Weitergereicht, schriebe es Tiptaps umformatiertes HTML zurück und ein
            // nur geöffneter Text gälte als geändert (und würde automatisch gespeichert).
            if (!transaction.docChanged && !appendedTransactions.some(t => t.docChanged)) return;
            onChange(ed.getHTML(), verlaufsModus ? aenderungsArtVon(transaction, appendedTransactions) : 'sonstiges');
        },
        editorProps: {
            attributes: {
                class: `tiptap-editor-content prose prose-sm max-w-none focus:outline-none ${compactMode ? 'min-h-[2.5rem]' : 'min-h-[200px]'} p-3`,
            },
            handleDrop: (view, event, _slice, moved) => legeBilderAb(view, event, moved),
            // Rueckgabetyp noetig: `editor` steht hier in seiner eigenen Definition.
            handlePaste: (_view, event): boolean => fuegeBildAusZwischenablageEin(event, editor),
        },
    });

    // Sync external value changes – skip the first fire to preserve rich-text
    // formatting that was already set via the useEditor({ content }) initialisation.
    useEffect(() => {
        if (!editor) return;

        if (!editorReadyRef.current) {
            editorReadyRef.current = true;
            // If the value changed between the useEditor() call and now, sync it.
            if (value !== editorInitValueRef.current && value !== editor.getHTML()) {
                setzeInhaltVonAussen(editor, value, verlaufsModus);
            }
            return;
        }

        if (value !== editor.getHTML()) {
            setzeInhaltVonAussen(editor, value, verlaufsModus);
        }
    }, [value, editor, verlaufsModus]);

    useEffect(() => {
        if (editor) {
            editor.setEditable(!readOnly);
        }
    }, [editor, readOnly]);

    // Notify parent when editor is ready
    useEffect(() => {
        if (editor && onEditorReady) {
            onEditorReady(editor);
        }
    }, [editor, onEditorReady]);

    const uebernehmeButton = (attribute: EmailButtonAttribute) => {
        if (!editor || !buttonDialog) return;
        if (buttonDialog.pos === null) {
            editor.chain().focus().insertContent({ type: 'emailButton', attrs: attribute }).run();
        } else {
            const pos = buttonDialog.pos;
            editor.chain().focus().command(({ tr }) => {
                // Der Button kann zwischen Öffnen und Übernehmen verschoben worden sein.
                if (tr.doc.nodeAt(pos)?.type.name !== 'emailButton') return false;
                tr.setNodeMarkup(pos, undefined, attribute);
                return true;
            }).run();
        }
        setButtonDialog(null);
    };

    if (!editor) {
        return <div className="min-h-[260px] border border-slate-200 rounded-lg p-3 bg-white animate-pulse" />;
    }

    return (
        <div className="space-y-2">
            {/* Toolbar - conditionally shown */}
            {!hideToolbar && !readOnly && (
                <TiptapFormatLeiste
                    editor={editor}
                    onEmailButton={emailButtons ? () => setButtonDialog({ pos: null, vorhanden: null }) : undefined}
                />
            )}

            {emailButtons && (
                <EmailButtonDialog
                    offen={buttonDialog !== null}
                    vorhanden={buttonDialog?.vorhanden ?? null}
                    onSchliessen={() => setButtonDialog(null)}
                    onUebernehmen={uebernehmeButton}
                />
            )}

            {/* Hint only when toolbar is visible */}
            {!hideToolbar && (
                <p className="text-xs text-slate-500">
                    Tipp: Bilder per Drag &amp; Drop oder Einfügen (Strg+V) hinzufügen. Klick auf ein Bild, um es zu bearbeiten.
                </p>
            )}

            {/* Editor */}
            <div
                className={`${compactMode ? '' : 'border border-slate-200 rounded-lg shadow-inner'} bg-white overflow-visible`}
                onDragOver={(e) => e.preventDefault()}
                onFocus={onFocus}
            >
                <EditorContent
                    editor={editor}
                    className={compactMode ? 'tiptap-compact' : ''}
                />
            </div>

            {/* Mit Toolbar steht der Tipp schon darueber – nicht doppelt zeigen. */}
            {!compactMode && hideToolbar && (
                <p className="text-xs text-slate-500">
                    Tipp: Bilder per Drag & Drop oder Einfügen (Strg+V) hinzufügen. Klick auf ein Bild, um es zu bearbeiten.
                </p>
            )}
        </div>
    );
};
