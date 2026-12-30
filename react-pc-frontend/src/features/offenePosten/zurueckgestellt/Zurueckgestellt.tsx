import { PackageSearch, PauseCircle } from 'lucide-react';
import { Link } from 'react-router-dom';
import { lieferungPfad } from '../../bestellungen/wareneingang/lieferungPfad';
import { ZurueckgestelltInfo } from '../../bestellungen/wareneingang/wareneingangInfos';
import { zurueckstellungVon, type Eingangsrechnung } from '../eingangsrechnung';
import { ZeilenSchild } from '../ZeilenSchild';

/** Schild neben der Rechnungsnummer, solange die Rechnung wegen der Ware wartet. */
export function ZurueckgestelltSchild() {
    return <ZeilenSchild ton="amber" icon={PauseCircle}>Zurückgestellt</ZeilenSchild>;
}

/** Unter der Rechnungsnummer: was mit der Ware ist und der Weg zur Lieferung. */
export function ZurueckgestelltGrund({ item }: { item: Eingangsrechnung }) {
    const grund = zurueckstellungVon(item);
    if (!grund) return null;
    return (
        <div className="mt-1 text-xs">
            <p className="text-slate-700">{grund.text}</p>
            <Link
                to={lieferungPfad(grund.lieferungId)}
                aria-label={`Lieferung ansehen (Rechnung ${item.dokumentNummer || item.id})`}
                className="mt-0.5 inline-flex items-center gap-1 rounded font-medium text-rose-700 underline underline-offset-2 transition-colors hover:text-rose-900 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500"
            >
                <PackageSearch aria-hidden className="h-3.5 w-3.5 shrink-0" />
                Lieferung ansehen
            </Link>
        </div>
    );
}

/** Zähler „N Rechnungen zurückgestellt“ über der Tabelle, mit Erklärung. Ohne Treffer unsichtbar. */
export function ZurueckgestelltHinweis({ anzahl }: { anzahl: number }) {
    if (anzahl === 0) return null;
    return (
        <div className="flex items-center gap-1.5 text-sm font-medium text-amber-800">
            <PauseCircle aria-hidden className="h-4 w-4 text-amber-600" />
            <span>{anzahl === 1 ? '1 Rechnung zurückgestellt' : `${anzahl} Rechnungen zurückgestellt`}</span>
            <ZurueckgestelltInfo />
        </div>
    );
}
