import { describe, expect, it } from 'vitest';
import type { DokumentTypOption, EmailTemplate } from './typen';
import { dokumenttypenFuerFormular, filtereVorlagen, gruppiereVorlagen } from './vorlagenFilter';

// DSGVO: nur Dummy-Daten.
function vorlage(teil: Partial<EmailTemplate>): EmailTemplate {
  return { id: 1, dokumentTyp: 'RECHNUNG', name: 'Rechnung', subjectTemplate: '', htmlBody: '', ...teil };
}

const OPTIONEN: DokumentTypOption[] = [
  { value: 'RECHNUNG', label: 'Rechnung', kategorie: 'DOKUMENT', kategorieLabel: 'Dokumente' },
  { value: 'MAHNUNG', label: 'Mahnung', kategorie: 'MAHNWESEN', kategorieLabel: 'Mahnwesen' },
  { value: 'ANFRAGE', label: 'Anfrage', kategorie: 'WEBSITE', kategorieLabel: 'Webseite & Anfragen' },
];
const label = (wert: string) => OPTIONEN.find((o) => o.value === wert)?.label ?? wert;
const kategorie = (wert: string) => OPTIONEN.find((o) => o.value === wert)?.kategorie ?? 'SYSTEM';

describe('filtereVorlagen', () => {
  const liste = [
    vorlage({ id: 1, name: 'Schlussrechnung', dokumentTyp: 'RECHNUNG', htmlBody: '<p>Danke</p>' }),
    vorlage({ id: 2, name: 'Erinnerung', dokumentTyp: 'MAHNUNG', htmlBody: '<p>Bitte zahlen, Max Mustermann</p>' }),
  ];

  it('liefert ohne Suche alles', () => {
    expect(filtereVorlagen(liste, '   ', label)).toBe(liste);
  });

  it('sucht im Namen, im Dokumenttyp und im Text, ohne Groß/klein', () => {
    expect(filtereVorlagen(liste, 'SCHLUSS', label).map((v) => v.id)).toEqual([1]);
    expect(filtereVorlagen(liste, 'mahnung', label).map((v) => v.id)).toEqual([2]);
    expect(filtereVorlagen(liste, 'mustermann', label).map((v) => v.id)).toEqual([2]);
  });

  it('sucht nicht in HTML-Tags', () => {
    expect(filtereVorlagen(liste, '<p>', label)).toEqual([]);
  });
});

describe('gruppiereVorlagen', () => {
  it('ordnet nach Kategorie und innerhalb nach Name', () => {
    const gruppen = gruppiereVorlagen(
      [
        vorlage({ id: 1, name: 'Zahlung', dokumentTyp: 'RECHNUNG' }),
        vorlage({ id: 2, name: 'Angebot', dokumentTyp: 'RECHNUNG' }),
        vorlage({ id: 3, name: 'Mahnung 1', dokumentTyp: 'MAHNUNG' }),
        vorlage({ id: 4, name: 'Sonstiges', dokumentTyp: 'UNBEKANNT' }),
        vorlage({ id: 5, name: 'Eigene', dokumentTyp: 'RECHNUNG', kategorie: 'WEBSITE' }),
      ],
      kategorie
    );
    expect([...gruppen.keys()]).toEqual(['DOKUMENT', 'MAHNWESEN', 'WEBSITE', 'SYSTEM']);
    expect(gruppen.get('DOKUMENT')?.map((v) => v.id)).toEqual([2, 1]);
    expect(gruppen.get('MAHNWESEN')?.map((v) => v.id)).toEqual([3]);
    expect(gruppen.get('WEBSITE')?.map((v) => v.id)).toEqual([5]);
    expect(gruppen.get('SYSTEM')?.map((v) => v.id)).toEqual([4]);
  });
});

describe('dokumenttypenFuerFormular', () => {
  const frei = OPTIONEN.slice(1);

  it('bietet beim Bearbeiten alle Dokumenttypen an', () => {
    expect(dokumenttypenFuerFormular(vorlage({ id: 7 }), OPTIONEN, frei, label, kategorie)).toBe(OPTIONEN);
  });

  it('bietet bei einer neuen Vorlage nur freie Typen an', () => {
    const neu = vorlage({ id: undefined, dokumentTyp: 'MAHNUNG' });
    expect(dokumenttypenFuerFormular(neu, OPTIONEN, frei, label, kategorie)).toEqual(frei);
  });

  it('hängt den gewählten, schon belegten Typ einer neuen Vorlage an', () => {
    const neu = vorlage({ id: undefined, dokumentTyp: 'RECHNUNG' });
    expect(dokumenttypenFuerFormular(neu, OPTIONEN, frei, label, kategorie)).toEqual([
      ...frei,
      { value: 'RECHNUNG', label: 'Rechnung', kategorie: 'DOKUMENT', kategorieLabel: 'Dokumente' },
    ]);
  });
});
