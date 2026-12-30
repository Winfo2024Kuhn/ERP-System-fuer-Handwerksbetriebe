import type { Karte, KartenSeite, Punkt, Rechteck, Verbindung } from './typen';

/** Baum-Layout ohne Überschneidungen: probiert einige Aufteilungen und nimmt die größte, die aufs Blatt passt. */

type Seiten = [KartenSeite, KartenSeite];

interface Block {
  breite: number;
  hoehe: number;
  /** Mitte der obersten Karte, von links gemessen. */
  mitte: number;
  setze: (x: number, y: number) => void;
}

interface Variante {
  /** Ab wie vielen Blättern unter der obersten Karte gestapelt wird. */
  reiheBis: number;
  /** Wie viele Karten höchstens untereinander stehen. */
  zeilen: number;
}

export interface BaumErgebnis {
  lage: Map<string, Rechteck>;
  seiten: Map<string, Seiten>;
  /** Eltern vor Kindern. */
  reihenfolge: string[];
  nachkommen: Map<string, number>;
  faktor: number;
}

const VARIANTEN: Variante[] = [5, 3, 1].flatMap((reiheBis) => [8, 6, 5, 12, 4, 3, 20, 2, 1000].map((zeilen) => ({ reiheBis, zeilen })));

interface Baum {
  kinder: Map<string, string[]>;
  kante: Map<string, string>;
  wurzeln: string[];
  lose: string[];
  reihenfolge: string[];
  nachkommen: Map<string, number>;
}

/** Macht aus beliebigen Verbindungen einen Baum: erste Linie von oben zählt, Kreise werden aufgeschnitten. */
function baueBaum(karten: readonly Karte[], verbindungen: readonly Verbindung[]): Baum {
  const jeId = new Map(karten.map((k) => [k.id, k]));
  const rang = (id: string) => {
    const k = jeId.get(id)!;
    return Math.round((k.x + k.breite / 2) / Math.max(1, k.breite * 0.6)) * 10_000 + k.y;
  };
  const ausgehend = new Map<string, Verbindung[]>();
  const hatEingang = new Set<string>();
  const verbunden = new Set<string>();
  for (const v of verbindungen) {
    ausgehend.set(v.von, [...(ausgehend.get(v.von) ?? []), v]);
    hatEingang.add(v.nach);
    verbunden.add(v.von).add(v.nach);
  }
  const kinder = new Map<string, string[]>();
  const kante = new Map<string, string>();
  const reihenfolge: string[] = [];
  const besucht = new Set<string>();
  const wandere = (wurzel: string) => {
    const offen = [wurzel];
    besucht.add(wurzel);
    while (offen.length) {
      const id = offen.shift()!;
      reihenfolge.push(id);
      const eigene: string[] = [];
      for (const v of ausgehend.get(id) ?? []) {
        if (besucht.has(v.nach) || !jeId.has(v.nach)) continue;
        besucht.add(v.nach);
        kante.set(v.nach, v.id);
        eigene.push(v.nach);
      }
      eigene.sort((a, b) => rang(a) - rang(b));
      kinder.set(id, eigene);
      offen.push(...eigene);
    }
  };
  const wurzeln: string[] = [];
  const beginne = (id: string) => {
    if (besucht.has(id)) return;
    wurzeln.push(id);
    wandere(id);
  };
  const verbundene = karten.filter((k) => verbunden.has(k.id)).map((k) => k.id);
  verbundene.filter((id) => !hatEingang.has(id)).forEach(beginne);
  verbundene.forEach(beginne);
  wurzeln.sort((a, b) => rang(a) - rang(b));

  const nachkommen = new Map<string, number>();
  for (const id of [...reihenfolge].reverse()) {
    nachkommen.set(id, (kinder.get(id) ?? []).reduce((summe, kind) => summe + 1 + (nachkommen.get(kind) ?? 0), 0));
  }
  const lose = karten.filter((k) => !verbunden.has(k.id)).map((k) => k.id);
  return { kinder, kante, wurzeln, lose, reihenfolge: [...reihenfolge, ...lose], nachkommen };
}

interface Abstaende {
  neben: number;
  ebene: number;
  stapel: number;
  schiene: number;
}

function median(werte: number[]): number {
  return [...werte].sort((a, b) => a - b)[Math.floor(werte.length / 2)];
}

class Layout {
  readonly lage = new Map<string, Punkt>();
  readonly seiten = new Map<string, Seiten>();
  private readonly karten: ReadonlyMap<string, Karte>;
  private readonly baum: Baum;
  private readonly variante: Variante;
  private readonly abstand: Abstaende;

