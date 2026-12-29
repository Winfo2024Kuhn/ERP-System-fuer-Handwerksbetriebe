import { istAlt, passtZurSuche, type Kette } from '../../src/features/bestellungen/bestellungenListe';
import { listenSeite } from './api';

/** Locker typisiert: Specs schreiben die Dokumentart oft als einfachen String. */
type SpecKette = { lieferantId?: number | null; lieferantName: string | null; dokumente: unknown[]; abschluesse?: string[] };

export interface UebersichtDaten<T extends SpecKette> {
    offeneAnfragen: T[];
    laufendeBestellungen: T[];
    abgeschlossen: T[];
}

/** Unter 2 Zeichen gilt wie auf dem Server als keine Suche. */
function nachSuche<T extends SpecKette>(liste: T[], url: URL): T[] {
    const roh = (url.searchParams.get('suche') ?? '').trim();
    return liste.filter(k => passtZurSuche(k as unknown as Kette, roh.length >= 2 ? roh : ''));
}

/**
 * Nachbau von `GET /api/bestellungen-uebersicht?anzahl=&suche=` für die Specs:
 * filtert jede Gruppe, kürzt auf `anzahl` (Standard 25) und zählt in `gesamt`, wie viele es
 * vor dem Kürzen waren. Angebote und laufende Bestellungen kürzt er wie der
 * Server je Alter getrennt: bis zu `anzahl` aktuelle und bis zu `anzahl` alte.
 * Die Ketten müssen schon „neueste zuerst“ sortiert übergeben werden.
 */
export function bestellungenAntwort<T extends SpecKette>(daten: UebersichtDaten<T>, url: URL, heute: Date) {
    const anzahl = Math.min(1000, Math.max(1, Number(url.searchParams.get('anzahl') ?? 25) || 25));
    const alt = (k: T) => istAlt(k as unknown as Kette, heute);
    /** Je Alter getrennt kürzen, Reihenfolge (neueste zuerst) bleibt. */
    const jeAlterKuerzen = (liste: T[]) => {
        let aktuell = 0;
        let aelter = 0;
        return liste.filter(k => (alt(k) ? ++aelter : ++aktuell) <= anzahl);
    };
    const offen = nachSuche(daten.offeneAnfragen, url);
    const laufend = nachSuche(daten.laufendeBestellungen, url);
    const abgeschlossen = nachSuche(daten.abgeschlossen, url);
    return {
        offeneAnfragen: jeAlterKuerzen(offen),
        laufendeBestellungen: jeAlterKuerzen(laufend),
        abgeschlossen: abgeschlossen.slice(0, anzahl),
        gesamt: {
            offeneAnfragen: offen.length,
            offeneAnfragenAktuell: offen.filter(k => !alt(k)).length,
            laufendeBestellungen: laufend.length,
            laufendeBestellungenAktuell: laufend.filter(k => !alt(k)).length,
            abgeschlossen: abgeschlossen.length,
        },
    };
}

/**
 * Nachbau von `GET /api/bestellungen-uebersicht/vergangene`: Suche, Zeitraum (neuestes Datum
 * der Kette, inklusive), Lieferant und Abschluss grenzen gemeinsam ein, dann eine Seite.
 */
export function vergangeneAntwort<T extends SpecKette>(ketten: T[], url: URL) {
    const { searchParams: p } = url;
    const neuestes = (k: T) => (k.dokumente as { dokumentDatum: string | null; eingangsDatum?: string | null }[])
        .map(d => d.dokumentDatum ?? d.eingangsDatum ?? '').sort().at(-1) ?? '';
    const treffer = nachSuche(ketten, url)
        .filter(k => !p.get('von') || neuestes(k) >= p.get('von')!)
        .filter(k => !p.get('bis') || neuestes(k) <= p.get('bis')!)
        .filter(k => !p.get('lieferantId') || k.lieferantId === Number(p.get('lieferantId')))
        .filter(k => !p.get('abschluss') || k.abschluesse?.includes(p.get('abschluss')!));
    return listenSeite(treffer, url);
}
