import { HintergrundInfo } from '../../components/ui/info-button';
import { Kennzahl } from '../../components/vorgangKopf/Kennzahl';
import type { NachkalkulationStand } from './useNachkalkulation';

const ERGEBNIS_INFO = (
    <HintergrundInfo
        titel="Ergebnis"
        hintergrund="Vom Nettopreis werden die gebuchten Stunden mal Stundensatz und das Material abgezogen. Zum Material zählen von Hand eingetragene Kosten, Ware aus dem eigenen Lager und zugeordnete Lieferantenrechnungen. Bestellte Ware zählt erst mit der Rechnung. Hat der Kunde Skonto oder einen Nachlass abgezogen, geht das ebenfalls ab."
        wirkung="Die Zahl zeigt, ob sich der Auftrag mit deinem Stundensatz gerechnet hat. Dieselbe Rechnung steckt auch in der Kundenakte und in der Erfolgsanalyse unter „Top 10 Kunden“. Steuern sind nicht abgezogen."
    />
);

const PLATZHALTER = (
    <>
        <span className="my-0.5 block h-5 w-24 rounded bg-slate-100 motion-safe:animate-pulse" aria-hidden />
        <span className="sr-only">wird geladen</span>
    </>
);

/** Was statt eines Betrags dasteht; `undefined` = der Betrag ist da. */
function ersatzFuer(wert: number | null | undefined, laedt: boolean) {
    if (wert === undefined) return laedt ? PLATZHALTER : '–';
    if (wert === null) return <span className="whitespace-nowrap text-sm font-normal text-slate-500">nicht sichtbar</span>;
    return undefined;
}

/** Arbeitskosten, Material, Skonto & Nachlässe (falls vorhanden) und Ergebnis im Projektkopf. Zeigt nur an, gerechnet wird auf dem Server. */
export function NachkalkulationKennzahlen({ stand: { daten, laedt } }: { stand: NachkalkulationStand }) {
    const ergebnis = daten?.ergebnis;
    return (
        <>
            <Kennzahl titel="Arbeitskosten" betrag={daten?.arbeitskosten} ersatz={ersatzFuer(daten?.arbeitskosten, laedt)} />
            <Kennzahl titel="Material" betrag={daten?.material} ersatz={ersatzFuer(daten?.material, laedt)} />
            {!!daten?.kundenabzuege && <Kennzahl titel="Skonto & Nachlässe" betrag={daten.kundenabzuege} />}
            <Kennzahl
                titel="Ergebnis"
                betrag={ergebnis}
                ersatz={ersatzFuer(ergebnis, laedt)}
                info={ERGEBNIS_INFO}
                wertKlasse={ergebnis == null ? undefined : ergebnis >= 0 ? 'text-green-600' : 'text-red-600'}
            />
        </>
    );
}
