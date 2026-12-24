import { anbieterName } from '../../../../features/ki/kiEinstellungenApi';
import type { KiEinstellungen } from '../../../../features/ki/kiEinstellungenApi';
import type { ThemenGruppe } from '../../../themen/themen';

export type KiGesamtStand = 'an' | 'teilweise' | 'aus' | 'ohneSchluessel';

/** Fasst die Funktionsliste zu einem Gesamtstand für den Statuskasten zusammen. */
export function gesamtStand(einstellungen: KiEinstellungen): KiGesamtStand {
    if (!einstellungen.anbieterListe.some((a) => a.schluesselGesetzt)) return 'ohneSchluessel';
    const { funktionen } = einstellungen;
    const aus = funktionen.filter((f) => f.status === 'AUS').length;
    if (funktionen.length > 0 && aus === funktionen.length) return 'aus';
    return aus > 0 ? 'teilweise' : 'an';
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