  constructor(karten: ReadonlyMap<string, Karte>, baum: Baum, variante: Variante, abstand: Abstaende) {
    this.karten = karten;
    this.baum = baum;
    this.variante = variante;
    this.abstand = abstand;
  }

  private merkeSeiten(kind: string, seiten: Seiten) {
    const kante = this.baum.kante.get(kind);
    if (kante) this.seiten.set(kante, seiten);
  }

  /** Blätter untereinander, bei vielen in mehreren Spalten, mit Platz für die Schiene links. */
  private stapel(ids: string[], allein: boolean): Block {
    const { schiene, stapel } = this.abstand;
    const spaltenZahl = Math.ceil(ids.length / this.variante.zeilen);
    const jeSpalte = Math.ceil(ids.length / spaltenZahl);
    const spalten = Array.from({ length: spaltenZahl }, (_, i) => ids.slice(i * jeSpalte, (i + 1) * jeSpalte)).filter((s) => s.length);
    const masse = spalten.map((spalte) => ({
      ids: spalte,
      breite: schiene + Math.max(...spalte.map((id) => this.karten.get(id)!.breite)),
      hoehe: spalte.reduce((summe, id) => summe + this.karten.get(id)!.hoehe, 0) + stapel * (spalte.length - 1),
    }));
    // Eine einzelne Spalte steht bündig unter der oberen Karte und hängt an deren linker Seite.
    const buendig = allein && spalten.length === 1;
    ids.forEach((id) => this.merkeSeiten(id, buendig ? ['LINKS', 'LINKS'] : ['UNTEN', 'LINKS']));
    const breite = masse.reduce((summe, m) => summe + m.breite, 0) + this.abstand.neben * (masse.length - 1);
    return {
      breite, hoehe: Math.max(...masse.map((m) => m.hoehe)), mitte: buendig ? schiene + (breite - schiene) / 2 : breite / 2,
      setze: (x, y) => {
        let links = x;
        for (const m of masse) {
          let oben = y;
          for (const id of m.ids) {
            this.lage.set(id, { x: links + schiene, y: oben });
            oben += this.karten.get(id)!.hoehe + stapel;
          }
          links += m.breite + this.abstand.neben;
        }
      },
    };
  }

  private reihe(bloecke: Block[]): Block {
    const { neben } = this.abstand;
    const breite = bloecke.reduce((summe, b) => summe + b.breite, 0) + neben * (bloecke.length - 1);
    const letzter = bloecke[bloecke.length - 1];
    // Die obere Karte steht mittig zwischen der ersten und der letzten darunter.
    const mitte = (bloecke[0].mitte + (breite - letzter.breite + letzter.mitte)) / 2;
    return {
      breite, mitte, hoehe: Math.max(...bloecke.map((b) => b.hoehe)),
      setze: (x, y) => {
        let links = x;
        for (const b of bloecke) {
          b.setze(links, y);
          links += b.breite + neben;
        }
      },
    };
  }

  block(id: string, tiefe: number): Block {
    const karte = this.karten.get(id)!;
    const kinder = this.baum.kinder.get(id) ?? [];
    if (kinder.length === 0) {
      return { breite: karte.breite, hoehe: karte.hoehe, mitte: karte.breite / 2, setze: (x, y) => this.lage.set(id, { x, y }) };
    }
    const unten = this.kinderBlock(kinder, tiefe);
    const links = Math.min(0, unten.mitte - karte.breite / 2);
    const rechts = Math.max(unten.breite, unten.mitte + karte.breite / 2);
    return {
      breite: rechts - links, hoehe: karte.hoehe + this.abstand.ebene + unten.hoehe, mitte: unten.mitte - links,
      setze: (x, y) => {
        this.lage.set(id, { x: x - links + unten.mitte - karte.breite / 2, y });
        unten.setze(x - links, y + karte.hoehe + this.abstand.ebene);
      },
    };
  }

  private kinderBlock(kinder: string[], tiefe: number): Block {
    const blaetter = kinder.filter((k) => !(this.baum.kinder.get(k) ?? []).length);
    const reiheBis = tiefe === 0 ? this.variante.reiheBis : 1;
    if (blaetter.length > reiheBis) {
      const stapel = this.stapel(blaetter, blaetter.length === kinder.length);
      if (blaetter.length === kinder.length) return stapel;
      return this.reihe([...kinder.filter((k) => !blaetter.includes(k)).map((k) => this.untergeordnet(k, tiefe)), stapel]);
    }
    return this.reihe(kinder.map((k) => this.untergeordnet(k, tiefe)));
  }

  private untergeordnet(id: string, tiefe: number): Block {
    this.merkeSeiten(id, ['UNTEN', 'OBEN']);
    return this.block(id, tiefe + 1);
  }

