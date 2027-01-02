import { Node, mergeAttributes } from '@tiptap/core';
import { Plugin, PluginKey } from '@tiptap/pm/state';
import type { Node as ProseMirrorNode } from '@tiptap/pm/model';
import { CHIP_SORTEN, chipVariante, type ChipSorte } from './chipPlatzhalter';

/**
 * Geschützter Inline-Chip für einen Platzhalter in Textbausteinen (Zahlungsziel,
 * Leistungsdatum, Skonto). Erzeugt wird sein HTML in `chipPlatzhalter.ts`.
 *
 * Atom-Node: Der Cursor kann nicht hinein, der Inhalt ist nicht editierbar. Ein
 * ProseMirror-Plugin verwirft zusätzlich jede Transaktion, die die Anzahl der
 * Chips verringern würde — der Chip ist damit auch nicht löschbar (Backspace,
 * Entf, Selektion überschreiben, Ausschneiden). Programmatische Ersetzungen des
 * gesamten Inhalts (setContent mit Chip) bleiben möglich, weil dabei die
 * Chip-Anzahl nicht sinkt.
 *
 * Bearbeitet wird der Wert über Klick auf den Chip (Popover im DocumentEditor)
 * oder in der Summenzeile — nie über den Text selbst.
 */
function geschuetzterChip(sorte: ChipSorte) {
    const { attribut, nodeName } = sorte;
    return Node.create({
        name: nodeName,
        group: 'inline',
        inline: true,
        atom: true,
        selectable: false,
        draggable: false,

        addAttributes() {
            return {
                display: {
                    default: '',
                    parseHTML: (element: HTMLElement) => element.textContent || '',
                    // Der Text wird in renderHTML als Node-Inhalt ausgegeben,
                    // nicht als Attribut — daher hier kein Attribut rendern.
                    renderHTML: () => ({}),
                },
                // Welcher Platzhalter dahintersteht; renderHTML schreibt ihn als
                // Attributwert, damit die Serialisierung ihn zurückgewinnt.
                variante: {
                    default: chipVariante(sorte, null),
                    parseHTML: (element: HTMLElement) => chipVariante(sorte, element.getAttribute(attribut)),
                    renderHTML: () => ({}),
                },
            };
        },

        parseHTML() {
            return [{ tag: `span[${attribut}]` }];
        },

        renderHTML({ node, HTMLAttributes }) {
            // Styling kommt aus index.css, damit getHTML() exakt dem Markup aus
            // chipPlatzhalter.ts entspricht und der Abgleich im TiptapEditor
            // nicht hin- und herspringt.
            return ['span', mergeAttributes(HTMLAttributes, { [attribut]: node.attrs.variante }), node.attrs.display];
        },

        addProseMirrorPlugins() {
            const zaehle = (doc: ProseMirrorNode): number => {
                let anzahl = 0;
                doc.descendants(node => { if (node.type.name === nodeName) anzahl++; });
                return anzahl;
            };
            return [
                new Plugin({
                    key: new PluginKey(`${nodeName}Schutz`),
                    filterTransaction: (transaction, state) =>
                        !transaction.docChanged || zaehle(transaction.doc) >= zaehle(state.doc),
                }),
            ];
        },
    });
}

/** Alle geschützten Chips als Tiptap-Erweiterungen. */
export const GESCHUETZTE_CHIPS = CHIP_SORTEN.map(geschuetzterChip);
