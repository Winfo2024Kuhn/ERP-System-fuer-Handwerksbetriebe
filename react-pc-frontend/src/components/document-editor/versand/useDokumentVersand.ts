import type { MutableRefObject } from 'react';
import { useDruckVersand } from './useDruckVersand';
import { useEmailVersand } from './useEmailVersand';
import { useExportVersand } from './useExportVersand';
import { useMailfenster } from './useMailfenster';
import { useVersandDatum, type VersandDatum } from './useVersandDatum';
import { useLeistungFrage, type LeistungFrageOptionen } from '../leistung/useLeistungFrage';
import type { VersandKontext } from './versandTypen';

export interface DokumentVersandOptionen extends Omit<VersandKontext, 'versandDatum' | 'leseDatum'> {
    datumRef: MutableRefObject<string>;
    setDatum: (iso: string) => void;
    isLocked: boolean;
    zahlungszielTage: number;
    /** Leistungsdatum und Text für die Rückfrage „Wann wurde die Arbeit ausgeführt?“. */
    leistung: Omit<LeistungFrageOptionen, 'dokumentTyp' | 'isLocked'>;
}

/**
 * Die drei Wege, auf denen ein Dokument das Haus verlässt: Drucken, PDF
 * herunterladen, per E-Mail senden. Der Editor bindet nur diesen Hook und
 * `VersandDialoge` ein.
 */
export function useDokumentVersand({ datumRef, setDatum, isLocked, zahlungszielTage, leistung, ...rest }: DokumentVersandOptionen) {
    const datum = useVersandDatum({ datumRef, setDatum, isLocked, istRechnung: rest.istRechnung, zahlungszielTage });
    const versandLeistung = useLeistungFrage({ ...leistung, dokumentTyp: rest.dokumentTyp, isLocked });
    // Beide Fragen stehen im selben Dialog und gelten gemeinsam. Reihenfolge beim
    // Übernehmen: erst das Datum oben, weil „Rechnungsdatum nehmen“ ihm folgt.
    const versandDatum: VersandDatum = {
        ...datum,
        fehler: datum.fehler ?? versandLeistung.fehler,
        beginne: entwurf => {
            const bisherigesDatum = datum.beginne(entwurf);
            return versandLeistung.beginne(entwurf, bisherigesDatum) || bisherigesDatum !== null;
        },
        uebernehmen: () => { datum.uebernehmen(); versandLeistung.uebernehmen(datumRef.current); },
    };
    const kontext: VersandKontext = { ...rest, versandDatum, leseDatum: () => datumRef.current };
    const druck = useDruckVersand(kontext);
    const pdfExport = useExportVersand(kontext);
    const mailfenster = useMailfenster(kontext);
    const email = useEmailVersand(kontext, mailfenster.vorbereiten);

    /** Ein Dokument wird gerade zum Herunterladen oder Mailen vorbereitet. */
    const laeuft = pdfExport.laedt || email.laedt;
    /** Sperrt Rückgängig/Wiederholen: auch ohne Fenster, solange das PDF entsteht. */
    const dialogOffen = laeuft || druck.offen || pdfExport.formatOffen || pdfExport.warnungOffen || email.formatOffen
        || email.annahmeOffen || email.gueltigkeitOffen || mailfenster.offen;

    return { laeuft, versandDatum, versandLeistung, druck, pdfExport, mailfenster, email, dialogOffen };
}

export type DokumentVersand = ReturnType<typeof useDokumentVersand>;
