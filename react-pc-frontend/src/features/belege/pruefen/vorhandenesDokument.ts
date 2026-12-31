import { istBezahlbar } from '../../../components/kasse/zahlungsartRegeln';
import type { Beleg, VorhandenesDokument } from '../../../types';
import { BELEGART_TEXT } from './platz';
import { papierUnveraendert, type PruefFormular } from './pruefFormular';
import type { SpeicherMeldung } from './speicherMeldung';

/** Texte für einen Beleg, dessen Papier es beim Lieferanten schon gibt (meist aus einer E-Mail). */

/** Nur dort lässt sich eine bezahlte Lieferantenrechnung wieder auf offen setzen. */
const WIEDER_OEFFNEN = 'Stimmt das nicht, nimm in Offene Posten unter „Eingangsrechnungen“ den Haken „Bezahlt“ heraus. Dafür dort „Bezahlte anzeigen“ anhaken.';

const GRUND: Record<NonNullable<VorhandenesDokument['offenWeil']>, string> = {
    BETRAG_WEICHT_AB: 'der Betrag abweicht',
    TEILS_PRIVAT: 'ein Teil des Belegs privat ist',
    WIEDER_GEOEFFNET: 'sie wieder auf offen gesetzt wurde',
};

/** Reiter „Eingangsrechnungen“; ohne Angabe ginge die Seite bei den Kundenrechnungen auf. */
export const OFFENE_POSTEN = { label: 'Zu Offene Posten', pfad: '/offeneposten?tab=eingang' };

function name({ dokumentTyp, dokumentNummer }: VorhandenesDokument): string | null {
    // `BELEG` und `SONSTIG` sagen nicht, was es ist: dann lieber neutral.
    const wort = dokumentTyp === 'RECHNUNG' ? 'Rechnung' : dokumentTyp === 'BELEG' ? undefined : BELEGART_TEXT[dokumentTyp];
    return wort ? [wort, dokumentNummer].filter(Boolean).join(' ') : null;
}

/** Satz über dem Knopf, wenn die vorhandene Rechnung bezahlt ist und das so bleibt; sonst `null`. */
export function schonBezahltSatz(beleg: Beleg, f: PruefFormular): string | null {
    const dokument = beleg.vorhandenesDokument;
    if (!dokument?.bezahlt || (f.weg !== 'OFFEN' && f.weg !== null) || !istBezahlbar(f.art) || !papierUnveraendert(beleg, f)) return null;
    const satz = `${name(dokument) ?? 'Die Rechnung'} ist schon als bezahlt eingetragen und bleibt es.`;
    return f.weg === 'OFFEN' ? `${satz} ${WIEDER_OEFFNEN}` : satz;
}

/** Meldung nach dem Speichern: was schon da war und wie es dort steht. `null` = niemand hat etwas gewählt. Ohne `ziel` gilt der Platz des Belegs. */
export function vorhandenMeldung(beleg: Pick<Beleg, 'vorhandenesDokument'>, gewaehltBezahlt: boolean | null): Pick<SpeicherMeldung, 'art' | 'text'> & Partial<SpeicherMeldung> {
    const dokument = beleg.vorhandenesDokument;
    const was = dokument ? name(dokument) : null;
    if (!dokument || !was) return { art: 'success', text: 'Beleg gespeichert. Das Papier war beim Lieferanten schon da, nichts wurde doppelt angelegt.' };
    const da = `Beleg gespeichert. ${was} war schon da`;
    if (dokument.bezahlt == null) return { art: 'success', text: `${da}, nichts wurde doppelt angelegt.` };
    if (dokument.bezahlt) {
        return gewaehltBezahlt !== false
            ? { art: 'success', text: `${da} und ist als bezahlt eingetragen.`, ziel: { label: 'Zu den Rechnungen', pfad: '/rechnungsuebersicht' } }
            : { art: 'warning', text: `${da} und bleibt als bezahlt eingetragen. ${WIEDER_OEFFNEN}`, ziel: OFFENE_POSTEN };
    }
    const grund = dokument.offenWeil ? GRUND[dokument.offenWeil] : undefined;
    const stand = grund ? `${da} und bleibt offen, weil ${grund}.` : `${da} und ist noch offen.`;
    return gewaehltBezahlt ? { art: 'warning', text: `${stand} Ist sie bezahlt, trag das in Offene Posten ein.`, ziel: OFFENE_POSTEN } : { art: 'success', text: stand, ziel: OFFENE_POSTEN };
}
