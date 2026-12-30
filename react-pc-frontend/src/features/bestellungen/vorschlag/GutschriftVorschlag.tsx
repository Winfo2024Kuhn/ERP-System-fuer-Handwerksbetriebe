import { useId, useState } from 'react';
import { Button } from '../../../components/ui/button';
import { formatDatum } from '../../../lib/datum';
import { belegBetrag } from '../belegAngaben';
import { GutschriftZuordnenInfo } from '../bestellungenInfos';
import type { DokumentenKette, GutschriftOption, GutschriftVorschlag as Vorgabe, KetteDokument } from '../ketteTypen';
import { belegTitel } from '../kettenLinieLogik';
import { BelegLink } from '../teile/BelegLink';
import type { BestellungsAktionen } from '../umfeld';
import { GutschriftZiele } from './GutschriftZiele';
import { Passung, Vorschlag } from './Vorschlag';
import { belegKurz, gutschriftWeg } from './vorschlagTexte';

interface WahlProps {
    optionen: GutschriftOption[];
    gewaehltId: number | null;
    onWaehlen: (rechnungId: number) => void;
    onOeffnen: (dokument: KetteDokument) => void;
    gesperrt: boolean;
}

/** Mehrere Rechnungen passen. Keine ist vorgewählt, das Programm behauptet nichts. */
function RechnungsWahl({ optionen, gewaehltId, onWaehlen, onOeffnen, gesperrt }: WahlProps) {
    const name = useId();
    return (
        <fieldset disabled={gesperrt} className="mt-1 space-y-2">
            <legend className="mb-1">Zu welcher Rechnung gehört sie?</legend>
            {optionen.map(({ rechnung, sicher, gruende }) => (
                <div key={rechnung.id} className="flex items-start gap-2">
                    <input id={`${name}-${rechnung.id}`} type="radio" name={name} checked={rechnung.id === gewaehltId} onChange={() => onWaehlen(rechnung.id)}
                        className="mt-1 h-4 w-4 shrink-0 accent-rose-600" />
                    <div className="min-w-0 flex-1">
                        <div className="flex flex-wrap items-baseline justify-between gap-x-4">
                            <label htmlFor={`${name}-${rechnung.id}`} className="min-w-0 cursor-pointer break-words">
                                <span className="font-medium text-slate-900">{belegKurz(rechnung)}</span>
                                <span className="tabular-nums text-slate-600"> · {[formatDatum(rechnung.dokumentDatum), belegBetrag(rechnung)].filter(Boolean).join(' · ')}</span>
                            </label>
                            <span className="flex items-center gap-3 text-[13px]">
                                <Passung sicher={sicher} />
                                <BelegLink dokument={rechnung} onOeffnen={onOeffnen} text="Ansehen" />
                            </span>
                        </div>
                        {gruende.length > 0 && <p className="break-words text-[13px] leading-5 text-slate-600">{gruende.join(' · ')}</p>}
                    </div>
                </div>
            ))}
        </fieldset>
    );
}

interface Props {
    vorschlag: Vorgabe;
    gutschrift: KetteDokument;
    kette: DokumentenKette;
    aktionen: BestellungsAktionen;
    gesperrt: boolean;
}

/** Zu welcher Rechnung eine offene Gutschrift gehört und wo sie die Kosten senkt. */
export function GutschriftVorschlag({ vorschlag: { optionen }, gutschrift, kette, aktionen, gesperrt }: Props) {
    const [gewaehltId, setGewaehltId] = useState<number | null>(null);
    const einzige = optionen.length === 1 ? optionen[0] : undefined;
    const option = einzige ?? optionen.find(o => o.rechnung.id === gewaehltId);
    const weg = option && gutschriftWeg(option);
    const ohneWahl = option ? undefined : 'Wähl zuerst eine Rechnung.';
    const selbst = <Button size="sm" variant="outline" disabled={gesperrt} onClick={() => aktionen.projektZuordnen(kette, gutschrift.id)}>Selbst zuordnen</Button>;

    const rechnungZuerst = (rechnung: KetteDokument) => aktionen.projektZuordnen(
        // Die Rechnung kann in einer anderen Bestellung liegen, dann geht es nur um sie
        kette.dokumente.some(d => d.id === rechnung.id) ? kette : { ...kette, dokumente: [rechnung] }, rechnung.id,
    );

    const knoepfe = optionen.length === 0 ? (
        <>
            <Button size="sm" variant="outline" disabled={gesperrt} onClick={() => aktionen.rechnungZurGutschriftSuchen(kette, gutschrift)}>Rechnung suchen</Button>
            {selbst}
        </>
    ) : (
        <>
            {weg === 'rechnung-zuerst' && (
                <Button size="sm" variant="outline" className="max-w-full" disabled={gesperrt} onClick={() => rechnungZuerst(option!.rechnung)}>
                    <span className="truncate" title={belegKurz(option!.rechnung)} data-kuerzung-erlaubt="">{belegKurz(option!.rechnung)}</span> zuordnen
                </Button>
            )}
            {(!option || weg === 'zuordnen') && (
                <span title={ohneWahl}>
                    <Button size="sm" variant={einzige?.sicher ? 'default' : 'outline'} disabled={gesperrt || !option} onClick={() => aktionen.gutschriftZuordnen(kette, gutschrift, option!)}>Zuordnen</Button>
                </span>
            )}
            <span title={ohneWahl}>
                <Button size="sm" variant="outline" disabled={gesperrt || !option} onClick={() => aktionen.gutschriftAblehnen(kette, gutschrift, option!.rechnung)}>Gehört nicht dazu</Button>
            </span>
            {selbst}
        </>
    );

    return (
        <Vorschlag
            titel={belegTitel(gutschrift)}
            name={`${belegTitel(gutschrift)} zuordnen`}
            info={<GutschriftZuordnenInfo />}
            status={einzige && <Passung sicher={einzige.sicher} />}
            knoepfe={knoepfe}
        >
            {optionen.length === 0 && <p>Keine passende Rechnung gefunden. Such sie selbst oder ordne die Gutschrift gleich zu.</p>}
            {einzige && (
                <>
                    <p className="break-words">
                        {einzige.verbunden ? 'Gehört zu ' : 'Gehört vermutlich zu '}
                        <BelegLink dokument={einzige.rechnung} onOeffnen={aktionen.oeffnePdf} text={belegKurz(einzige.rechnung)} className="inline max-w-full whitespace-normal break-words text-left font-medium" />
                    </p>
                    {einzige.gruende.length > 0 && <p className="break-words text-[13px] leading-5 text-slate-600">{einzige.gruende.join(' · ')}</p>}
                </>
            )}
            {optionen.length > 1 && <RechnungsWahl optionen={optionen} gewaehltId={option?.rechnung.id ?? null} onWaehlen={setGewaehltId} onOeffnen={aktionen.oeffnePdf} gesperrt={gesperrt} />}
            {option && <GutschriftZiele option={option} />}
        </Vorschlag>
    );
}
