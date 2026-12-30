/** Wann die Ware kommt oder kam. Karte und Liste zeigen dasselbe, nur anders angeordnet. */
import { formatDatum, isoDatum, parseIsoDatum, plusTage } from '../../lib/datum';
import { alleFassungen, fassungen, nachbarIds } from './geltendeBelege';
import type { DokumentenKette, KetteDokument } from './ketteTypen';

export interface Lieferstand {
    /** `erwartet`: Der Termin war Montag, gemeint sein kann die ganze Woche. */
    art: 'kommt' | 'erwartet' | 'ueberfaellig' | 'geliefert' | 'reklamation' | 'unbekannt';
    /** Klein darüber: „Kommt voraussichtlich“ */
    vorspann: string;
    /** Groß: „Do, 15.10.2026“ */
    wert: string;
    /** „in 5 Tagen“, „weiterer Termin 22.10.2026“, „5 Tage überfällig“, „3 Lieferscheine“ */
    zusatz: string | null;
    /** „ein Teil kam am 30.09.2026“, wenn noch etwas aussteht. */
    dazu: string | null;
    /** „Reklamation offen“, sonst „1 Lieferung fehlt seit 05.10.2026“, wenn vorne ein anderer Termin steht. */
    fehlt: string | null;
}

const WOCHENTAGE = ['So', 'Mo', 'Di', 'Mi', 'Do', 'Fr', 'Sa'];
const mitWochentag = (iso: string) => `${WOCHENTAGE[parseIsoDatum(iso)!.getDay()]}, ${formatDatum(iso)}`;

/** Kalendertage zwischen zwei ISO-Daten. Gerundet, weil ein Tag bei der Zeitumstellung 23 oder 25 Stunden hat. */
const tageBis = (von: string, bis: string) => Math.round((parseIsoDatum(bis)!.getTime() - parseIsoDatum(von)!.getTime()) / 86_400_000);

function baldText(tage: number): string {
    if (tage === 0) return 'heute';
    return tage === 1 ? 'morgen' : `in ${tage} Tagen`;
}

/** Kalenderwochen speichert der Server als Montag. Ein Montag heißt deshalb: irgendwann bis Freitag. */
const istMontag = (termin: string) => parseIsoDatum(termin)!.getDay() === 1;

function istVorbei(termin: string, stichtag: string): boolean {
    return stichtag >= (istMontag(termin) ? plusTage(termin, 5)! : plusTage(termin, 1)!);
}

const letztesBelegdatum = (belege: readonly KetteDokument[]) => belege.map(d => d.dokumentDatum?.slice(0, 10) ?? '').sort().at(-1) ?? '';

interface Ausstehend {
    termin: string;
    /** Nichts in der Kette könnte heimlich doch die Lieferung zu dieser AB sein. */
    sicher: boolean;
}

/** Geltende ABs mit Termin, zu denen noch nichts geliefert ist. Verbindungen an jeder Fassung zählen für die geltende mit. */
function ausstehende({ dokumente, verbindungen }: Pick<DokumentenKette, 'dokumente' | 'verbindungen'>): Ausstehend[] {
    const { geltend, abgelegt } = fassungen(dokumente, 'AUFTRAGSBESTAETIGUNG');
    const lieferscheine = dokumente.filter(d => d.typ === 'LIEFERSCHEIN');
    const rechnungen = dokumente.filter(d => d.typ === 'RECHNUNG');
    /** Id jeder Fassung → Id der AB, für die sie steht. */
    const abVon = new Map([...geltend, ...abgelegt].flatMap(f => alleFassungen(f).map(d => [d.id, f.beleg.id] as const)));
    const geltendIds = new Set(geltend.map(f => f.beleg.id));
    const absAn = (id: number) => new Set([...nachbarIds(id, verbindungen)].flatMap(n => abVon.get(n) ?? []));

    const absJeLieferschein = new Map(lieferscheine.map(ls => {
        const direkt = absAn(ls.id);
        if (direkt.size > 0) return [ls.id, direkt];
        // Nur über dieselbe Rechnung verbunden: zählt, wenn dort genau eine geltende AB hängt
        const nachbarn = nachbarIds(ls.id, verbindungen);
        const ueberRechnung = new Set(rechnungen.filter(re => nachbarn.has(re.id)).flatMap(re => [...absAn(re.id)].filter(ab => geltendIds.has(ab))));
        return [ls.id, ueberRechnung.size === 1 ? ueberRechnung : direkt];
    }));
    /** Eine Rechnung gehört zu den ABs, an denen sie oder ihr Lieferschein hängt. */
    const absJeRechnung = rechnungen.map(re => new Set([
        ...absAn(re.id), ...[...nachbarIds(re.id, verbindungen)].flatMap(n => [...(absJeLieferschein.get(n) ?? [])]),
    ]));
    const lieferungenKlar = [...absJeLieferschein.values()].every(abs => abs.size > 0);

    return geltend.flatMap(({ beleg, alteVersionen }) => {
        const termin = beleg.liefertermin?.slice(0, 10) ?? '';
        if (!parseIsoDatum(termin)) return [];
        const eigene = lieferscheine.filter(ls => absJeLieferschein.get(ls.id)!.has(beleg.id));
        const zuletzt = letztesBelegdatum(eigene);
        const direktGeliefert = lieferscheine.some(ls => nachbarIds(beleg.id, verbindungen).has(ls.id));
        // Geliefert ist nur zur alten Fassung, danach kam die neue mit späterem Termin: Da kommt noch etwas
        const kommtNochWas = alteVersionen.length > 0 && !direktGeliefert && zuletzt !== '' && letztesBelegdatum([beleg]) > zuletzt && termin > zuletzt;
        if (eigene.length > 0 && !kommtNochWas) return [];
        return [{ termin, sicher: lieferungenKlar && absJeRechnung.every(abs => abs.size > 0 && !abs.has(beleg.id)) }];
    });
}

