import { useState } from 'react';
import { DatePicker } from '../../../components/ui/datepicker';
import { DecimalInput } from '../../../components/ui/decimal-input';
import { Input } from '../../../components/ui/input';
import { Button } from '../../../components/ui/button';
import { heuteIso } from '../../../lib/datum';
import type { Beleg, Sachkonto } from '../../../types';
import { KontoWahl } from '../../belege/KontoWahl';
import { KostenzielFeld } from '../../belege/KostenzielFeld';
import { kostenzielFelder, type Kostenziel } from '../../belege/kostenziel';
import { bargeldLuecke } from '../bargeld';
import { useKassenstand } from '../useKassenstand';
import { BargeldHinweis } from './BargeldHinweis';
import { betragAus, betragFehlt } from './betrag';
import { bonFehlt, KEIN_BON } from './bon';
import { BonFeld } from './BonFeld';
import { BuchungsDialog } from './BuchungsDialog';
import { FormFeld } from './FormFeld';
import { MwstWahl } from './MwstWahl';
import { useBuchung } from './useBuchung';

interface Props {
    sachkonten: Sachkonto[];
    onClose: () => void;
    onGebucht: (beleg: Beleg) => void;
    onZuBelegen: () => void;
}

/** „Geld ausgegeben“: Betrag, wofür, wo, wann, Bon. Reicht das Bargeld nicht, steht der Ausweg gleich daneben. */
export function AusgabeDialog({ sachkonten, onClose, onGebucht, onZuBelegen }: Props) {
    const { stand, neuLaden } = useKassenstand();
    const [text, setText] = useState('');
    const [sachkontoId, setSachkontoId] = useState<number | null>(null);
    const [kosten, setKosten] = useState<Kostenziel | null>(null);
    const [wo, setWo] = useState('');
    const [datum, setDatum] = useState(heuteIso());
    const [bon, setBon] = useState(KEIN_BON);
    const [mwst, setMwst] = useState(19);
    const { speichert, konflikt, vergissKonflikt, buche } = useBuchung(onGebucht);

    const betrag = betragAus(text);
    const danach = stand && betrag !== null ? stand.saldo - betrag : null;
    const luecke = konflikt ? bargeldLuecke({ jetzt: Infinity, danach: konflikt.projizierterSaldo, mindestbestand: konflikt.mindestbestand })
        : stand && danach !== null ? bargeldLuecke({ jetzt: stand.saldo, danach, mindestbestand: stand.mindestbestand }) : null;
    const grund = betragFehlt(text)
        ?? (luecke && !konflikt ? 'Erst muss genug Bargeld in der Kasse sein.' : null)
        ?? (sachkontoId === null ? 'Wähl aus, wofür das Geld war.' : null)
        ?? (wo.trim() ? null : 'Schreib dazu, wo du gekauft hast.')
        ?? (datum ? null : 'Das Datum fehlt noch.')
        ?? bonFehlt(bon);

    const speichern = () => buche({
        art: 'GELD_AUSGEGEBEN', belegDatum: datum, betragBrutto: betrag!, mwstSatz: bon.kein ? null : mwst, gegenpartei: wo.trim(),
        beschreibung: sachkonten.find((k) => k.id === sachkontoId)?.bezeichnung ?? null, sachkontoId,
        keinBelegVorhanden: bon.kein, grundOhneBeleg: bon.kein ? bon.grund.trim() : null, ...kostenzielFelder(kosten),
    }, 'Ausgabe gespeichert.', bon.datei);

    return (
        <BuchungsDialog titel="Geld ausgegeben" danach={danach} grund={grund} speichert={speichert} onClose={onClose} onSpeichern={speichern}
            ungespeichert={Boolean(text || sachkontoId || kosten || wo || bon.datei || bon.grund)}
            hinweis={luecke && <BargeldHinweis luecke={luecke} onAufgefuellt={() => { vergissKonflikt(); neuLaden(); }} />}>
            <p className="flex flex-wrap items-center gap-x-1 rounded-lg bg-slate-100 px-3 py-2 text-sm text-slate-700">
                Mit EC-Karte oder Überweisung bezahlt? Das gehört nicht in die Kasse.
                <Button type="button" variant="ghost" size="sm" className="-mx-2 text-rose-700 underline max-sm:min-h-11" onClick={onZuBelegen}>Zu den Belegen</Button>
            </p>
            <FormFeld titel="Betrag">
                <DecimalInput aria-label="Betrag" value={text} onChange={setText} autoFocus placeholder="0,00" className="h-12 text-lg font-semibold tabular-nums" />
            </FormFeld>
            <FormFeld titel="Wofür war das?">
                <KontoWahl sachkonten={sachkonten.filter((k) => k.kontoTyp !== 'ERTRAG')} wert={sachkontoId} onChange={setSachkontoId} />
            </FormFeld>
            <KostenzielFeld wert={kosten} onChange={setKosten} />
            <div className="grid gap-5 sm:grid-cols-2">
                <FormFeld titel="Wo gekauft?">
                    <Input aria-label="Wo gekauft?" value={wo} maxLength={120} onChange={(e) => setWo(e.target.value)} placeholder="z. B. Baumarkt Beispiel" />
                </FormFeld>
                <FormFeld titel="Wann?"><DatePicker aria-label="Wann?" value={datum} onChange={setDatum} max={heuteIso()} /></FormFeld>
            </div>
            <BonFeld bon={bon} onChange={setBon} gesperrt={speichert} />
            {bon.datei && <MwstWahl titel="Mehrwertsteuer auf dem Bon" wert={mwst} onChange={setMwst} />}
        </BuchungsDialog>
    );
}
