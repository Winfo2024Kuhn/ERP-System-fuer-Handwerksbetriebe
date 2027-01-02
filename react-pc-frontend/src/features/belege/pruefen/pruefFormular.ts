import { istBezahlbar } from '../../../components/kasse/zahlungsartRegeln';
import { aufCent, nettoAusBrutto } from '../../../lib/mwst';
import { validateNumberDrafts } from '../../../lib/numberDrafts';
import { formatDecimalInput } from '../../../lib/numberInput';
import type { Beleg } from '../../../types';
import { kostenzielAus, kostenzielFelder, type Kostenziel } from '../kostenziel';
import { hatFesteKategorie, kategorieBeimSpeichern, laeuftUeberKasse } from './kassenWirkung';
import { belegartVon, istRechnung } from './platz';
import { bezahltAmAus, rechnungBezahlt, zahlungsartFuer, zahlungsstand, zahlstandBekannt, zahlstandGrundAus, zahlwegAus, type ZahlstandGrund, type Zahlweg } from './zahlweg';

/** Eingaben im Prüffenster. Zahlen bleiben Text, bis sie geprüft sind. */
export interface PruefFormular {
    art: string;
    weg: Zahlweg | null;
    /** Der Nutzer hat selbst gewählt; Vorschläge ändern dann nichts mehr. */
    wegGewaehlt: boolean;
    /** Warum „bezahlt“ vorgewählt ist. */
    zahlstandGrund: ZahlstandGrund | null;
    /** Beim Lieferanten wird vielleicht im Voraus bezahlt; „Noch nicht“ ist dann nur eine Vermutung. */
    zahlstandUnklar: boolean;
    /** Genaue Zahlungsart, wenn „Anders“ gewählt ist. */
    andereArt: string;
    bezahltAm: string;
    belegDatum: string;
    belegNummer: string;
    beschreibung: string;
    betragBrutto: string;
    betragNetto: string;
    /** Netto, das beim Ändern von Betrag oder Satz stehen bleibt: von Hand eingetragen oder gemischte Steuer. */
    nettoFest: string | null;
    mwstSatz: string;
    /** `0` = ausdrücklich entfernt, `null` = nie einer gewählt. */
    lieferantId: number | null;
    lieferantName: string;
    sachkontoId: number | null;
    kosten: Kostenziel | null;
    kostenGeaendert: boolean;
    notiz: string;
}

const zahl = (wert: number | null | undefined) => wert == null ? '' : formatDecimalInput(wert);

/** Wie `nettoAusBrutto`, auch für negative Beträge. `null`, solange Betrag oder Satz fehlt. */
function gerechnetesNetto(brutto: number | null | undefined, satz: number | null | undefined): number | null {
    if (brutto == null || satz == null) return null;
    const netto = nettoAusBrutto(Math.abs(brutto), satz);
    return netto === null ? null : Math.sign(brutto) * netto;
}

/** Mehrere Steuersätze auf einem hochgeladenen Beleg: Das Netto passt dann zu keinem Satz. Regel wie `Belegbetraege.java`. */
function istGemischt(beleg: Beleg): boolean {
    if (beleg.quelle !== 'SCAN' || beleg.betragNetto == null) return false;
    const gerechnet = gerechnetesNetto(beleg.betragBrutto, beleg.mwstSatz);
    return gerechnet === null || aufCent(Math.abs(gerechnet - beleg.betragNetto)) > 0.02;
}

export const istFest = (beleg: Beleg) => beleg.festgeschrieben === true;

export function pruefFormular(beleg: Beleg): PruefFormular {
    const art = belegartVon(beleg.dokumentTyp, beleg.lieferantId);
    const weg = zahlwegAus(beleg, art);
    return {
        art, weg,
        wegGewaehlt: false,
        zahlstandGrund: zahlstandGrundAus(beleg),
        zahlstandUnklar: false,
        andereArt: weg === 'ANDERS' ? beleg.zahlungsart ?? '' : '',
        bezahltAm: bezahltAmAus(beleg),
        belegDatum: beleg.belegDatum ?? '',
        belegNummer: beleg.belegNummer ?? '',
        beschreibung: beleg.beschreibung ?? '',
        betragBrutto: zahl(beleg.betragBrutto),
        betragNetto: zahl(beleg.betragNetto),
        nettoFest: istGemischt(beleg) ? zahl(beleg.betragNetto) : null,
        mwstSatz: zahl(beleg.mwstSatz),
        lieferantId: beleg.lieferantId ?? null,
        lieferantName: beleg.lieferantName ?? '',
        // Der Vorschlag steht nur beim ersten Prüfen vorn; danach gilt, was gespeichert ist.
        sachkontoId: beleg.sachkontoId ?? (beleg.status === 'NEU' ? beleg.vorschlagSachkonto?.id ?? null : null),
        kosten: kostenzielAus(beleg.zuordnung),
        kostenGeaendert: false,
        notiz: beleg.notiz ?? '',
    };
}

