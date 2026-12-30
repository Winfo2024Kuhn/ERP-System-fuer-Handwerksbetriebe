import { cn } from '../../../lib/utils';
import type { KetteDokument } from '../ketteTypen';
import { belegTitel } from '../kettenLinieLogik';

interface Props {
    dokument: KetteDokument;
    onOeffnen: (dokument: KetteDokument) => void;
    className?: string;
    /** Statt der Nummer, z. B. „Gutschrift“ zwischen Rechnungsnummern. Der Titel nennt beides. */
    text?: string;
}

/** Belegnummer als Link zum PDF, bei Platzmangel gekürzt. Ohne PDF nur Text. */
export function BelegLink({ dokument, onOeffnen, className, text }: Props) {
    const titel = belegTitel(dokument);
    const nummer = text || dokument.dokumentNummer || (dokument.pdfUrl ? 'Öffnen' : 'Ohne Nummer');
    if (!dokument.pdfUrl) return <span className={cn('min-w-0 truncate text-slate-600', className)} title={`${titel}\nKeine Vorschau vorhanden`} data-kuerzung-erlaubt="">{nummer}</span>;
    return (
        <button
            type="button"
            onClick={() => onOeffnen(dokument)}
            title={titel}
            aria-label={`${titel} öffnen`}
            data-kuerzung-erlaubt=""
            className={cn('min-w-0 cursor-pointer truncate rounded text-slate-700 underline decoration-slate-300 underline-offset-4 transition-colors hover:text-rose-700 hover:decoration-rose-400 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500', className)}
        >
            {nummer}
        </button>
    );
}
