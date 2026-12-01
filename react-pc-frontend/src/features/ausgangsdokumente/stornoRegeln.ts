import type { ConfirmOptions } from '../../components/ui/confirm-dialog';
import type { AusgangsGeschaeftsDokument, AusgangsGeschaeftsDokumentTyp } from '../../types';

/** Rechnungsarten, die man stornieren und danach als neue Rechnung übernehmen kann. */
export const RECHNUNGS_TYPEN: readonly AusgangsGeschaeftsDokumentTyp[] = [
    'RECHNUNG', 'TEILRECHNUNG', 'ABSCHLAGSRECHNUNG', 'SCHLUSSRECHNUNG',
];

type StornoDok = Pick<AusgangsGeschaeftsDokument, 'typ' | 'gebucht' | 'storniert'>;

export function istRechnungsTyp(typ: AusgangsGeschaeftsDokumentTyp): boolean {
    return RECHNUNGS_TYPEN.includes(typ);
}

/** Stornieren geht nur bei gebuchten Rechnungen und Gutschriften, die noch nicht storniert sind. */
export function kannStornieren(dok: StornoDok): boolean {
    return dok.gebucht && !dok.storniert && (istRechnungsTyp(dok.typ) || dok.typ === 'GUTSCHRIFT');
}

/**
 * Aus einer stornierten Rechnung (nicht Gutschrift) lässt sich eine neue anlegen, ebenso aus ihrer
 * Stornorechnung (`vorgaengerTyp` = Art des stornierten Originals; beim Storno einer Gutschrift nicht).
 */
export function kannNeueRechnungAusStorno(
    dok: Pick<AusgangsGeschaeftsDokument, 'typ' | 'storniert'>,
    vorgaengerTyp?: AusgangsGeschaeftsDokumentTyp,
): boolean {
    if (dok.typ === 'STORNO') return vorgaengerTyp != null && istRechnungsTyp(vorgaengerTyp);
    return dok.storniert && istRechnungsTyp(dok.typ);
}

/** Art des Vorgängers aus der geladenen Dokumentliste (z. B. das Original einer Stornorechnung). */
export function vorgaengerTypIn(
    dok: Pick<AusgangsGeschaeftsDokument, 'vorgaengerId'>,
    liste: readonly Pick<AusgangsGeschaeftsDokument, 'id' | 'typ'>[],
): AusgangsGeschaeftsDokumentTyp | undefined {
    if (dok.vorgaengerId == null) return undefined;
    return liste.find(d => d.id === dok.vorgaengerId)?.typ;
}

/** Rückfrage vor dem Stornieren. */
export function stornoFrage(dok: Pick<AusgangsGeschaeftsDokument, 'typ' | 'dokumentNummer'>): ConfirmOptions {
    const istGutschrift = dok.typ === 'GUTSCHRIFT';
    return {
        title: istGutschrift ? 'Gutschrift stornieren' : 'Rechnung stornieren',
        message: istGutschrift
            ? `Möchten Sie ${dok.dokumentNummer} wirklich stornieren? Es wird automatisch ein Stornobeleg erstellt, und der offene Betrag der Rechnung steigt wieder um die Gutschrift. Dieser Vorgang kann nicht rückgängig gemacht werden.`
            : `Möchten Sie ${dok.dokumentNummer} wirklich stornieren? Es wird automatisch eine Stornorechnung erstellt. Dieser Vorgang kann nicht rückgängig gemacht werden.`,
        variant: 'danger',
        confirmLabel: 'Stornieren',
    };
}

export function stornoErfolgText(istGutschrift: boolean, stornoNummer: string): string {
    return istGutschrift
        ? `Storno ${stornoNummer} zur Gutschrift wurde erstellt`
        : `Stornorechnung ${stornoNummer} wurde erstellt`;
}

/**
 * Fehlertext nach einem abgelehnten Storno. Gutschrift-Regeln antworten mit JSON
 * `{ message }`, ältere Fehler mit reinem Text: beides lesen.
 */
export function stornoFehlermeldung(antwortText: string): string {
    const text = antwortText.trim();
    let meldung = text;
    try {
        const daten = JSON.parse(text) as { message?: unknown } | null;
        meldung = typeof daten?.message === 'string' ? daten.message.trim() : '';
    } catch { /* reiner Text */ }
    return meldung ? `Stornierung fehlgeschlagen: ${meldung}` : 'Stornierung fehlgeschlagen';
}

/** Info-Button am Hinweis „Ersatz für …“ der neuen Rechnung. */
export const ERSATZ_INFO = {
    titel: 'Neue Rechnung aus stornierter Rechnung',
    hintergrund: 'Es entsteht ein neuer Rechnungsentwurf mit eigener Nummer und dem heutigen Datum. Positionen, Texte, Betreff, Rechnungsanschrift, Zahlungsziel und der Bezug zu Auftrag und Kunde kommen aus der stornierten Rechnung.',
    wirkung: 'Der Entwurf lässt sich frei ändern und wird erst beim Drucken oder Versenden gebucht. Die stornierte Rechnung und ihre Stornorechnung bleiben unverändert. Wird der Entwurf gelöscht, lässt sich die stornierte Rechnung wieder als Vorlage nutzen.',
} as const;
