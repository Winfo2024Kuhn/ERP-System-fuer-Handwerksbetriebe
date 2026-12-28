import { Landmark } from 'lucide-react';
import { Link } from 'react-router-dom';
import { bankdatenPfad, bankWeg } from './bankWeg';
import type { Eingangsrechnung } from './eingangsrechnung';

/** Unter der Rechnungsnummer: was bei der Bankverbindung fehlt und der Link zu den Bankdaten des Lieferanten. */
export function BankWegHinweis({ item }: { item: Eingangsrechnung }) {
    const weg = bankWeg(item);
    if (!weg) return null;
    return (
        <div className="mt-1 text-xs">
            {weg.grund && <p className="text-slate-600">{weg.grund}</p>}
            <Link
                to={bankdatenPfad(item.lieferantId)}
                aria-label={`${weg.aktion} (${item.lieferantName})`}
                className="mt-0.5 inline-flex items-center gap-1 rounded font-medium text-rose-700 underline underline-offset-2 transition-colors hover:text-rose-900 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500"
            >
                <Landmark aria-hidden className="h-3.5 w-3.5 shrink-0" />
                {weg.aktion}
            </Link>
        </div>
    );
}
