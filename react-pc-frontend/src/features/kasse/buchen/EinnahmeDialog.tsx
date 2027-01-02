import { useId, useState } from 'react';
import { DatePicker } from '../../../components/ui/datepicker';
import { DecimalInput } from '../../../components/ui/decimal-input';
import { Input } from '../../../components/ui/input';
import { useToast } from '../../../components/ui/toast';
import { useGeladeneDaten } from '../../../hooks/useGeladeneDaten';
import { heuteIso } from '../../../lib/datum';
import { formatEur } from '../../../lib/dezimalZahl';
import type { Beleg, Sachkonto } from '../../../types';
import { KontoWahl } from '../../belege/KontoWahl';
import { werteZahlung } from '../../offenePosten/ausgang/kundenzahlung';
import { ZahlungsBetrag, type ZahlungsTexte } from '../../offenePosten/ausgang/ZahlungsBetrag';
import { ladeOffeneRechnungen } from '../kasseApi';
import { useKassenstand } from '../useKassenstand';
import { betragAus, betragFehlt } from './betrag';
import { BuchungsDialog } from './BuchungsDialog';
import { FormFeld } from './FormFeld';
import { MwstWahl } from './MwstWahl';
import { RechnungsWahl } from './RechnungsWahl';
import { forderungAus, rechnungName } from './rechnungZahlung';
import { useBuchung } from './useBuchung';

const TEXTE: ZahlungsTexte = {
    soll: 'So viel bekommst du bar',
    anderer: 'Anderer Betrag',
    feld: 'Wie viel hast du bekommen?',
    restOffen: 'War das nur eine Anzahlung, muss die Rechnung offen bleiben. Dann speichere hier nicht.',
};
/** Der berechnete Betrag gilt, nichts ist erlassen. */
const WIE_BERECHNET = { eigenerBetrag: null as string | null, restErlassen: false };

interface Props {
    sachkonten: Sachkonto[];
    onClose: () => void;
    onGebucht: (beleg: Beleg) => void;
}

/** „Geld eingenommen“: erst welche Rechnung (oder ohne), dann nur noch das, was dazu fehlt. */
export function EinnahmeDialog({ sachkonten, onClose, onGebucht }: Props) {
    const betragId = useId();
    const toast = useToast();
    const { stand: kasse } = useKassenstand();
    const { daten: rechnungen, laedt } = useGeladeneDaten('offene-rechnungen', ladeOffeneRechnungen, toast.error);
    const standardKonto = sachkonten.find((k) => k.nummer === '8400')?.id ?? null;
    const [wahl, setWahl] = useState<string | null>(null);
    const [zahlung, setZahlung] = useState(WIE_BERECHNET);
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
    const forderung = rechnung && forderungAus(rechnung);
    const stand = forderung && werteZahlung(forderung, { bezahltAm: datum, ...zahlung });
    const betrag = stand ? stand.gezahlt : betragAus(text);
    const sachkontoId = konto === undefined ? standardKonto : konto;
    const danach = kasse && betrag !== null ? kasse.saldo + betrag : null;

    const waehle = (neu: string) => { setWahl(neu); setZahlung(WIE_BERECHNET); };
    // Ob das Skonto gilt, hängt am Tag: Die Zusage von vorhin gilt nicht weiter.
    const setzeDatum = (tag: string) => { setDatum(tag); setZahlung((alt) => ({ ...alt, restErlassen: false })); };

    const rechnungFehlt = () => {
        if (!stand || stand.erwartung.offen === null) return 'An dieser Rechnung fehlt der Betrag.';
        if (stand.restOffen) return `Es fehlen ${formatEur(stand.fehlt)}. Setz den Haken oder lass die Rechnung offen.`;
        return stand.betragFehler;
    };
    const grund = wahl === null ? 'Wähl zuerst eine Rechnung oder „Ohne Rechnung“.'
        : (rechnung ? rechnungFehlt() : betragFehlt(text))
        ?? (rechnung || wofuer.trim() ? null : 'Schreib dazu, wofür das Geld war.')
        ?? (wer.trim() ? null : 'Schreib dazu, von wem das Geld ist.')
        ?? (sachkontoId === null ? 'Wähl das Konto für die Einnahme.' : null)
        ?? (datum ? null : 'Das Datum fehlt noch.');

    const speichern = () => buche({
        art: 'GELD_EINGENOMMEN', belegDatum: datum, betragBrutto: betrag!, mwstSatz: mwst, gegenpartei: wer.trim(),
        beschreibung: rechnung ? wofuer.trim() || `Rechnung ${rechnungName(rechnung)} bar bezahlt` : wofuer.trim(), sachkontoId, ausgangsrechnungId: rechnung?.id ?? null, restErlassen: Boolean(stand?.fehlt) && zahlung.restErlassen, keinBelegVorhanden: false,
    }, rechnung ? `${rechnungName(rechnung)} ist bezahlt, ${formatEur(betrag!)} bar bekommen. Quittung liegt an der Buchung.` : 'Einnahme gespeichert. Quittung liegt an der Buchung.');

    return (
        <BuchungsDialog titel="Geld eingenommen" danach={danach} grund={grund} speichert={speichert} ungespeichert={Boolean(wahl || text || wofuer || werText)} onClose={onClose} onSpeichern={speichern}>
            <RechnungsWahl rechnungen={rechnungen ?? []} laedt={laedt} wahl={wahl} onWahl={waehle} />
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
                        <FormFeld titel="Wann?"><DatePicker aria-label="Wann?" value={datum} onChange={setzeDatum} max={heuteIso()} /></FormFeld>
                    </div>
                    {forderung && stand && stand.erwartung.offen !== null && (
                        <div className="space-y-3">
                            <ZahlungsBetrag id={betragId} forderung={forderung} bezahltAm={datum} {...zahlung} stand={stand} texte={TEXTE}
                                onBetrag={(eigenerBetrag) => setZahlung({ eigenerBetrag, restErlassen: false })} onErlassen={(restErlassen) => setZahlung((alt) => ({ ...alt, restErlassen }))} />
                        </div>
                    )}
                    <MwstWahl titel="Mehrwertsteuer" wert={mwst} onChange={setMwst} />
                    {(!rechnung || standardKonto === null) && (
                        <FormFeld titel="Konto für die Buchhaltung"><KontoWahl beschriftung="Konto für die Buchhaltung" sachkonten={sachkonten.filter((k) => k.kontoTyp === 'ERTRAG')} wert={sachkontoId} onChange={setKonto} /></FormFeld>
                    )}
                </>
            )}
        </BuchungsDialog>
    );
}
