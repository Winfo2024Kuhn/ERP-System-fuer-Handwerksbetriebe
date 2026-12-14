import { normalizeForgivingTime, validateTimeInput } from '../../components/ui/time-input';
import { STANDARD_TERMINFARBE, terminAnzeigeFarbe } from './kalenderArten';
import type { Termin } from './kalenderTypen';
import { endeVorBeginn } from './kalenderZeit';

/** Eingaben im Termin-Dialog. IDs als Text, wie sie die Auswahlfelder liefern. */
export interface TerminEntwurf {
    titel: string;
    beschreibung: string;
    datum: string;
    startZeit: string;
    endeZeit: string;
    ganztaegig: boolean;
    farbe: string;
    projektId: string;
    kundeId: string;
    lieferantId: string;
    anfrageId: string;
    teilnehmerIds: number[];
}

/** Body für `POST /api/kalender` bzw. `PUT /api/kalender/{id}`. */
export interface TerminBody {
    titel: string;
    beschreibung: string | null;
    datum: string;
    startZeit: string | null;
    endeZeit: string | null;
    ganztaegig: boolean;
    farbe: string;
    projektId: number | null;
    kundeId: number | null;
    lieferantId: number | null;
    anfrageId: number | null;
    /** Immer die vollständige Liste: [] heißt „alle Teilnehmer entfernen“. */
    teilnehmerIds: number[];
}

const alsText = (id: number | null) => (id ? String(id) : '');
const alsZahl = (id: string) => (id ? Number.parseInt(id, 10) : null);

/**
 * Anfangswerte: Ein bestehender Termin behält genau seine Teilnehmer (auch
 * keine), nur ein neuer wählt den eigenen Benutzer vor. Alte rote oder pinke
 * Farben werden zu Violett, wie sie auch angezeigt werden.
 */
export function anfangsEntwurf(termin: Termin | null, datum: string, eigeneMitarbeiterId: number | null): TerminEntwurf {
    return {
        titel: termin?.titel ?? '',
        beschreibung: termin?.beschreibung ?? '',
        datum: termin?.datum ?? datum,
        startZeit: termin?.startZeit?.substring(0, 5) || '08:00',
        endeZeit: termin?.endeZeit?.substring(0, 5) || '17:00',
        ganztaegig: termin?.ganztaegig ?? false,
        farbe: termin ? terminAnzeigeFarbe(termin.farbe) : STANDARD_TERMINFARBE,
        projektId: alsText(termin?.projektId ?? null),
        kundeId: alsText(termin?.kundeId ?? null),
        lieferantId: alsText(termin?.lieferantId ?? null),
        anfrageId: alsText(termin?.anfrageId ?? null),
        teilnehmerIds: termin
            ? (termin.teilnehmer ?? []).map(t => t.id)
            : eigeneMitarbeiterId !== null ? [eigeneMitarbeiterId] : [],
    };
}

/** Fehlertext am Feld „Bis“, wenn das Ende vor dem Beginn liegt. */
export function endeFehler(e: TerminEntwurf): string {
    if (e.ganztaegig) return '';
    return endeVorBeginn(normalizeForgivingTime(e.startZeit) ?? '', normalizeForgivingTime(e.endeZeit) ?? '')
        ? 'Das Ende liegt vor dem Beginn.'
        : '';
}

/** Warum „Speichern“ gesperrt ist, oder `undefined`, wenn gespeichert werden darf. */
export function speichernGesperrtGrund(e: TerminEntwurf): string | undefined {
    if (!e.titel.trim()) return 'Bitte zuerst einen Titel eingeben.';
    if (endeFehler(e)) return 'Das Ende liegt vor dem Beginn. Bitte die Uhrzeiten prüfen.';
    return undefined;
}

/** Prüft die Eingaben und baut den Body; bei Fehlern kommt die Meldung für den Toast. */
export function terminAnfrage(e: TerminEntwurf): { ok: true; body: TerminBody } | { ok: false; fehler: string } {
    if (!e.titel.trim()) return { ok: false, fehler: 'Bitte einen Titel eingeben.' };
    if (!e.datum) return { ok: false, fehler: 'Bitte ein Datum auswählen.' };
    let start: string | null = null;
    let ende: string | null = null;
    if (!e.ganztaegig) {
        const beginn = validateTimeInput(e.startZeit, { label: 'Beginn', required: true });
        if (!beginn.valid) return { ok: false, fehler: beginn.message };
        const schluss = validateTimeInput(e.endeZeit, { label: 'Ende', required: true });
        if (!schluss.valid) return { ok: false, fehler: schluss.message };
        start = beginn.value ?? null;
        ende = schluss.value ?? null;
        if (start && ende && endeVorBeginn(start, ende)) {
            return { ok: false, fehler: 'Das Ende liegt vor dem Beginn. Bitte die Uhrzeiten prüfen.' };
        }
    }
    return {
        ok: true,
        body: {
            titel: e.titel.trim(),
            beschreibung: e.beschreibung.trim() || null,
            datum: e.datum,
            startZeit: start ? `${start}:00` : null,
            endeZeit: ende ? `${ende}:00` : null,
            ganztaegig: e.ganztaegig,
            farbe: e.farbe,
            projektId: alsZahl(e.projektId),
            kundeId: alsZahl(e.kundeId),
            lieferantId: alsZahl(e.lieferantId),
            anfrageId: alsZahl(e.anfrageId),
            teilnehmerIds: e.teilnehmerIds,
        },
    };
}
