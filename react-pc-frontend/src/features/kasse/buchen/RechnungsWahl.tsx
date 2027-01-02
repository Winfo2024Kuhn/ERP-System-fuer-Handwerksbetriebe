import { useState } from 'react';
import { AuswahlKarten } from '../../../components/ui/auswahl-karten';
import { Input } from '../../../components/ui/input';
import { formatDatum } from '../../../lib/datum';
import { formatEur } from '../../../lib/dezimalZahl';
import type { OffeneAusgangsrechnung } from '../kasseTypen';
import { FormFeld } from './FormFeld';
import { offenVon, rechnungName } from './rechnungZahlung';

/** Wert der Karte „Ohne Rechnung“. */
const OHNE = 'OHNE';
/** Ab so vielen offenen Rechnungen hilft ein Suchfeld. */
const SUCHE_AB = 6;
const FRAGE = 'Welche Rechnung hat der Kunde bezahlt?';

interface Props {
    rechnungen: OffeneAusgangsrechnung[];
    laedt: boolean;
    /** Id der Rechnung als Text oder „Ohne Rechnung“; `null`, solange nichts gewählt ist. */
    wahl: string | null;
    onWahl: (wahl: string) => void;
}

/** Offene Rechnungen als Karten mit dem offenen Betrag, dazu „Ohne Rechnung“. */
export function RechnungsWahl({ rechnungen, laedt, wahl, onWahl }: Props) {
    const [suche, setSuche] = useState('');
    const begriff = suche.trim().toLocaleLowerCase('de-DE');
    const passt = (r: OffeneAusgangsrechnung) => `${rechnungName(r)} ${r.kundeName ?? ''} ${formatEur(offenVon(r) ?? 0)}`.toLocaleLowerCase('de-DE').includes(begriff);
    const gezeigt = rechnungen.filter((r) => String(r.id) === wahl || !begriff || passt(r));

    return (
        <FormFeld titel={FRAGE}>
            {laedt ? <div role="status" aria-label="Rechnungen werden geladen" className="h-24 rounded-lg bg-slate-100 motion-safe:animate-pulse" /> : (
                <div className="space-y-2">
                    {rechnungen.length >= SUCHE_AB && <Input aria-label="Rechnung suchen" value={suche} onChange={(e) => setSuche(e.target.value)} placeholder="Kunde, Nummer oder Betrag suchen" />}
                    <div className="max-h-64 overflow-y-auto p-0.5">
                        <AuswahlKarten untereinander beschriftung={FRAGE} wert={wahl} onChange={onWahl} optionen={[
                            ...gezeigt.map((r) => {
                                const offen = offenVon(r);
                                return { wert: String(r.id), titel: rechnungName(r), text: [r.kundeName, `vom ${formatDatum(r.datum)}`].filter(Boolean).join(', '), zusatz: offen === null ? undefined : formatEur(offen) };
                            }),
                            { wert: OHNE, titel: 'Ohne Rechnung', text: 'z. B. Schrott verkauft' },
                        ]} />
                    </div>
                </div>
            )}
        </FormFeld>
    );
}