/** Rangfolge: Was noch kommt, steht vorne. Dann was fehlt, dann was da ist. Eine offene Reklamation steht immer dabei. */
export function lieferstand(kette: Pick<DokumentenKette, 'dokumente' | 'verbindungen'>, heute: Date): Lieferstand {
    const stand = nachTerminen(kette, heute);
    if (!kette.dokumente.some(d => d.lieferungStand === 'REKLAMATION_OFFEN')) return stand;
    return {
        ...stand,
        art: stand.art === 'geliefert' ? 'reklamation' : stand.art,
        dazu: [stand.fehlt, stand.dazu].filter(Boolean).join(', ') || null,
        fehlt: 'Reklamation offen',
    };
}

function nachTerminen(kette: Pick<DokumentenKette, 'dokumente' | 'verbindungen'>, heute: Date): Lieferstand {
    const stichtag = isoDatum(heute);
    const lieferscheine = kette.dokumente.filter(d => d.typ === 'LIEFERSCHEIN');
    // Nur das Datum auf dem Lieferschein: Wann er ins Programm kam, ist nicht der Liefertag
    const geliefertAm = formatDatum(letztesBelegdatum(lieferscheine));
    const teil = geliefertAm ? `ein Teil kam am ${geliefertAm}` : 'ein Teil ist da';
    const dazu = lieferscheine.length > 0 ? teil : null;

    const offen = ausstehende(kette).sort((a, b) => a.termin.localeCompare(b.termin));
    const ueberfaellig = offen.filter(a => a.sicher && istVorbei(a.termin, stichtag)).map(a => a.termin);
    const kommend = [...new Set(offen.filter(a => a.termin >= stichtag || (a.sicher && !istVorbei(a.termin, stichtag))).map(a => a.termin))];

    if (kommend.length > 0) {
        const [termin, ...weitere] = kommend;
        const erwartet = termin < stichtag;
        const wann = erwartet ? 'evtl. im Lauf der Woche' : baldText(tageBis(stichtag, termin));
        const fehlt = ueberfaellig.length === 0 ? null
            : `${ueberfaellig.length === 1 ? '1 Lieferung fehlt' : `${ueberfaellig.length} Lieferungen fehlen`} seit ${formatDatum(ueberfaellig[0])}`;
        return {
            art: erwartet ? 'erwartet' : 'kommt',
            // Kürzer, wenn daneben noch steht, was fehlt
            vorspann: erwartet ? 'Erwartet seit' : fehlt ? 'Nächster Termin' : 'Kommt voraussichtlich',
            wert: mitWochentag(termin),
            zusatz: weitere.length === 0 ? wann : weitere.length === 1 ? `weiterer Termin ${formatDatum(weitere[0])}` : `${weitere.length} weitere Termine`,
            dazu, fehlt,
        };
    }

    if (ueberfaellig.length > 0) {
        const tage = tageBis(ueberfaellig[0], stichtag);
        // Bei einer Kalenderwoche wäre eine Zahl ab Montag zu hoch
        const zusatz = istMontag(ueberfaellig[0]) ? 'überfällig' : `${tage === 1 ? '1 Tag' : `${tage} Tage`} überfällig`;
        return { art: 'ueberfaellig', vorspann: 'Sollte da sein seit', wert: mitWochentag(ueberfaellig[0]), zusatz, dazu, fehlt: null };
    }

    if (lieferscheine.length > 0) {
        const mehrere = lieferscheine.length > 1;
        return {
            art: 'geliefert', vorspann: geliefertAm ? (mehrere ? 'Zuletzt geliefert am' : 'Geliefert am') : 'Lieferung', wert: geliefertAm || 'Geliefert',
            zusatz: mehrere ? `${lieferscheine.length} Lieferscheine` : null, dazu: null, fehlt: null,
        };
    }
    // Die Rechnung ist da, nur der Lieferschein fehlt: Dann ist die Ware vermutlich längst gekommen
    const vorbei = offen.at(-1);
    if (vorbei) return { art: 'unbekannt', vorspann: 'Termin war', wert: mitWochentag(vorbei.termin), zusatz: null, dazu: null, fehlt: null };
    return { art: 'unbekannt', vorspann: 'Lieferung', wert: 'Kein Termin bekannt', zusatz: null, dazu: null, fehlt: null };
}
