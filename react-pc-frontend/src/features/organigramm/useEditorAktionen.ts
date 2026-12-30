import { useState } from 'react';
import { useConfirm } from '../../components/ui/confirm-dialog';
import { useToast } from '../../components/ui/toast';
import { neuOrdnen, vorschlagErstellen } from './anordnen';
import type { BausteinEintrag } from './bausteine';
import { aendereKarten, bewegteKarten, darunterHinzufuegen, fuegeEin, kopiere, loesche, setzeEin, verschiebe, type Ausschnitt } from './bearbeiten';
import { umrechnen } from './blatt';
import { KEINE_AUSWAHL, type Auswahl } from './flaeche/Zeichenflaeche';
import { besetzeKarte, istUnbesetzt, MAX_KARTEN, MAX_LINIEN, setzeRolle, TEXT_MAX, ZU_VIELE_LINIEN } from './karten';
import type { BlattAusrichtung, BlattFormat, Karte, OrganigrammBausteine, OrganigrammFirma, OrganigrammInhalt, Punkt } from './typen';
import type { EditorVerlauf } from './useEditorVerlauf';
import { setzeVorgesetzten } from './verbinden';

interface Umgebung {
  verlauf: EditorVerlauf;
  auswahl: Auswahl;
  setAuswahl: (auswahl: Auswahl) => void;
  bausteine: OrganigrammBausteine;
  firma: OrganigrammFirma;
  untergebeneMitnehmen: boolean;
  /** Mitte des gerade sichtbaren Ausschnitts in mm. */
  sichtMitte: () => Punkt;
}

const nurKarten = (ids: readonly string[]): Auswahl => ({ karten: new Set(ids), linien: new Set() });

