import type { Beleg } from '../../../types';
import { PLATZ_TEXT } from './platz';
import { OFFENE_POSTEN, vorhandenMeldung } from './vorhandenesDokument';

/** Meldung nach dem Speichern: wo der Beleg jetzt steht, und ein Sprung dorthin. */
export interface SpeicherMeldung {
    art: 'success' | 'warning';
    text: string;
    ziel: { label: string; pfad: string } | null;
}

/** Adresse, unter der ein Beleg aufgeht: Bargeld in seinem Monat auf „Kasse“, alles andere auf „Belege“. */
export function belegAdresse({ id, seite, belegDatum }: Pick<Beleg, 'id' | 'seite' | 'belegDatum'>): string {
    if (seite !== 'KASSE') return `/belege?belegId=${id}`;
    return belegDatum ? `/kasse?monat=${belegDatum.slice(0, 7)}&belegId=${id}` : `/kasse?belegId=${id}`;
}

function zielZu(beleg: Beleg): SpeicherMeldung['ziel'] {
    switch (beleg.platz) {
        case 'KASSE':
        case 'KASSE_UND_RECHNUNGEN': return { label: 'In der Kasse ansehen', pfad: belegAdresse({ ...beleg, seite: 'KASSE' }) };
        case 'RECHNUNGEN': return { label: 'Zu den Rechnungen', pfad: '/rechnungsuebersicht' };
        case 'RECHNUNGEN_UND_OFFENE_POSTEN': return OFFENE_POSTEN;
        case 'KASSENBONS': return { label: 'Bei den Kassenbons ansehen', pfad: `/belege?reiter=kassenbons&belegId=${beleg.id}` };
        case 'BESTELLUNGEN': return { label: 'Zu den Bestellungen', pfad: '/bestellungen' };
        default: return null;
    }
}

export function speicherMeldung(beleg: Beleg, { geprueft, verlaesstKasse, bezahlt }: { geprueft: boolean; verlaesstKasse: boolean; bezahlt: boolean | null }): SpeicherMeldung {
    if (beleg.festgeschrieben) return { art: 'success', text: 'Konto und Notiz gespeichert.', ziel: null };
    if (verlaesstKasse) {
        return { art: 'success', text: 'Kommt nicht in die Kasse. Wartet jetzt unter Belege, Noch zu prüfen.', ziel: { label: 'Beleg öffnen', pfad: `/belege?belegId=${beleg.id}` } };
    }
    if (!geprueft) return { art: 'success', text: 'Beleg zwischengespeichert. Er wartet weiter auf die Prüfung.', ziel: null };
    if (beleg.uebernahme === 'SCHON_VORHANDEN') return { ziel: zielZu(beleg), ...vorhandenMeldung(beleg, bezahlt) };
    if (beleg.uebernahme === 'UNVERAENDERT') {
        return { art: 'warning', text: 'Beleg gespeichert. Die Rechnung ist schon genehmigt oder bezahlt. Betrag, Datum und Nummer bleiben dort, wie sie sind.', ziel: zielZu(beleg) };
    }
    return { art: 'success', text: beleg.platz ? `Beleg gespeichert. Steht jetzt in ${PLATZ_TEXT[beleg.platz]}.` : 'Beleg gespeichert.', ziel: zielZu(beleg) };
}
