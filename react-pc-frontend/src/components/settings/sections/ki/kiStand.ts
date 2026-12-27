import { anbieterName } from '../../../../features/ki/kiEinstellungenApi';
import type { KiEinstellungen, KiFunktion } from '../../../../features/ki/kiEinstellungenApi';
import type { ThemenGruppe } from '../../../themen/themen';

export type KiGesamtStand = 'an' | 'teilweise' | 'aus' | 'ohneSchluessel';

/**
 * Aus, weil die Zustimmung für den jetzigen Anbieter fehlt: nie eingeschaltet, oder
 * eingeschaltet für einen anderen Anbieter. Keine Störung, sie wartet auf ihren Schalter.
 * `zugestimmt` zählt nur bei Funktionen mit Zustimmungspflicht.
 */
export function istNichtEingeschaltet(funktion: KiFunktion): boolean {
    return funktion.status === 'AUS' && funktion.brauchtZustimmung && !funktion.zugestimmt;
}

/** Funktionen, die laufen sollten, es aber nicht tun (Schlüssel fehlt, Anbieter kann es nicht). */
export function gestoerteFunktionen({ funktionen }: KiEinstellungen): KiFunktion[] {
    return funktionen.filter((f) => f.status === 'AUS' && !istNichtEingeschaltet(f));
}

/**
 * Waren vor der Änderung eingeschaltet und sind es jetzt nicht mehr: Die Zustimmung gilt
 * einem Anbieter, ein Wechsel hebt sie auf. Der Statuskasten bleibt dabei grün,
 * deshalb muss die Meldung nach der Änderung es sagen.
 */
export function neuEinzuschalten(vorher: KiEinstellungen, jetzt: KiEinstellungen): KiFunktion[] {
    const eingeschaltet = new Set(vorher.funktionen.filter((f) => f.brauchtZustimmung && f.zugestimmt).map((f) => f.funktion));
    return jetzt.funktionen.filter((f) => istNichtEingeschaltet(f) && eingeschaltet.has(f.funktion));
}

/**
 * Laufende Funktionen je Anbieter, an den ihre Daten wirklich gehen (Standard, eigene Wahl
 * oder Ersatz). Der gewählte Anbieter steht zuerst.
 */
export function laufendJeAnbieter(einstellungen: KiEinstellungen): { name: string; zahl: number }[] {
    const zahlen = new Map<string, number>([[einstellungen.anbieter, 0]]);
    for (const { status, anbieter } of einstellungen.funktionen) {
        if (status !== 'AUS' && anbieter) zahlen.set(anbieter, (zahlen.get(anbieter) ?? 0) + 1);
    }
    return [...zahlen].filter(([, zahl]) => zahl > 0).map(([typ, zahl]) => ({ name: anbieterName(einstellungen, typ), zahl }));
}

/** Fasst die Funktionsliste zu einem Gesamtstand für den Statuskasten zusammen. */
export function gesamtStand(einstellungen: KiEinstellungen): KiGesamtStand {
    if (!einstellungen.anbieterListe.some((a) => a.schluesselGesetzt)) return 'ohneSchluessel';
    const { funktionen } = einstellungen;
    if (funktionen.length > 0 && funktionen.every((f) => f.status === 'AUS')) return 'aus';
    return gestoerteFunktionen(einstellungen).length > 0 ? 'teilweise' : 'an';
}

/** Themen des Reiters „KI-Funktionen“ mit ihrem Stand. */
export function kiThemen(einstellungen: KiEinstellungen | null, spamfilter: { aktiv: boolean } | null): ThemenGruppe[] {
    return [{
        eintraege: [
            { id: 'anbieter', label: 'Anbieter', stand: einstellungen ? anbieterStand(einstellungen) : undefined },
            { id: 'funktionen', label: 'Funktionen', stand: einstellungen ? funktionenStand(einstellungen) : undefined },
            { id: 'webseite', label: 'Webseiten-Anfragen', stand: spamfilter ? (spamfilter.aktiv ? 'werden geprüft' : 'werden nicht geprüft') : undefined },
        ],
    }];
}

function anbieterStand(einstellungen: KiEinstellungen): string {
    const name = anbieterName(einstellungen, einstellungen.anbieter);
    const mitSchluessel = einstellungen.anbieterListe.find((a) => a.typ === einstellungen.anbieter)?.schluesselGesetzt;
    return mitSchluessel ? name : `${name}, kein Schlüssel`;
}

function funktionenStand({ funktionen }: KiEinstellungen): string | undefined {
    if (funktionen.length === 0) return undefined;
    const aus = funktionen.filter((f) => f.status === 'AUS').length;
    if (aus === 0) return 'alle laufen';
    return aus === funktionen.length ? 'alle aus' : `${aus} von ${funktionen.length} aus`;
}