/** Alles, was Knöpfe, Tasten und Zeichenfläche am Blatt auslösen. Gerechnet wird in den reinen Funktionen. */
export function useEditorAktionen({ verlauf, auswahl, setAuswahl, bausteine, firma, untergebeneMitnehmen, sichtMitte }: Umgebung) {
  const toast = useToast();
  const confirm = useConfirm();
  const [ausschnitt, setAusschnitt] = useState<Ausschnitt | null>(null);
  const [umbenennenId, setUmbenennenId] = useState<string | null>(null);
  const { inhalt, aendere } = verlauf;
  const gewaehlt = [...auswahl.karten];

  const passtNochDrauf = (karten: number, linien = 0) => {
    const zuVieleKarten = inhalt.karten.length + karten > MAX_KARTEN;
    if (!zuVieleKarten && inhalt.verbindungen.length + linien <= MAX_LINIEN) return true;
    toast.warning(zuVieleKarten ? `Auf ein Blatt passen höchstens ${MAX_KARTEN} Karten.` : ZU_VIELE_LINIEN);
    return false;
  };

  const einsetzen = (eintrag: BausteinEintrag, ort?: Punkt, stelleId?: string | null) => {
    if (stelleId && eintrag.baustein.art === 'MITARBEITER') {
      besetzen(stelleId, eintrag.baustein.mitarbeiter.id);
      return;
    }
    if (!passtNochDrauf(1)) return;
    const neu = setzeEin(inhalt, eintrag.baustein, ort ?? sichtMitte(), ort !== undefined);
    aendere('Karte eingesetzt', neu.inhalt);
    setAuswahl(nurKarten([neu.id]));
    if (eintrag.baustein.art === 'FREI') setUmbenennenId(neu.id);
  };

  const besetzen = (id: string, mitarbeiterId: number) => {
    const mitarbeiter = bausteine.mitarbeiter.find((m) => m.id === mitarbeiterId);
    if (!mitarbeiter) return;
    aendere('Stelle besetzt', aendereKarten(inhalt, [id], (k) => besetzeKarte(k, mitarbeiter)));
    setAuswahl(nurKarten([id]));
  };

  const darunter = (id: string) => {
    if (!passtNochDrauf(1, 1)) return;
    const neu = darunterHinzufuegen(inhalt, id, { art: 'POSITION', position: null });
    aendere('Karte darunter eingesetzt', neu.inhalt);
    setAuswahl(nurKarten([neu.id]));
  };

  const ordneUnter = (id: string, vorgesetzter: string | null) => {
    const bisher = inhalt.verbindungen.filter((v) => v.nach === id).length;
    if (vorgesetzter && !passtNochDrauf(0, 1 - bisher)) return;
    aendere(vorgesetzter ? 'Karte zugeordnet' : 'Verbindung gelöst', (alt) => setzeVorgesetzten(alt, id, vorgesetzter));
  };

  const setzeTitel = (id: string, text: string) => {
    const titel = text.trim().slice(0, TEXT_MAX);
    const karte = inhalt.karten.find((k) => k.id === id);
    if (!karte || (!titel && karte.art === 'FREI')) return;
    aendere('Karte umbenannt', aendereKarten(inhalt, [id], (k) => ({ ...k, titel: !titel || titel === k.stammName ? null : titel })));
  };

  const umbenannt = (id: string, text: string | null) => {
    setUmbenennenId(null);
    const karte = inhalt.karten.find((k) => k.id === id);
    if (text === null || !karte) return;
    if (istUnbesetzt(karte)) aendere('Rolle geändert', aendereKarten(inhalt, [id], (k) => setzeRolle(k, { text }, bausteine)));
    else setzeTitel(id, text);
  };

  const loescheAuswahl = () => {
    // Bei einer Rahmenauswahl sind Linien mitgewählt; an stehenbleibenden Karten sollen sie bleiben.
    const linien = gewaehlt.length ? [] : [...auswahl.linien];
    if (!gewaehlt.length && !linien.length) return;
    const feste = inhalt.karten.filter((k) => auswahl.karten.has(k.id) && k.gesperrt).map((k) => k.id);
    if (feste.length) toast.info('Festgesetzte Karten bleiben stehen. Zum Löschen löst du erst das Schloss.');
    aendere(gewaehlt.length ? 'Karten gelöscht' : 'Linie gelöscht', loesche(inhalt, gewaehlt, linien));
    setAuswahl(nurKarten(feste));
  };

  const fuegeAusschnittEin = (teil: Ausschnitt | null, bezeichnung: string) => {
    if (!teil?.karten.length || !passtNochDrauf(teil.karten.length, teil.verbindungen.length)) return;
    const neu = fuegeEin(inhalt, teil);
    aendere(bezeichnung, neu.inhalt);
    setAuswahl(nurKarten(neu.neueIds));
    setAusschnitt(kopiere(neu.inhalt, neu.neueIds));
  };

  const vorschlag = async () => {
    if (inhalt.karten.length && !await confirm({
      title: 'Vorschlag erstellen', variant: 'warning', standardFokus: 'abbrechen', confirmLabel: 'Vorschlag erstellen',
      message: 'Der Vorschlag ersetzt alle Karten auf dem Blatt. Mit Rückgängig holst du deine Anordnung zurück.',
    })) return;
    const neu = vorschlagErstellen(bausteine, firma.name, inhalt);
    if (neu.karten.length > MAX_KARTEN) {
      toast.warning(`Auf ein Blatt passen höchstens ${MAX_KARTEN} Karten.`);
      return;
    }
    aendere('Vorschlag erstellt', neu);
    setAuswahl(KEINE_AUSWAHL);
  };

  return {
    umbenennenId, setUmbenennenId, umbenannt, setzeTitel, einsetzen, besetzen, darunter, ordneUnter, loescheAuswahl, vorschlag,
    kannEinfuegen: ausschnitt !== null,
    kopieren: () => { if (gewaehlt.length) setAusschnitt(kopiere(inhalt, gewaehlt)); },
    einfuegen: () => fuegeAusschnittEin(ausschnitt, 'Karten eingefügt'),
    verdoppeln: () => fuegeAusschnittEin(gewaehlt.length ? kopiere(inhalt, gewaehlt) : null, 'Karten verdoppelt'),
    allesWaehlen: () => setAuswahl(nurKarten(inhalt.karten.map((k) => k.id))),
    nichtsWaehlen: () => setAuswahl(KEINE_AUSWAHL),
    ruecke: (dx: number, dy: number) => {
      if (gewaehlt.length) aendere('Karte verschoben', (alt) => verschiebe(alt, bewegteKarten(alt, gewaehlt, untergebeneMitnehmen), dx, dy), 'pfeil');
    },
    ordne: () => aendere('Neu geordnet', neuOrdnen(inhalt)),
    wechsleBlatt: (format: BlattFormat, ausrichtung: BlattAusrichtung) => aendere('Blatt gewechselt', umrechnen(inhalt, format, ausrichtung)),
    aendereAuswahl: (bezeichnung: string, wie: (k: Karte) => Karte, buendel?: string) => aendere(bezeichnung, (alt: OrganigrammInhalt) => aendereKarten(alt, gewaehlt, wie), buendel),
  };
}

export type EditorAktionen = ReturnType<typeof useEditorAktionen>;