/** Lieferant übernehmen. Zahlst du dort im Voraus, ist die Rechnung schon bezahlt. */
export function mitLieferant(beleg: Beleg, f: PruefFormular, lieferant: { id: number; lieferantenname: string; vorauskasse?: boolean | null }): PruefFormular {
    const neu = { ...f, lieferantId: lieferant.id, lieferantName: lieferant.lieferantenname, zahlstandUnklar: !f.wegGewaehlt && (lieferant.vorauskasse === undefined || lieferant.vorauskasse === true) };
    if (f.wegGewaehlt || zahlstandBekannt(beleg) || f.zahlstandGrund === 'LAUT_RECHNUNG') return neu;
    const zahlstandGrund = lieferant.vorauskasse && f.art !== 'GUTSCHRIFT' ? 'VORAUSKASSE' : null;
    if (!istRechnung(f.art)) return { ...neu, zahlstandGrund };
    const weg = zahlwegAus(beleg, f.art, zahlstandGrund);
    return { ...neu, zahlstandGrund, zahlstandUnklar: neu.zahlstandUnklar && weg === 'OFFEN', weg, andereArt: weg === 'ANDERS' ? beleg.zahlungsart ?? '' : '' };
}

const gleich = (beleg: Beleg, f: PruefFormular, felder: (keyof PruefFormular)[]) => {
    const anfang = pruefFormular(beleg);
    return felder.every((feld) => f[feld] === anfang[feld]);
};

/** Noch dasselbe Papier: An diesen Angaben erkennt der Server, welche Rechnung gemeint ist. */
export const papierUnveraendert = (beleg: Beleg, f: PruefFormular) => gleich(beleg, f, ['art', 'lieferantId', 'belegNummer', 'betragBrutto', 'belegDatum']);

const zahlungUnberuehrt = (beleg: Beleg, f: PruefFormular) => gleich(beleg, f, ['weg', 'andereArt', 'bezahltAm']);

/** „Noch nicht“ steht nur vorn, gewählt hat es niemand. Dann entscheidet der Server: Er kennt den Zahlstand genauer. */
export const nurVorbelegtOffen = (beleg: Beleg, f: PruefFormular) =>
    f.weg === 'OFFEN' && !f.wegGewaehlt && beleg.eingangsrechnungBezahlt == null;

/** Zahlungsart, die beim Speichern gilt. Privates und Umbuchungen behalten ihre. */
export function geltendeZahlungsart(beleg: Beleg, f: PruefFormular): string | null {
    if (hatFesteKategorie(beleg) || istFest(beleg)) return beleg.zahlungsart ?? null;
    return zahlungsartFuer(f.art, f.weg, f.andereArt, beleg.zahlungsart);
}

export const istBar = (beleg: Beleg, f: PruefFormular) =>
    laeuftUeberKasse(kategorieBeimSpeichern(beleg, geltendeZahlungsart(beleg, f) ?? ''));

/** Nur hier gibt es ein Konto als Pflicht und die Frage nach Projekt oder Kostenstelle. */
export const istBarausgabe = (beleg: Beleg, f: PruefFormular) =>
    kategorieBeimSpeichern(beleg, geltendeZahlungsart(beleg, f) ?? '') === 'KASSE_AUSGABE' && !beleg.istUmbuchung;

const ZAHL_REGELN = {
    brutto: { label: 'Betrag', maxDecimalPlaces: 2 }, netto: { label: 'Netto', maxDecimalPlaces: 2 },
    satz: { label: 'MwSt-Satz', min: 0, max: 100, maxDecimalPlaces: 2 },
};

const zahlen = (f: PruefFormular) => validateNumberDrafts({ brutto: f.betragBrutto, netto: f.betragNetto, satz: f.mwstSatz }, ZAHL_REGELN);

