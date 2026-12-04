import { FileText, FolderOpen, Package } from 'lucide-react';
import { htmlZuEinzeiler } from '../../lib/htmlSanitizer';
import type { DocBlock } from './types';

/**
 * Leicht angehobene Vorschau der gezogenen Karte (DragOverlay): nur Art und
 * Name bzw. erste Textzeile, damit beim Ziehen kein zweiter Editor entsteht.
 */
export function ZiehVorschau({ block }: { block: DocBlock }) {
    return (
        <div className="pointer-events-none flex items-center gap-2.5 rounded-lg border border-slate-200 bg-white px-3 py-2.5 shadow-lg ring-1 ring-rose-300">
            <Inhalt block={block} />
        </div>
    );
}

function Inhalt({ block }: { block: DocBlock }) {
    switch (block.type) {
        case 'SECTION_HEADER':
            return <Zeile symbol={<FolderOpen className="h-4 w-4 text-rose-600" aria-hidden="true" />} art="Bauabschnitt"
                text={`${block.sectionLabel || 'Ohne Bezeichnung'}${block.children?.length ? ` (${block.children.length} Pos.)` : ''}`} />;
        case 'TEXT':
            return <Zeile symbol={<FileText className="h-4 w-4 text-rose-500" aria-hidden="true" />} art="Textbaustein"
                text={htmlZuEinzeiler(block.content) || 'Leerer Text'} />;
        case 'SERVICE':
            return <Zeile symbol={<Package className="h-4 w-4 text-slate-500" aria-hidden="true" />} art="Leistung"
                text={block.title || 'Ohne Titel'} />;
        case 'CLOSURE':
            return <Zeile art="Abschluss" text="Zwischensumme und Schluss" />;
        default:
            return <Zeile art="Trennlinie" text="" />;
    }
}

function Zeile({ symbol, art, text }: { symbol?: React.ReactNode; art: string; text: string }) {
    return (
        <>
            {symbol}
            <div className="min-w-0">
                <div className="text-[10px] font-semibold uppercase tracking-wider text-slate-500">{art}</div>
                {text && <div className="max-w-md truncate text-sm font-medium text-slate-800">{text}</div>}
            </div>
        </>
    );
}
