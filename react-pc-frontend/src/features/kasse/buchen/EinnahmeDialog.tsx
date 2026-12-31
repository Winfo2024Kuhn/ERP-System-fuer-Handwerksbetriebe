import { useState } from 'react';
import { AuswahlKarten } from '../../../components/ui/auswahl-karten';
import { DatePicker } from '../../../components/ui/datepicker';
import { DecimalInput } from '../../../components/ui/decimal-input';
import { Input } from '../../../components/ui/input';
import { useToast } from '../../../components/ui/toast';
import { useGeladeneDaten } from '../../../hooks/useGeladeneDaten';
import { formatDatum, heuteIso } from '../../../lib/datum';
import { formatEur } from '../../../lib/dezimalZahl';
import type { Beleg, Sachkonto } from '../../../types';
import { KontoWahl } from '../../belege/KontoWahl';
import { ladeOffeneRechnungen } from '../kasseApi';
import type { OffeneAusgangsrechnung } from '../kasseTypen';
import { useKassenstand } from '../useKassenstand';
import { betragAus, betragFehlt } from './betrag';
import { BuchungsDialog } from './BuchungsDialog';
import { FormFeld } from './FormFeld';
import { MwstWahl } from './MwstWahl';
import { useBuchung } from './useBuchung';

const OHNE = 'OHNE';
/** Ab so vielen offenen Rechnungen hilft ein Suchfeld. */
const SUCHE_AB = 6;
const name = (r: OffeneAusgangsrechnung) => r.dokumentNummer || `Rechnung ${r.id}`;

interface Props {
    sachkonten: Sachkonto[];
    onClose: () => void;
    onGebucht: (beleg: Beleg) => void;
}