type PruefFeld = 'betragBrutto' | 'belegDatum' | 'betragNetto' | 'mwstSatz';
export type FeldFehler = Partial<Record<PruefFeld, string>>;

/** Felder, die der Server leer als „unverändert“ liest: Ein gespeicherter Wert lässt sich dort nur ersetzen. */
const NUR_ERSETZEN: Record<PruefFeld, string> = { betragBrutto: 'Der Betrag', belegDatum: 'Das Datum', betragNetto: 'Der Nettobetrag', mwstSatz: 'Der MwSt-Satz' };

/** Was so nicht gespeichert werden kann, auch nicht zwischengespeichert. Steht am jeweiligen Feld. */
export function feldFehler(beleg: Beleg, f: PruefFormular): FeldFehler {
    const fehler: FeldFehler = {};
    for (const [feld, regel] of [['betragBrutto', ZAHL_REGELN.brutto], ['betragNetto', ZAHL_REGELN.netto], ['mwstSatz', ZAHL_REGELN.satz]] as const) {
        const geprueft = validateNumberDrafts({ wert: f[feld] }, { wert: regel });
        if (!geprueft.valid) fehler[feld] = geprueft.message;
    }
    for (const feld of Object.keys(NUR_ERSETZEN) as PruefFeld[]) {
        if (beleg[feld] != null && !f[feld].trim()) fehler[feld] = `${NUR_ERSETZEN[feld]} lässt sich ersetzen, aber nicht entfernen.`;
    }
    return fehler;
}

/** Bruttobetrag als Zahl, `null` solange nichts Gültiges dasteht. */
export function bruttoVon(f: PruefFormular): number | null {
    const geprueft = zahlen({ ...f, betragNetto: '', mwstSatz: '' });
    return geprueft.valid ? geprueft.values.brutto : null;
}

const KONTO_FEHLT = 'Bar bezahlt: Wähl noch aus, wofür das war.';

/** Warum sich (noch) nicht speichern lässt, sonst `null`. Steht statt des Folge-Satzes über dem Knopf. */
export function hindernis(beleg: Beleg, f: PruefFormular): string | null {
    const geprueft = zahlen(f);
    if (!geprueft.valid) return geprueft.message;
    // Alte Buchungen ohne Konto behalten ihre freie Notiz, ein vorhandenes Konto fällt aber nicht weg.
    if (istFest(beleg)) return istBarausgabe(beleg, f) && beleg.sachkontoId && !f.sachkontoId ? KONTO_FEHLT : null;
    if (istBezahlbar(f.art) && !f.betragBrutto.trim()) return 'Der Betrag fehlt noch.';
    // Bargeld ohne Datum hielte jeden Abschluss auf, egal welche Belegart draufsteht.
    if ((istBezahlbar(f.art) || istBar(beleg, f)) && !f.belegDatum) return 'Das Datum fehlt noch.';
    const amFeld = Object.values(feldFehler(beleg, f))[0];
    if (amFeld) return amFeld;
    if (hatFesteKategorie(beleg)) return null;
    if (istRechnung(f.art) && !f.lieferantId) return 'Klär zuerst, von wem die Rechnung ist.';
    if (f.art === 'BELEG' && (f.weg === null || f.weg === 'OFFEN')) return 'Ein Kassenbon ist immer schon bezahlt. Wähl aus, womit.';
    // Steht die Rechnung schon auf bezahlt, muss niemand noch einmal sagen, womit.
    if (f.weg === null && istRechnung(f.art) && rechnungBezahlt(beleg) && papierUnveraendert(beleg, f)) return null;
    if (istBezahlbar(f.art) && (f.weg === null || (f.weg === 'ANDERS' && !f.andereArt))) return 'Wähl aus, womit bezahlt wurde.';
    if (istBarausgabe(beleg, f) && !f.sachkontoId) return KONTO_FEHLT;
    return null;
}

/** Leerer Text entfernt beim Server, `null` heißt dort „unverändert“. */
const textFuer = (neu: string, alt: string | null | undefined) => neu.trim() ? neu : alt ? '' : null;

