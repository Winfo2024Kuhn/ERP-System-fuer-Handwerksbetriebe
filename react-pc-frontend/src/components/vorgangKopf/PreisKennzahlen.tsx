import type { ReactNode } from 'react';
import { Kennzahl } from './Kennzahl';

interface PreisKennzahlenProps {
    brutto?: number | null;
    /** Vom Server gerechnet; hier wird nie selbst ein Steuersatz angenommen. */
    netto?: number | null;
    /** Optionaler Info-Knopf an der ersten Kennzahl. */
    info?: ReactNode;
}

/** Auftragssumme im Kopf von Projekt und Anfrage: Brutto und Netto; ohne Umsatzsteuer und ohne Preis nur „Preis“. */
export function PreisKennzahlen({ brutto, netto, info }: PreisKennzahlenProps) {
    const ohnePreis = !brutto && !netto;
    if (ohnePreis || (brutto && netto != null && Math.round(brutto * 100) === Math.round(netto * 100))) {
        return <Kennzahl titel="Preis" betrag={brutto} info={info} />;
    }
    return (
        <>
            <Kennzahl titel="Brutto" betrag={brutto} info={info} />
            {netto != null && <Kennzahl titel="Netto" betrag={netto} />}
        </>
    );
}
