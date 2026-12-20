import type { ListenSeite } from '../../../hooks/useNachladeListe';
import { apiAnfrage, apiJson } from '../../../lib/apiFehler';
import { formatDatum } from '../../../lib/datum';
import { formatEur } from '../../../lib/dezimalZahl';
import { holeSeite } from '../../../lib/holeSeite';

/**
 * Artikelnummern eines Lieferanten, die in seinen Belegen stehen, aber bei keinem
 * eigenen Artikel hinterlegt sind. Ihre Preise übernimmt das Programm erst nach
 * dem Zuordnen.
 */

/** Artikel, zu dem die Nummer vermutlich gehört (z. B. gleiche Bezeichnung). */
export interface ArtikelVorschlag {
    artikelId: number;
    artikelName: string;
    bisherigeArtikelnummer: string | null;
    aktuellerPreis: number | null;
    verrechnungseinheit: string | null;
}

export interface OffeneArtikelnummer {
    externeArtikelnummer: string;
    bezeichnung: string;
    einzelpreis: number;
    preiseinheit: string | null;
    mengeneinheit: string | null;
    belegnummer: string | null;
    /** ISO-Datum des neuesten Belegs. */
    belegDatum: string | null;
    dokumentId: number;
    anzahlBelege: number;
    vorschlag: ArtikelVorschlag | null;
}

export interface ZuordnenErgebnis {
    /** Nur `true`, wenn die Nummer jetzt am Artikel hängt; sonst erklärt `hinweis`, warum nicht. */
    zugeordnet: boolean;
    preisUebernommen: boolean;
    neuerPreis: number | null;
    hinweis: string | null;
}

export const SEITEN_GROESSE = 25;

const basis = (lieferantId: number) => `/api/lieferanten/${encodeURIComponent(lieferantId)}/offene-artikelnummern`;

export function offeneArtikelnummernAdresse(lieferantId: number, seite: number): string {
    return `${basis(lieferantId)}?seite=${seite}&groesse=${SEITEN_GROESSE}`;
}

export function ladeOffeneArtikelnummern(lieferantId: number, seite: number, signal?: AbortSignal): Promise<ListenSeite<OffeneArtikelnummer>> {
    return holeSeite<OffeneArtikelnummer>(
        offeneArtikelnummernAdresse(lieferantId, seite),
        'Neue Artikelnummern konnten nicht geladen werden.',
        signal,
    );
}

const alsJson = (body: unknown): RequestInit => ({
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
});

export function ordneArtikelnummerZu(lieferantId: number, externeArtikelnummer: string, artikelId: number): Promise<ZuordnenErgebnis> {
    return apiJson<ZuordnenErgebnis>(
        `${basis(lieferantId)}/zuordnen`,
        alsJson({ externeArtikelnummer, artikelId }),
        'Artikelnummer konnte nicht zugeordnet werden.',
    );
}

export async function ignoriereArtikelnummer(lieferantId: number, externeArtikelnummer: string): Promise<void> {
    await apiAnfrage(
        `${basis(lieferantId)}/ignorieren`,
        alsJson({ externeArtikelnummer }),
        'Artikelnummer konnte nicht ausgeblendet werden.',
    );
}

/** „12,34 € je 100 kg“; ohne Preiseinheit mit der Mengeneinheit, ohne beides nur der Betrag. */
export function preisText(eintrag: OffeneArtikelnummer): string {
    const einheit = eintrag.preiseinheit?.trim() || eintrag.mengeneinheit?.trim();
    const betrag = formatEur(eintrag.einzelpreis);
    return einheit ? `${betrag} je ${einheit}` : betrag;
}

/** „RE-2026-100 vom 03.11.2026 · in 3 Belegen“. */
export function belegText(eintrag: OffeneArtikelnummer): string {
    const nummer = eintrag.belegnummer?.trim() || 'Beleg ohne Nummer';
    const datum = eintrag.belegDatum ? ` vom ${formatDatum(eintrag.belegDatum)}` : '';
    const weitere = eintrag.anzahlBelege > 1 ? ` · in ${eintrag.anzahlBelege} Belegen` : '';
    return `${nummer}${datum}${weitere}`;
}

export function vorschlagText(vorschlag: ArtikelVorschlag): string {
    const bisher = vorschlag.bisherigeArtikelnummer?.trim();
    return `Passt zu: ${vorschlag.artikelName}${bisher ? ` (bisher Nr. ${bisher})` : ''}`;
}

/**
 * Meldung nach dem Zuordnen: neuer Preis als Erfolg, ein Hinweis des Servers als Warnung.
 * Hat der Server nicht zugeordnet (z. B. Einheit passt nicht), nur sein Hinweis als Warnung.
 */
export function zuordnenMeldung(ergebnis: ZuordnenErgebnis): { art: 'success' | 'warning'; text: string } {
    if (!ergebnis.zugeordnet) {
        return { art: 'warning', text: ergebnis.hinweis?.trim() || 'Nicht zugeordnet. Bitte einen passenden Artikel wählen.' };
    }
    if (ergebnis.preisUebernommen && ergebnis.neuerPreis !== null) {
        return { art: 'success', text: `Zugeordnet. Neuer Preis: ${formatEur(ergebnis.neuerPreis)}.` };
    }
    const hinweis = ergebnis.hinweis?.trim();
    return hinweis ? { art: 'warning', text: `Zugeordnet. ${hinweis}` } : { art: 'success', text: 'Zugeordnet.' };
}