/** „Geld eingenommen“: erst welche Rechnung (oder ohne), dann nur noch das, was dazu fehlt. */
export function EinnahmeDialog({ sachkonten, onClose, onGebucht }: Props) {
    const toast = useToast();
    const { stand } = useKassenstand();
    const { daten: rechnungen, laedt } = useGeladeneDaten('offene-rechnungen', ladeOffeneRechnungen, toast.error);
    const standardKonto = sachkonten.find((k) => k.nummer === '8400')?.id ?? null;
    const [wahl, setWahl] = useState<string | null>(null);
    const [suche, setSuche] = useState('');
    const [text, setText] = useState('');
    const [wofuer, setWofuer] = useState('');
    const [werText, setWer] = useState<string | null>(null);
    const [konto, setKonto] = useState<number | null | undefined>(undefined);
    const [datum, setDatum] = useState(heuteIso());
    const [mwst, setMwst] = useState(19);
    const { speichert, buche } = useBuchung(onGebucht);

    const rechnung = rechnungen?.find((r) => String(r.id) === wahl) ?? null;
    // Bis jemand etwas einträgt, steht der Kunde der gewählten Rechnung da.
    const wer = werText ?? rechnung?.kundeName?.slice(0, 120) ?? '';
    const betrag = rechnung ? rechnung.bruttoBetrag : betragAus(text);
    const sachkontoId = konto === undefined ? standardKonto : konto;
    const danach = stand && betrag !== null ? stand.saldo + betrag : null;
    const begriff = suche.trim().toLocaleLowerCase('de-DE');
    const gezeigt = (rechnungen ?? []).filter((r) => String(r.id) === wahl || !begriff || `${name(r)} ${r.kundeName ?? ''} ${formatEur(r.bruttoBetrag ?? 0)}`.toLocaleLowerCase('de-DE').includes(begriff));

    const grund = wahl === null ? 'Wähl zuerst eine Rechnung oder „Ohne Rechnung“.'
        : (rechnung ? (rechnung.bruttoBetrag === null ? 'An dieser Rechnung fehlt der Betrag.' : null) : betragFehlt(text))
        ?? (rechnung || wofuer.trim() ? null : 'Schreib dazu, wofür das Geld war.')
        ?? (wer.trim() ? null : 'Schreib dazu, von wem das Geld ist.')
        ?? (sachkontoId === null ? 'Wähl das Konto für die Einnahme.' : null)
        ?? (datum ? null : 'Das Datum fehlt noch.');

    const speichern = () => buche({
        art: 'GELD_EINGENOMMEN', belegDatum: datum, betragBrutto: betrag!, mwstSatz: mwst, gegenpartei: wer.trim(),
        beschreibung: rechnung ? wofuer.trim() || `Rechnung ${name(rechnung)} bar bezahlt` : wofuer.trim(), sachkontoId, ausgangsrechnungId: rechnung?.id ?? null, keinBelegVorhanden: false,
    }, rechnung ? `${name(rechnung)} ist bezahlt. Quittung liegt an der Buchung.` : 'Einnahme gespeichert. Quittung liegt an der Buchung.');

    return (
        <BuchungsDialog titel="Geld eingenommen" danach={danach} grund={grund} speichert={speichert} ungespeichert={Boolean(wahl || text || wofuer || werText)} onClose={onClose} onSpeichern={speichern}>
            <FormFeld titel="Welche Rechnung hat der Kunde bezahlt?">
                {laedt ? <div role="status" aria-label="Rechnungen werden geladen" className="h-24 rounded-lg bg-slate-100 motion-safe:animate-pulse" /> : (
                    <div className="space-y-2">
                        {(rechnungen?.length ?? 0) >= SUCHE_AB && <Input aria-label="Rechnung suchen" value={suche} onChange={(e) => setSuche(e.target.value)} placeholder="Kunde, Nummer oder Betrag suchen" />}
                        <div className="max-h-64 overflow-y-auto p-0.5">
                            <AuswahlKarten untereinander beschriftung="Welche Rechnung hat der Kunde bezahlt?" wert={wahl} onChange={setWahl} optionen={[
                                ...gezeigt.map((r) => ({ wert: String(r.id), titel: name(r), text: [r.kundeName, `vom ${formatDatum(r.datum)}`].filter(Boolean).join(', '), zusatz: r.bruttoBetrag === null ? undefined : formatEur(r.bruttoBetrag) })),
                                { wert: OHNE, titel: 'Ohne Rechnung', text: 'z. B. Schrott verkauft' },
                            ]} />
                        </div>
                    </div>
                )}
            </FormFeld>
            {wahl !== null && (
                <>
                    {!rechnung && (
                        <>
                            <FormFeld titel="Wie viel hast du bekommen?">
                                <DecimalInput aria-label="Wie viel hast du bekommen?" value={text} onChange={setText} placeholder="0,00" className="h-12 text-lg font-semibold tabular-nums" />
                            </FormFeld>
                            <FormFeld titel="Wofür?"><Input aria-label="Wofür?" value={wofuer} maxLength={200} onChange={(e) => setWofuer(e.target.value)} placeholder="z. B. Schrott verkauft" /></FormFeld>
                        </>
                    )}
                    <div className="grid gap-5 sm:grid-cols-2">
                        <FormFeld titel="Von wem?"><Input aria-label="Von wem?" value={wer} maxLength={120} onChange={(e) => setWer(e.target.value)} placeholder="Name oder Firma" /></FormFeld>
                        <FormFeld titel="Wann?"><DatePicker aria-label="Wann?" value={datum} onChange={setDatum} /></FormFeld>
                    </div>
                    <MwstWahl titel="Mehrwertsteuer" wert={mwst} onChange={setMwst} />
                    {(!rechnung || standardKonto === null) && (
                        <FormFeld titel="Konto für die Buchhaltung"><KontoWahl beschriftung="Konto für die Buchhaltung" sachkonten={sachkonten.filter((k) => k.kontoTyp === 'ERTRAG')} wert={sachkontoId} onChange={setKonto} /></FormFeld>
                    )}
                </>
            )}
        </BuchungsDialog>
    );
}