  /** Alle Bäume nebeneinander, Lose in Zeilen darunter; `nebenan` steht rechts neben der ersten Wurzel. */
  alles(nebenan: string[], lose: string[], zielBreite: number): { breite: number; hoehe: number } {
    const { neben, stapel, ebene } = this.abstand;
    let breite = 0;
    let hoehe = 0;
    if (this.baum.wurzeln.length) {
      const wald = this.reihe(this.baum.wurzeln.map((id) => this.block(id, 0)));
      wald.setze(0, 0);
      breite = wald.breite;
      hoehe = wald.hoehe;
      const wurzel = this.baum.wurzeln[this.baum.wurzeln.length - 1];
      let rechts = this.lage.get(wurzel)!.x + this.karten.get(wurzel)!.breite + neben;
      for (const id of nebenan) {
        const karte = this.karten.get(id)!;
        this.lage.set(id, { x: rechts, y: 0 });
        breite = Math.max(breite, rechts + karte.breite);
        rechts += karte.breite + neben;
      }
    }
    if (lose.length) {
      const zeilenBreite = Math.max(breite, zielBreite);
      let x = 0;
      let y = hoehe ? hoehe + ebene : 0;
      let zeilenHoehe = 0;
      for (const id of lose) {
        const karte = this.karten.get(id)!;
        if (x > 0 && x + karte.breite > zeilenBreite) {
          x = 0;
          y += zeilenHoehe + stapel;
          zeilenHoehe = 0;
        }
        this.lage.set(id, { x, y });
        breite = Math.max(breite, x + karte.breite);
        zeilenHoehe = Math.max(zeilenHoehe, karte.hoehe);
        x += karte.breite + neben;
      }
      hoehe = y + zeilenHoehe;
    }
    return { breite, hoehe };
  }
}

export function baumAnordnen(karten: readonly Karte[], verbindungen: readonly Verbindung[], flaeche: Rechteck, hoechstFaktor: number): BaumErgebnis {
  const baum = baueBaum(karten, verbindungen);
  const jeId = new Map(karten.map((k) => [k.id, k]));
  const h = median(karten.map((k) => k.hoehe));
  const abstand: Abstaende = { neben: h * 0.45, ebene: h * 0.75, stapel: h * 0.25, schiene: h * 0.4 };
  // Lose Karten in der Höhe der letzten Wurzel gehören daneben, etwa eine zweite Geschäftsführung.
  const wurzel = baum.wurzeln.length ? jeId.get(baum.wurzeln[baum.wurzeln.length - 1])! : null;
  const nebenan = wurzel ? baum.lose.filter((id) => Math.abs(jeId.get(id)!.y - wurzel.y) < wurzel.hoehe / 2) : [];
  const lose = baum.lose.filter((id) => !nebenan.includes(id));

  let bestes: { layout: Layout; breite: number; hoehe: number; faktor: number } | null = null;
  // Für lose Karten: wie breit eine Zeile werden darf, einmal knapp und einmal weit.
  for (const zielBreite of lose.length > 1 ? [1, 1.5, 2.2, 3].map((n) => flaeche.breite * n) : [flaeche.breite]) {
    for (const variante of baum.wurzeln.length ? VARIANTEN : VARIANTEN.slice(0, 1)) {
      const layout = new Layout(jeId, baum, variante, abstand);
      const { breite, hoehe } = layout.alles(nebenan, lose, zielBreite);
      const faktor = Math.min(hoechstFaktor, flaeche.breite / breite, flaeche.hoehe / hoehe);
      if (!bestes || faktor > bestes.faktor * 1.02) bestes = { layout, breite, hoehe, faktor };
    }
  }
  const { layout, breite, hoehe } = bestes!;
  // Knapp kleiner als nötig, damit ein zweites Ordnen nicht noch einmal verkleinert.
  const faktor = bestes!.faktor < 1 ? bestes!.faktor * 0.995 : bestes!.faktor;
  const vx = flaeche.x + (flaeche.breite - breite * faktor) / 2;
  const restHoehe = flaeche.hoehe - hoehe * faktor;
  const vy = flaeche.y + Math.min(restHoehe / 2, flaeche.hoehe * 0.05);
  const lage = new Map<string, Rechteck>();
  for (const [id, p] of layout.lage) {
    const karte = jeId.get(id)!;
    lage.set(id, { x: vx + p.x * faktor, y: vy + p.y * faktor, breite: karte.breite * faktor, hoehe: karte.hoehe * faktor });
  }
  return { lage, seiten: layout.seiten, reihenfolge: baum.reihenfolge, nachkommen: baum.nachkommen, faktor };
}
