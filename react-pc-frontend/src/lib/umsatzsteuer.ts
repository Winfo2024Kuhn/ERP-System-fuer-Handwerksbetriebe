/**
 * Die eine Rechenquelle für die Umsatzsteuer der Ausgangsdokumente (Angebot bis Rechnung).
 *
 * Welche Steuerart gilt, bestimmt der Server: am Dokument (`steuerart`, `mwstSatz`) oder für
 * noch nicht gespeicherte Dokumente über GET /api/firma/umsatzsteuer. Hier steht kein Ersatzwert:
 * Ist die Steuerart unbekannt, gibt es `null` und die Oberfläche zeigt keine Summe.
 */

/** Kommt eine weitere Art dazu, verlangen WEIST_STEUER_AUS und KURZ_VERMERK ihre Angaben. */
export type Steuerart = 'REGEL' | 'KLEINUNTERNEHMER' | 'BAULEISTUNG_13B';

/**
 * Warum der Server vorschlägt, ein Dokument umzustellen: Im Auftrag wurde schon anders
 * abgerechnet, die Rechnung ersetzt eine stornierte, oder die Firma ist anders eingestellt.
 */
export type SteuerartVorschlagGrund = 'VORGANG' | 'ERSATZRECHNUNG' | 'FIRMENEINSTELLUNG';

export interface Umsatzsteuer {
    steuerart: Steuerart;
    /** Anteil, z. B. 0,19. */
    satz: number;
    /** Satz, der auf dem Dokument steht, z. B. „Steuerfrei als Kleinunternehmer nach § 19 UStG.“ */
    hinweis: string | null;
}

/** Schalter „Bauleistung an Baubetrieb (§ 13b)“ am Dokument, wie der Server ihn vorgibt. */
export interface Bauleistung {
    aktiv: boolean;
    /** Warum das Umschalten gerade nicht geht; null = es geht. */
    sperrgrund: string | null;
}

/** Kurzer Vermerk für enge Stellen (Summenzeile unten im Editor). */
const KURZ_VERMERK: Record<Steuerart, string | null> = {
    REGEL: null,
    KLEINUNTERNEHMER: 'ohne Umsatzsteuer (§ 19 UStG)',
    BAULEISTUNG_13B: 'ohne Umsatzsteuer (§ 13b UStG)',
};

export const kurzVermerk = (steuerart: Steuerart): string | null => KURZ_VERMERK[steuerart];

/** Steht auf dem Dokument eine Zeile „Umsatzsteuer“? Wie `Steuerart.weistSteuerAus()` im Backend. */
const WEIST_STEUER_AUS: Record<Steuerart, boolean> = {
    REGEL: true,
    KLEINUNTERNEHMER: false,
    BAULEISTUNG_13B: false,
};

/**
 * Ohne Umsatzsteuer gibt es kein „netto“ und „brutto“, nur einen Betrag. Es zählt die
 * Steuerart, nicht der Satz: Mit 0 % nennt das PDF Netto und Umsatzsteuer trotzdem.
 */
export const istSteuerfrei = (steuer: Pick<Umsatzsteuer, 'steuerart'>): boolean => !WEIST_STEUER_AUS[steuer.steuerart];

/** Zusatz an einer Nettosumme; ohne Umsatzsteuer (Satz 0) entfällt er. */
export const nettoZusatz = (satz: number | null | undefined): string => (satz === 0 ? '' : ' (netto)');

/** Der Satz kommt als Anteil (0,19); ältere Antworten nennen Prozent (19). */
export const anteilAlsSatz = (satz: number): number => (satz > 1 ? satz / 100 : satz);

/**
 * Steuer zu einem Nettobetrag, auf Cent gerundet wie im PDF.
 *
 * In Cent rechnen, nicht mit 0,19 multiplizieren: 42,50 * 0,19 ergibt in
 * Gleitkomma 8,074999... und rundet auf 8,07, während das PDF mit BigDecimal
 * HALF_UP auf 8,08 kommt. Math.round rundet negative Halbe zur Null hin,
 * BigDecimal HALF_UP von ihr weg, deshalb über den Betrag runden und das
 * Vorzeichen wieder dranhängen.
 */
export function steuerBetrag(netto: number, satz: number): number {
    if (satz === 0) return 0;
    const prozent = Math.round(satz * 10000) / 100;
    const steuerCent = Math.round(netto * 100) * prozent / 100;
    return (Math.sign(steuerCent) * Math.round(Math.abs(steuerCent))) / 100;
}

export function mitSteuer(netto: number, satz: number): number {
    return netto + steuerBetrag(netto, satz);
}

/** Nettobetrag zu einem Bruttobetrag, ungerundet. */
export function nettoAusBrutto(brutto: number, satz: number): number {
    return brutto / (1 + satz);
}

/** Steuerart eines gespeicherten Dokuments; `null`, wenn der Server sie nicht mitliefert. */
export function steuerAusDokument(
    dokument: { steuerart?: Steuerart | null; mwstSatz?: number | null; steuerHinweis?: string | null } | null | undefined,
): Umsatzsteuer | null {
    if (!dokument?.steuerart || dokument.mwstSatz == null) return null;
    return { steuerart: dokument.steuerart, satz: anteilAlsSatz(dokument.mwstSatz), hinweis: dokument.steuerHinweis ?? null };
}
