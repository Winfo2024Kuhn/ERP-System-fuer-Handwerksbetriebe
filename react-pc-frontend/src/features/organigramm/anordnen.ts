import { baumAnordnen, type BaumErgebnis } from './baum';
import {
  begrenze, blattMasse, KARTE_BREITE_MAX, KARTE_BREITE_MIN, KARTE_HOEHE_MAX, KARTE_HOEHE_MIN, runde, SCHRIFT_MAX, SCHRIFT_MIN, zeichenflaeche,
} from './blatt';
import { freierPlatz, ueberlappt } from './freierPlatz';
import { karteAusBaustein } from './karten';
import { linienNachziehen } from './linien';
import type { Karte, KartenStil, OrganigrammBausteine, OrganigrammInhalt, Rechteck, Verbindung } from './typen';

/** Standardmaße einer Karte auf A3; andere Formate rechnen über den Blattfaktor. */
const A3_FAKTOR = 297 / 210;
export const standardKarte = (f: number) => ({ breite: runde(52 * f / A3_FAKTOR), hoehe: runde(18 * f / A3_FAKTOR) });
export const standardSchrift = (f: number) => Math.round(120 * f / A3_FAKTOR) / 10;

/** Festgesetzte bleiben; der Baum rückt so, dass die wichtigste festgesetzte Karte passt. */
function umFestgesetzte(karten: Karte[], ergebnis: BaumErgebnis, flaeche: Rechteck): Karte[] {
  const fest = karten.filter((k) => k.gesperrt);
  const bezug = fest.reduce((a, b) => ((ergebnis.nachkommen.get(b.id) ?? 0) > (ergebnis.nachkommen.get(a.id) ?? 0) ? b : a));
  const ziel = ergebnis.lage.get(bezug.id);
  const dx = ziel ? bezug.x + bezug.breite / 2 - (ziel.x + ziel.breite / 2) : 0;
  const dy = ziel ? bezug.y - ziel.y : 0;
  const belegt: Rechteck[] = [...fest];
  const luft = bezug.hoehe * 0.2;
  const neu = new Map<string, Karte>();
  for (const id of ergebnis.reihenfolge) {
    const karte = karten.find((k) => k.id === id)!;
    if (karte.gesperrt) continue;
    const lage = ergebnis.lage.get(id)!;
    const wunsch = { ...lage, x: runde(lage.x + dx), y: runde(lage.y + dy) };
    const platz = freierPlatz(wunsch, belegt, flaeche, luft);
    // Ist es zu eng für den gewünschten Abstand, zählt nur noch, dass nichts aufeinanderliegt.
    const eng = belegt.some((b) => ueberlappt({ ...lage, ...platz }, b, luft)) ? freierPlatz(wunsch, belegt, flaeche, 0.1) : platz;
    const fertig = { ...karte, breite: lage.breite, hoehe: lage.hoehe, x: eng.x, y: eng.y };
    neu.set(id, fertig);
    belegt.push(fertig);
  }
  return karten.map((k) => neu.get(k.id) ?? k);
}

function ordne(inhalt: OrganigrammInhalt, hoechstFaktor: number): OrganigrammInhalt {
  if (inhalt.karten.length === 0) return inhalt;
  const flaeche = zeichenflaeche(inhalt.format, inhalt.ausrichtung);
  const { f } = blattMasse(inhalt.format, inhalt.ausrichtung);
  const ergebnis = baumAnordnen(inhalt.karten, inhalt.verbindungen, flaeche, hoechstFaktor);
  const { faktor } = ergebnis;
  for (const [id, lage] of ergebnis.lage) {
    ergebnis.lage.set(id, {
      x: runde(lage.x), y: runde(lage.y),
      breite: runde(begrenze(lage.breite, KARTE_BREITE_MIN, KARTE_BREITE_MAX)),
      hoehe: runde(begrenze(lage.hoehe, KARTE_HOEHE_MIN, KARTE_HOEHE_MAX)),
    });
  }
  const karten = inhalt.karten.some((k) => k.gesperrt)
    ? umFestgesetzte(inhalt.karten, ergebnis, flaeche)
    : inhalt.karten.map((k) => ({ ...k, ...ergebnis.lage.get(k.id)! }));
  const verbindungen = inhalt.verbindungen.map((v) => {
    const seiten = ergebnis.seiten.get(v.id);
    return seiten ? { ...v, vonSeite: seiten[0], nachSeite: seiten[1] } : v;
  });
  return {
    ...inhalt, karten,
    schriftPt: faktor === 1 ? inhalt.schriftPt : Math.floor(begrenze(inhalt.schriftPt * faktor, SCHRIFT_MIN, SCHRIFT_MAX) * 10) / 10,
    verbindungen: linienNachziehen(karten, verbindungen, f),
  };
}

/** Ordnet nach den Verbindungen. Größen ändern sich nur, wenn es sonst nicht aufs Blatt passt. */
export function neuOrdnen(inhalt: OrganigrammInhalt): OrganigrammInhalt {
  return ordne(inhalt, 1);
}

/** Baut aus den Stammdaten ein fertiges Blatt: Geschäftsführung, Abteilungen, Mitarbeiter. */
export function vorschlagErstellen(
  bausteine: OrganigrammBausteine, firmenName: string, blatt: Pick<OrganigrammInhalt, 'format' | 'ausrichtung' | 'titel'>,
): OrganigrammInhalt {
  const { f } = blattMasse(blatt.format, blatt.ausrichtung);
  const lage: Rechteck = { x: 0, y: 0, ...standardKarte(f) };
  // Weit unten, damit nur die Geschäftsführung in der obersten Reihe steht.
  const unten: Rechteck = { ...lage, y: 1000 };
  const karten: Karte[] = [];
  const verbindungen: Verbindung[] = [];
  const setze = (baustein: Parameters<typeof karteAusBaustein>[0], wo: Rechteck, stil: KartenStil): Karte => {
    const karte = karteAusBaustein(baustein, `k-${karten.length + 1}`, wo, stil);
    karten.push(karte);
    return karte;
  };
  const haenge = (von: string, nach: string) => verbindungen.push({
    id: `v-${verbindungen.length + 1}`, von, nach, vonSeite: 'UNTEN', nachSeite: 'OBEN', linie: 'DURCHGEZOGEN', punkte: [],
  });

  const leitung = bausteine.mitarbeiter.filter((m) => m.geschaeftsfuehrung);
  const wurzel = leitung.length
    ? leitung.map((mitarbeiter, i) => setze({ art: 'MITARBEITER', mitarbeiter }, lage, i === 0 ? 'KRAEFTIG' : 'SCHLICHT'))[0]
    : setze({ art: 'FREI', titel: firmenName.slice(0, 100) || 'Betrieb' }, lage, 'KRAEFTIG');

  const jeAbteilung = new Map(bausteine.abteilungen.map((abteilung) => {
    const karte = setze({ art: 'ABTEILUNG', abteilung }, unten, 'KRAEFTIG');
    haenge(wurzel.id, karte.id);
    return [abteilung.id, karte.id] as const;
  }));
  for (const mitarbeiter of bausteine.mitarbeiter) {
    if (mitarbeiter.geschaeftsfuehrung) continue;
    const abteilung = mitarbeiter.abteilungen.find((a) => jeAbteilung.has(a.id));
    const karte = setze({ art: 'MITARBEITER', mitarbeiter }, unten, 'SCHLICHT');
    haenge((abteilung && jeAbteilung.get(abteilung.id)) ?? wurzel.id, karte.id);
  }
  return ordne({ ...blatt, schriftPt: standardSchrift(f), karten, verbindungen }, 1.2);
}
