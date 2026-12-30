import { useId, useState } from 'react';
import { Button } from '../../../components/ui/button';
import { cn } from '../../../lib/utils';
import { beleggruppen, hauptBeleg, type BelegGruppe } from '../belegAngaben';
import { RechnungGefundenInfo } from '../bestellungenInfos';
import { rechnungZuGutschrift } from '../geltendeBelege';
import type { DokumentenKette, KetteDokument } from '../ketteTypen';
import { belegTitel } from '../kettenLinieLogik';
import type { NaechsterSchritt } from '../naechsterSchritt';
import { BelegEintrag } from './BelegEintrag';

/** Wie viele Belege je Art zuerst; der Rest steht hinter „Alle … anzeigen“. */
const BELEGE_ZUERST = 5;

interface GruppeProps {
    gruppe: BelegGruppe;
    kette: DokumentenKette;
    onOeffnen: (dokument: KetteDokument) => void;
    artikelOffenId?: number;
}

/** „Lieferscheine (3)“ mit allen Belegen dieser Art. */
function Gruppe({ gruppe: { titel, zeilen }, kette, onOeffnen, artikelOffenId }: GruppeProps) {
    const [alle, setAlle] = useState(false);
    const titelId = useId();
    const gemischt = kette.dokumente.some(d => !d.ausgeblendet);
    const rechnungZu = (dokument: KetteDokument) => {
        const rechnung = dokument.typ === 'GUTSCHRIFT' ? rechnungZuGutschrift(dokument, kette.dokumente, kette.verbindungen) : undefined;
        return rechnung && `zu ${belegTitel(rechnung)}`;
    };
    return (
        <div className="min-w-0">
            <p id={titelId} className="mb-3 text-sm font-semibold leading-6 text-slate-900">{titel} ({zeilen.length})</p>
            <ul aria-labelledby={titelId} className="space-y-4">
                {(alle ? zeilen : zeilen.slice(0, BELEGE_ZUERST)).map(({ dokument, alteVersion }) => (
                    <li key={dokument.id} data-beleg-id={dokument.id}>
                        <BelegEintrag dokument={dokument} onOeffnen={onOeffnen} alteVersion={alteVersion} abgelegt={gemischt && dokument.ausgeblendet === true}
                            gehoertZu={rechnungZu(dokument)} artikelOffen={dokument.id === artikelOffenId} />
                    </li>
                ))}
            </ul>
            {!alle && zeilen.length > BELEGE_ZUERST && (
                <Button size="sm" variant="outline" className="mt-4" onClick={() => setAlle(true)}>Alle {zeilen.length} {titel} anzeigen</Button>
            )}
        </div>
    );
}

interface Props {
    id: string;
    kette: DokumentenKette;
    schritt: NaechsterSchritt;
    onOeffnen: (dokument: KetteDokument) => void;
    /** In der Liste ist Platz für zwei Spalten. */
    zweispaltig?: boolean;
}

/** Der aufgeklappte Teil einer Bestellung, in Karte und Liste derselbe: gefundene Rechnung und alle Belege nach Art. */
export function BestellungsDetails({ id, kette, schritt, onOeffnen, zweispaltig = false }: Props) {
    const rechnung = schritt.art === 'rechnung-gefunden' ? kette.rechnungsVorschlag?.rechnung : undefined;
    const artikelOffenId = hauptBeleg(kette.dokumente)?.id;
    return (
        <div id={id} role="group" aria-label="Belege der Bestellung" className={cn('grid gap-x-12 gap-y-7', zweispaltig && 'lg:grid-cols-2')}>
            {rechnung && (
                <div role="group" aria-label="Gefundene Rechnung" className="min-w-0">
                    <div className="mb-3 flex items-center gap-1">
                        <p className="text-sm font-semibold leading-6 text-slate-900">Gefundene Rechnung</p>
                        <RechnungGefundenInfo />
                    </div>
                    <BelegEintrag dokument={rechnung} onOeffnen={onOeffnen}>
                        <p className={cn('mt-1 text-[13px] leading-5', schritt.pruefen ? 'text-amber-800' : 'text-emerald-700')}>{schritt.gruende}</p>
                    </BelegEintrag>
                </div>
            )}
            {beleggruppen(kette.dokumente).map(gruppe => <Gruppe key={gruppe.titel} gruppe={gruppe} kette={kette} onOeffnen={onOeffnen} artikelOffenId={artikelOffenId} />)}
        </div>
    );
}
