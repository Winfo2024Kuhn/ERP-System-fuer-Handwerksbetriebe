import { immerFuerAlleSichtbar, type PostfachDto } from '../../../../features/email/postfach';
import { apiJson, KEINE_VERBINDUNG } from '../../../../lib/apiFehler';
import type { ThemenEintrag, ThemenGruppe } from '../../../themen/themen';

/** Rechte, die an oder aus sind. */
const SCHALTER = [
    'darfMonatAbschliessen',
    'darfZeiterfassungSehen',
    'darfFinanzenSehen',
    'darfLohnSehen',
    'darfTelefonSehen',
    'darfRechnungenGenehmigen',
    'darfRechnungenSehen',
    'darfFreigabeAnnahmePushen',
    'darfWebseitenAnfragenPushen',
    'darfAufschlaegeAendern',
    'darfKostenstellenVerwalten',
] as const;

export type Schalter = (typeof SCHALTER)[number];

interface TypBerechtigung {
    typ: string;
    darfSehen: boolean;
    darfScannen: boolean;
}

export interface AbteilungBerechtigung extends Record<Schalter, boolean> {
    abteilungId: number;
    abteilungName: string;
    berechtigungen: TypBerechtigung[];
}

export const DOKUMENT_TYP_LABELS: Record<string, string> = {
    ANGEBOT: 'Angebot',
    AUFTRAGSBESTAETIGUNG: 'Auftragsbestätigung',
    LIEFERSCHEIN: 'Lieferschein',
    WERKSTOFFZEUGNIS: 'Werkstoffzeugnis',
    RECHNUNG: 'Rechnung',
    GUTSCHRIFT: 'Gutschrift',
    SONSTIG: 'Sonstiges',
    BELEG: 'Belege (Kasse, Bank)',
};

/** Was der Server meldet, nach Namen sortiert. Ältere Server schicken nicht jedes Recht: Fehlt eins, gilt es als nicht vergeben. */
export function leseRechte(daten: unknown): AbteilungBerechtigung[] {
    if (!Array.isArray(daten)) return [];
    return (daten as (Partial<AbteilungBerechtigung> & Pick<AbteilungBerechtigung, 'abteilungId' | 'abteilungName'>)[])
        .map((abt) => ({
            ...abt,
            berechtigungen: abt.berechtigungen ?? [],
            ...Object.fromEntries(SCHALTER.map((s) => [s, abt[s] === true])) as Record<Schalter, boolean>,
        }))
        .sort((a, b) => a.abteilungName.localeCompare(b.abteilungName, 'de'));
}

export const ladeRechte = (signal: AbortSignal): Promise<AbteilungBerechtigung[]> =>
    apiJson<unknown>('/api/abteilungen/berechtigungen', { signal }, 'Berechtigungen konnten nicht geladen werden.').then(leseRechte);

export async function speichereRechte(abteilung: AbteilungBerechtigung): Promise<AbteilungBerechtigung> {
    const rechte = { berechtigungen: abteilung.berechtigungen, ...Object.fromEntries(SCHALTER.map((s) => [s, abteilung[s]])) };
    const res = await fetch(`/api/abteilungen/${abteilung.abteilungId}/berechtigungen`, {
        method: 'PUT', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(rechte),
    }).catch(() => { throw new Error(KEINE_VERBINDUNG); });
    if (!res.ok) {
        throw new Error(res.status === 403
            ? 'Nur Administratoren dürfen Berechtigungen ändern.'
            : 'Berechtigungen konnten nicht gespeichert werden.');
    }
    return abteilung;
}

export function schalteDokument(abteilung: AbteilungBerechtigung, typ: string, feld: 'darfSehen' | 'darfScannen'): AbteilungBerechtigung {
    return {
        ...abteilung,
        berechtigungen: abteilung.berechtigungen.map((b) => {
            if (b.typ !== typ) return b;
            const neu = !b[feld];
            // Scannen setzt Sehen voraus, und ohne Sehen kein Scannen.
            if (feld === 'darfScannen' && neu) return { ...b, darfScannen: true, darfSehen: true };
            if (feld === 'darfSehen' && !neu) return { ...b, darfSehen: false, darfScannen: false };
            return { ...b, [feld]: neu };
        }),
    };
}

/** Wie viele Häkchen eine Abteilung hat, Dokumente eingeschlossen. */
export const anzahlRechte = (abteilung: AbteilungBerechtigung): number =>
    SCHALTER.filter((s) => abteilung[s]).length
    + abteilung.berechtigungen.reduce((summe, b) => summe + Number(b.darfSehen) + Number(b.darfScannen), 0);

const ABTEILUNG = /^abteilung-\d+$/;
export const abteilungsThema = (abteilungId: number): string => `abteilung-${abteilungId}`;

/**
 * Themen des Reiters „Abteilungen & Rechte“, je Abteilung ein Eintrag. Solange
 * die Rechte laden, steht an ihrer Stelle ein Platzhalter. Er trägt die Adresse
 * der gewünschten Abteilung, damit ein Direktlink nicht erst woanders landet.
 */
export function rechteThemen(
    liste: AbteilungBerechtigung[] | null, fehler: string | null, postfaecher: PostfachDto[] | null, gewuenscht: string | undefined,
): ThemenGruppe[] {
    const platzhalter = (stand?: string): ThemenEintrag => ({ id: gewuenscht && ABTEILUNG.test(gewuenscht) && !liste ? gewuenscht : 'rechte', label: 'Rechte', stand });
    return [
        { eintraege: [{ id: 'abteilungen', label: 'Abteilungen', stand: liste ? abteilungenStand(liste.length) : undefined }] },
        {
            titel: 'Rechte je Abteilung',
            eintraege: !liste ? [platzhalter(fehler ? 'konnten nicht geladen werden' : undefined)]
                : liste.length === 0 ? [platzhalter('erst eine Abteilung hinzufügen')]
                    : liste.map((abt) => ({ id: abteilungsThema(abt.abteilungId), label: abt.abteilungName, stand: rechteStand(anzahlRechte(abt)) })),
        },
        { titel: 'E-Mail', eintraege: [{ id: 'postfaecher', label: 'E-Mail-Postfächer', stand: postfaecher ? postfachStand(postfaecher) : undefined }] },
    ];
}

const abteilungenStand = (n: number) => (n === 0 ? 'noch keine' : n === 1 ? '1 Abteilung' : `${n} Abteilungen`);
const rechteStand = (n: number) => (n === 0 ? 'keine Rechte' : n === 1 ? '1 Recht' : `${n} Rechte`);

function postfachStand(postfaecher: PostfachDto[]): string {
    if (postfaecher.length === 0) return 'noch keins eingerichtet';
    const beschraenkt = postfaecher.filter((p) => !immerFuerAlleSichtbar(p) && p.sichtbarFuerAlle === false).length;
    return beschraenkt === 0 ? 'jeder sieht alle' : `${beschraenkt} von ${postfaecher.length} nur für bestimmte`;
}