/** Inhalt des PUT. `geprueft = false` speichert nur zwischen. Nur aufrufen, wenn {@link feldFehler} leer ist. */
export function pruefAnfrage(beleg: Beleg, f: PruefFormular, geprueft: boolean): Record<string, unknown> {
    const werte = zahlen(f);
    const betraege = werte.valid ? werte.values : { brutto: beleg.betragBrutto ?? null, netto: beleg.betragNetto ?? null, satz: beleg.mwstSatz ?? null };
    const fest = istFest(beleg);
    const zahlungsart = geltendeZahlungsart(beleg, f);
    // Was beim Bearbeiten niemand angefasst hat, bleibt beim Server, wie es ist: Er kennt den Zahlstand genauer.
    const zahlstandBleibt = beleg.status !== 'NEU' && zahlungUnberuehrt(beleg, f) && papierUnveraendert(beleg, f);
    return {
        belegKategorie: kategorieBeimSpeichern(beleg, zahlungsart ?? ''),
        belegDatum: f.belegDatum || null,
        belegNummer: textFuer(f.belegNummer, beleg.belegNummer),
        beschreibung: textFuer(f.beschreibung, beleg.beschreibung),
        betragNetto: betraege.netto,
        betragBrutto: betraege.brutto,
        mwstSatz: betraege.satz,
        zahlungsart,
        lieferantId: f.lieferantId,
        // Ein Konto gibt es nur bei Bargeld. Ein schon gespeichertes bleibt sonst, wie es ist; `0` entfernt es.
        sachkontoId: istBar(beleg, f) ? f.sachkontoId ?? (beleg.sachkontoId ? 0 : null) : beleg.sachkontoId ?? null,
        notiz: textFuer(f.notiz, beleg.notiz),
        ...(fest ? {} : {
            ...(geprueft ? { status: 'VALIDIERT' } : {}),
            ...(hatFesteKategorie(beleg) || zahlstandBleibt || nurVorbelegtOffen(beleg, f) ? {} : zahlungsstand(f.art, f.weg, f.bezahltAm || f.belegDatum)),
            ...(f.art !== (beleg.dokumentTyp ?? null) && !hatFesteKategorie(beleg) ? { dokumentTyp: f.art } : {}),
        }),
        ...(f.kostenGeaendert && istBarausgabe(beleg, f) ? { kostenZuordnung: kostenzielFelder(f.kosten) } : {}),
    };
}

/** Netto von Hand: bleibt ab jetzt stehen. Leer gemacht rechnet es wieder mit. */
export const mitNetto = (f: PruefFormular, betragNetto: string): PruefFormular => ({ ...f, betragNetto, nettoFest: betragNetto.trim() ? betragNetto : null });

/** Das Netto, das der Server nicht nachrechnet, solange es zum Betrag passen kann. */
function festesNetto(beleg: Beleg, f: PruefFormular, brutto: number): number | null {
    const geprueft = validateNumberDrafts({ netto: f.nettoFest ?? '' }, { netto: ZAHL_REGELN.netto });
    const netto = geprueft.valid ? geprueft.values.netto : null;
    if (netto === null || netto * brutto < 0 || Math.abs(netto) > Math.abs(brutto)) return null;
    return netto !== beleg.betragNetto || istGemischt(beleg) ? netto : null;
}

/** Betrag oder Satz getippt: Das Netto zeigt gleich, was der Server speichern wird (Regel wie `Belegbetraege.java`). */
export function mitBetraegen(beleg: Beleg, f: PruefFormular, teil: Partial<Pick<PruefFormular, 'betragBrutto' | 'mwstSatz'>>): PruefFormular {
    const neu = { ...f, ...teil };
    const geprueft = zahlen({ ...neu, betragNetto: '' });
    if (!geprueft.valid) return neu;
    const { brutto, satz } = geprueft.values;
    const gerechnet = gerechnetesNetto(brutto, satz);
    if (brutto === null || gerechnet === null) return neu;
    const wieGespeichert = brutto === beleg.betragBrutto && satz === beleg.mwstSatz ? beleg.betragNetto : null;
    return { ...neu, betragNetto: formatDecimalInput(festesNetto(beleg, neu, brutto) ?? wieGespeichert ?? gerechnet) };
}

/** MwSt-Satz per Klick: rechnet das Netto gleich mit aus, wenn ein gültiger Betrag dasteht. */
export function mitMwstSatz(f: PruefFormular, satz: number): PruefFormular {
    const netto = gerechnetesNetto(bruttoVon(f), satz);
    return { ...f, mwstSatz: formatDecimalInput(satz), nettoFest: null, ...(netto === null ? {} : { betragNetto: formatDecimalInput(netto) }) };
}
