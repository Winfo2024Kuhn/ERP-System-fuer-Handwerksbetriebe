import type { DokumentenKette, GutschriftOption, KetteDokument } from '../ketteTypen';
import { belegTitel } from '../kettenLinieLogik';
import type { FuerKarte } from '../useKartenSperre';
import { bestaetigeGutschrift, entscheideFassung, lehneGutschriftAb, loeseFassung, type FassungsEntscheidung } from './vorschlaegeApi';
import { belegKurz } from './vorschlagTexte';

/** Vorschläge beantworten: neue Version einer AB und Gutschrift zu Rechnung. Alle liefern, ob es geklappt hat. */
export function useVorschlagsAktionen(fuerKarte: FuerKarte) {
    const fassungRueckgaengig = (kette: DokumentenKette, alt: KetteDokument) => fuerKarte(
        kette.id, () => loeseFassung(alt.id), `${belegKurz(alt)} gilt wieder für sich.`, 'Rückgängig hat nicht geklappt. Versuch es noch einmal.',
    );
    return {
        fassungRueckgaengig,
        fassungEntscheiden: (kette: DokumentenKette, neu: KetteDokument, alt: KetteDokument, entscheidung: FassungsEntscheidung) => fuerKarte(
            kette.id,
            () => entscheideFassung(neu.id, alt.id, entscheidung),
            entscheidung === 'NEUE_VERSION' ? `${belegKurz(neu)} ist die neue Version von ${belegKurz(alt)}.` : `${belegKurz(neu)} und ${belegKurz(alt)} gelten beide.`,
            'Die Antwort konnte nicht gespeichert werden. Versuch es noch einmal.',
            entscheidung === 'NEUE_VERSION' ? () => void fassungRueckgaengig(kette, alt) : undefined,
        ),
        gutschriftZuordnen: (kette: DokumentenKette, gutschrift: KetteDokument, option: GutschriftOption) => fuerKarte(
            kette.id, () => bestaetigeGutschrift(gutschrift.id, option), `${belegTitel(gutschrift)} zugeordnet.`, 'Die Gutschrift konnte nicht zugeordnet werden.',
        ),
        gutschriftAblehnen: (kette: DokumentenKette, gutschrift: KetteDokument, rechnung: KetteDokument) => fuerKarte(
            kette.id, () => lehneGutschriftAb(gutschrift.id, rechnung.id), `${belegTitel(gutschrift)} gehört nicht zu ${belegTitel(rechnung)}.`, 'Das konnte nicht gespeichert werden.',
        ),
    };
}
