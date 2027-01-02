import { describe, expect, it } from 'vitest';
import { beleg } from '../belegTestdaten';
import { feldFehler, hindernis, pruefAnfrage, pruefFormular, mitBetraegen, mitLieferant, mitMwstSatz, mitNetto } from './pruefFormular';

const bon = beleg({
    id: 3, dokumentTyp: 'BELEG', belegKategorie: 'KASSE_AUSGABE', zahlungsart: 'Bar', betragBrutto: 23.8, betragNetto: 20, mwstSatz: 19,
    belegDatum: '2026-12-20', lieferantId: null, lieferantName: null,
});
const rechnung = beleg({
    id: 4, dokumentTyp: 'RECHNUNG', belegKategorie: 'BANK', zahlungsart: 'Überweisung', betragBrutto: 119, belegDatum: '2026-12-10', lieferantId: 8, sachkontoId: 55,
});

describe('pruefFormular', () => {
    it('übernimmt den Vorschlag fürs Konto, solange noch keins gewählt ist', () => {
        const f = pruefFormular(beleg({ ...bon, vorschlagSachkonto: { id: 12, bezeichnung: 'Werkzeug', quelle: 'HISTORIE' } }));
        expect(f.sachkontoId).toBe(12);
        expect(f.weg).toBe('BAR');
        expect(f.bezahltAm).toBe('2026-12-20');
    });
    it('ein gespeichertes Konto geht vor, ein geprüfter Beleg bekommt keins untergeschoben', () => {
        const vorschlagSachkonto = { id: 12, bezeichnung: 'Werkzeug', quelle: 'KI' as const };
        expect(pruefFormular(beleg({ ...bon, sachkontoId: 9, vorschlagSachkonto })).sachkontoId).toBe(9);
        expect(pruefFormular(beleg({ ...bon, status: 'VALIDIERT', vorschlagSachkonto })).sachkontoId).toBeNull();
    });
    it('zeigt eine vorhandene Zuordnung', () => {
        const f = pruefFormular(beleg({ ...bon, zuordnung: { projektId: 5, projektName: 'Musterhaus', kostenstelleId: null, kostenstelleName: null, anzahl: 1 } }));
        expect(f.kosten).toEqual({ art: 'projekt', id: 5, name: 'Musterhaus' });
    });
});

describe('Lieferant wählen', () => {
    const offen = beleg({ ...rechnung, zahlungsart: null, lieferantId: null });
    const f = pruefFormular(offen);
    const vorkasse = { id: 9, lieferantenname: 'Stahlhandel Muster', vorauskasse: true };
    const normal = { id: 8, lieferantenname: 'Baustoffe Muster', vorauskasse: false };
    it('zahlst du dort im Voraus, steht bezahlt vorn; beim Wechsel zurück wieder offen', () => {
        const mitVorkasse = mitLieferant(offen, f, vorkasse);
        expect(mitVorkasse).toMatchObject({ lieferantId: 9, lieferantName: 'Stahlhandel Muster', weg: 'BANK', zahlstandGrund: 'VORAUSKASSE' });
        expect(mitLieferant(offen, mitVorkasse, normal)).toMatchObject({ lieferantId: 8, weg: 'OFFEN', zahlstandGrund: null });
    });
    it('eine eigene Wahl und ein bekannter Zahlstand bleiben stehen', () => {
        expect(mitLieferant(offen, { ...f, weg: 'OFFEN', wegGewaehlt: true }, vorkasse)).toMatchObject({ lieferantId: 9, weg: 'OFFEN', zahlstandGrund: null });
        const gespeichert = beleg({ ...offen, eingangsrechnungBezahlt: false });
        expect(mitLieferant(gespeichert, pruefFormular(gespeichert), vorkasse)).toMatchObject({ weg: 'OFFEN', zahlstandGrund: null });
    });
    it('eine Gutschrift zahlt niemand im Voraus', () => {
        const g = beleg({ ...offen, dokumentTyp: 'GUTSCHRIFT' });
        expect(mitLieferant(g, pruefFormular(g), vorkasse)).toMatchObject({ weg: 'OFFEN', zahlstandGrund: null });
    });
    it('merkt sich, wenn offen bleibt, ob im Voraus bezahlt wird', () => {
        expect(f.zahlstandUnklar).toBe(false);
        expect(mitLieferant(offen, f, normal).zahlstandUnklar).toBe(false);
        expect(mitLieferant(offen, f, { id: 9, lieferantenname: 'Stahlhandel Muster' }).zahlstandUnklar).toBe(true);
        const geprueft = beleg({ ...offen, status: 'VALIDIERT' });
        expect(mitLieferant(geprueft, pruefFormular(geprueft), vorkasse)).toMatchObject({ weg: 'OFFEN', zahlstandUnklar: true });
        expect(mitLieferant(offen, { ...f, wegGewaehlt: true }, vorkasse).zahlstandUnklar).toBe(false);
    });
    it('„laut Rechnung bezahlt“ hängt nicht am Lieferanten', () => {
        const b = beleg({ ...offen, zahlstandVorschlag: { bezahlt: true, grund: 'LAUT_RECHNUNG' } });
        expect(mitLieferant(b, pruefFormular(b), normal)).toMatchObject({ weg: 'BANK', zahlstandGrund: 'LAUT_RECHNUNG' });
    });
});

describe('Bareinnahme', () => {
    const einnahme = beleg({ ...bon, belegKategorie: 'KASSE_EINNAHME', status: 'VALIDIERT', beschreibung: 'Anzahlung' });
    it('bleibt immer bar: keine andere Zahlungsart, keine andere Art', () => {
        const anfrage = pruefAnfrage(einnahme, { ...pruefFormular(einnahme), weg: 'KARTE', art: 'LIEFERSCHEIN', beschreibung: 'Restzahlung' }, true);
        expect(anfrage).toMatchObject({ belegKategorie: 'KASSE_EINNAHME', zahlungsart: 'Bar', beschreibung: 'Restzahlung' });
        expect(anfrage).not.toHaveProperty('dokumentTyp');
        expect(anfrage).not.toHaveProperty('zahlungsstatus');
    });
});

describe('hindernis', () => {
    const f = pruefFormular(bon);
    it('fragt der Reihe nach das Fehlende ab', () => {
        expect(hindernis(bon, { ...f, betragBrutto: '' })).toBe('Der Betrag fehlt noch.');
        expect(hindernis(bon, { ...f, belegDatum: '' })).toBe('Das Datum fehlt noch.');
        expect(hindernis(bon, f)).toBe('Bar bezahlt: Wähl noch aus, wofür das war.');
        expect(hindernis(bon, { ...f, sachkontoId: 1 })).toBeNull();
    });
    it('ein Kassenbon ist immer bezahlt', () => {
        expect(hindernis(bon, { ...f, weg: null })).toBe('Ein Kassenbon ist immer schon bezahlt. Wähl aus, womit.');
    });
    it('eine Rechnung braucht einen Lieferanten', () => {
        const r = pruefFormular(rechnung);
        expect(hindernis(rechnung, r)).toBeNull();
        expect(hindernis(rechnung, { ...r, lieferantId: 0 })).toBe('Klär zuerst, von wem die Rechnung ist.');
    });
    it('„Anders“ braucht die genaue Zahlungsart', () => {
        expect(hindernis(rechnung, { ...pruefFormular(rechnung), weg: 'ANDERS', andereArt: '' })).toBe('Wähl aus, womit bezahlt wurde.');
    });
    it('ein Lieferschein geht auch ohne Betrag', () => {
        const l = beleg({ ...rechnung, dokumentTyp: 'LIEFERSCHEIN', betragBrutto: null });
        expect(hindernis(l, pruefFormular(l))).toBeNull();
    });
    it('eine Bareinnahme braucht kein Konto', () => {
        const e = beleg({ ...bon, belegKategorie: 'KASSE_EINNAHME' });
        expect(hindernis(e, pruefFormular(e))).toBeNull();
    });
    it('ungültige Zahlen bleiben gesperrt', () => {
        expect(hindernis(bon, { ...f, sachkontoId: 1, betragNetto: '1,234' })).toContain('Netto');
    });
});

describe('feldFehler', () => {
    const f = pruefFormular(bon);
    it('nennt eine ungültige Zahl am passenden Feld', () => {
        expect(feldFehler(bon, f)).toEqual({});
        expect(Object.keys(feldFehler(bon, { ...f, betragBrutto: '12,345', mwstSatz: '190' }))).toEqual(['betragBrutto', 'mwstSatz']);
    });
    it('sagt, dass gespeichertes Datum und Beträge nur ersetzt werden können', () => {
        expect(feldFehler(bon, { ...f, belegDatum: '', betragNetto: ' ' })).toEqual({
            belegDatum: 'Das Datum lässt sich ersetzen, aber nicht entfernen.',
            betragNetto: 'Der Nettobetrag lässt sich ersetzen, aber nicht entfernen.',
        });
        expect(hindernis(bon, { ...f, sachkontoId: 1, betragNetto: '' })).toBe('Der Nettobetrag lässt sich ersetzen, aber nicht entfernen.');
        const lieferschein = beleg({ ...rechnung, dokumentTyp: 'LIEFERSCHEIN' });
        expect(hindernis(lieferschein, { ...pruefFormular(lieferschein), belegDatum: '' })).toBe('Das Datum lässt sich ersetzen, aber nicht entfernen.');
    });
    it('ein nie gespeicherter Wert darf leer bleiben', () => {
        const leer = beleg({ ...bon, belegDatum: null, betragBrutto: null, betragNetto: null, mwstSatz: null });
        expect(feldFehler(leer, pruefFormular(leer))).toEqual({});
    });
});

describe('Fest gebuchte Barausgabe', () => {
    const fest = beleg({ ...bon, festgeschrieben: true, status: 'VALIDIERT', sachkontoId: 4 });
    it('verliert ihr Konto nicht, die Notiz geht auch ohne altes Konto', () => {
        expect(hindernis(fest, { ...pruefFormular(fest), sachkontoId: null })).toBe('Bar bezahlt: Wähl noch aus, wofür das war.');
        const ohneKonto = beleg({ ...fest, sachkontoId: null });
        expect(hindernis(ohneKonto, { ...pruefFormular(ohneKonto), notiz: 'neu' })).toBeNull();
    });
});

describe('pruefAnfrage', () => {
    it('schickt geleerte Texte als leeren Text, nie gefüllte gar nicht', () => {
        const b = beleg({ ...bon, belegNummer: 'A-1', beschreibung: 'Dübel', notiz: 'alt' });
        expect(pruefAnfrage(b, { ...pruefFormular(b), belegNummer: '', beschreibung: ' ', notiz: '' }, true)).toMatchObject({ belegNummer: '', beschreibung: '', notiz: '' });
        const leer = beleg({ ...bon, belegNummer: null, beschreibung: null, notiz: null });
        expect(pruefAnfrage(leer, pruefFormular(leer), true)).toMatchObject({ belegNummer: null, beschreibung: null, notiz: null });
    });
    it('schickt ein geleertes Konto als 0', () => {
        const b = beleg({ ...bon, sachkontoId: 9 });
        expect(pruefAnfrage(b, { ...pruefFormular(b), sachkontoId: null }, false)).toMatchObject({ sachkontoId: 0 });
        expect(pruefAnfrage(bon, pruefFormular(bon), false)).toMatchObject({ sachkontoId: null });
    });
    it('Barausgabe: Konto und nur eine geänderte Zuordnung gehen mit', () => {
        const f = { ...pruefFormular(bon), sachkontoId: 1 };
        const ohne = pruefAnfrage(bon, f, true);
        expect(ohne).toMatchObject({ status: 'VALIDIERT', zahlungsart: 'Bar', zahlungsstatus: 'BEZAHLT', sachkontoId: 1, betragBrutto: 23.8 });
        expect(ohne).not.toHaveProperty('kostenZuordnung');
        expect(pruefAnfrage(bon, { ...f, kosten: { art: 'projekt', id: 5, name: 'Musterhaus' }, kostenGeaendert: true }, true)).toMatchObject({ kostenZuordnung: { projektId: 5 } });
        expect(pruefAnfrage(bon, { ...f, kosten: { art: 'kostenstelle', id: 2, name: 'Büro' }, kostenGeaendert: true }, true)).toMatchObject({ kostenZuordnung: { kostenstelleId: 2 } });
        expect(pruefAnfrage(bon, { ...f, kosten: null, kostenGeaendert: true }, true)).toMatchObject({ kostenZuordnung: {} });
    });
    it('ohne Bargeld bleibt das gespeicherte Konto stehen und keine Zuordnung geht mit', () => {
        const f = { ...pruefFormular(rechnung), sachkontoId: 99, kosten: null, kostenGeaendert: true };
        const a = pruefAnfrage(rechnung, f, true);
        expect(a).toMatchObject({ sachkontoId: 55, zahlungsart: 'Überweisung' });
        expect(a).not.toHaveProperty('kostenZuordnung');
    });
    it('schickt die Art nur, wenn sie anders gespeichert ist', () => {
        expect(pruefAnfrage(rechnung, pruefFormular(rechnung), true)).not.toHaveProperty('dokumentTyp');
        expect(pruefAnfrage(rechnung, { ...pruefFormular(rechnung), art: 'BELEG', weg: 'KARTE' }, true)).toMatchObject({ dokumentTyp: 'BELEG' });
        const ohneArt = beleg({ ...bon, dokumentTyp: null });
        expect(pruefAnfrage(ohneArt, pruefFormular(ohneArt), true)).toMatchObject({ dokumentTyp: 'BELEG' });
    });
    it('Zwischenspeichern schickt keinen Stand', () => {
        expect(pruefAnfrage(bon, pruefFormular(bon), false)).not.toHaveProperty('status');
    });
    it('Fest gebucht: nur Konto und Notiz ändern sich', () => {
        const fest = beleg({ ...bon, festgeschrieben: true, status: 'VALIDIERT', dokumentTyp: null, notiz: null });
        const a = pruefAnfrage(fest, { ...pruefFormular(fest), notiz: 'geprüft', sachkontoId: 4, art: 'RECHNUNG' }, true);
        expect(a).toMatchObject({ notiz: 'geprüft', sachkontoId: 4 });
        expect(a).not.toHaveProperty('dokumentTyp');
        expect(a).not.toHaveProperty('status');
        expect(a).not.toHaveProperty('zahlungsstatus');
    });
});

describe('Datum', () => {
    it('ist Pflicht, sobald Bargeld bewegt wird, auch wenn die Belegart sonst keins braucht', () => {
        const einlage = beleg({ ...bon, belegKategorie: 'PRIVATEINLAGE', dokumentTyp: 'LIEFERSCHEIN', belegDatum: null });
        expect(hindernis(einlage, pruefFormular(einlage))).toBe('Das Datum fehlt noch.');
        const lieferschein = beleg({ ...rechnung, dokumentTyp: 'LIEFERSCHEIN', belegDatum: null });
        expect(hindernis(lieferschein, pruefFormular(lieferschein))).toBeNull();
    });
});

describe('Zahlstand', () => {
    const geprueft = beleg({ ...rechnung, status: 'VALIDIERT', sachkontoId: null });
    const anfrage = (b: typeof geprueft, teil = {}) => pruefAnfrage(b, { ...pruefFormular(b), ...teil }, true);

    it('bleibt bei geprüften Belegen unerwähnt, solange ihn niemand anfasst', () => {
        // Der Server weiß evtl. mehr als das Fenster, zum Beispiel weil die Bank inzwischen bezahlt hat.
        expect(anfrage(geprueft, { notiz: 'Garantie' })).not.toHaveProperty('zahlungsstatus');
        expect(anfrage(geprueft, { notiz: 'Garantie' })).not.toHaveProperty('bezahltAm');
        expect(anfrage(geprueft, { notiz: 'Garantie' })).toMatchObject({ zahlungsart: 'Überweisung' });
    });
    it('geht mit, sobald Zahlweg, Datum oder die Rechnung selbst geändert wird', () => {
        expect(anfrage(geprueft, { weg: 'BANK' })).toMatchObject({ zahlungsstatus: 'BEZAHLT' });
        const bezahlt = beleg({ ...geprueft, eingangsrechnungBezahlt: true, eingangsrechnungBezahltAm: '2026-12-15' });
        expect(anfrage(bezahlt, { weg: 'OFFEN', wegGewaehlt: true })).toMatchObject({ zahlungsstatus: 'OFFEN' });
        expect(anfrage(bezahlt, { bezahltAm: '2026-12-16' })).toMatchObject({ zahlungsstatus: 'BEZAHLT', bezahltAm: '2026-12-16' });
        expect(anfrage(bezahlt, { lieferantId: 9 })).toMatchObject({ zahlungsstatus: 'BEZAHLT', bezahltAm: '2026-12-15' });
        expect(anfrage(bezahlt, { belegNummer: 'NEU' })).toMatchObject({ zahlungsstatus: 'BEZAHLT' });
    });
    it('nimmt das Zahldatum der vorhandenen Rechnung und behauptet keins, wenn es fehlt', () => {
        const mit = (bezahltAm: string | null, bezahlt = true) => pruefFormular(beleg({ ...geprueft, vorhandenesDokument: { dokumentTyp: 'RECHNUNG', dokumentNummer: 'RE-1', bezahlt, bezahltAm, offenWeil: null } })).bezahltAm;
        expect(mit('2026-12-18')).toBe('2026-12-18');
        expect(mit(null)).toBe('');
        expect(mit(null, false)).toBe('2026-12-10');
        expect(pruefFormular(beleg({ ...geprueft, eingangsrechnungBezahlt: true, eingangsrechnungBezahltAm: null })).bezahltAm).toBe('');
    });
    it('schickt ohne bekanntes Zahldatum die übliche Vorbelegung, sobald sich die Rechnung ändert', () => {
        const ohneDatum = beleg({ ...geprueft, eingangsrechnungBezahlt: true, eingangsrechnungBezahltAm: null });
        expect(anfrage(ohneDatum, { lieferantId: 9 })).toMatchObject({ zahlungsstatus: 'BEZAHLT', bezahltAm: '2026-12-10' });
    });
    it('ein nur vorbelegtes „Noch nicht“ geht nicht als Wahl mit, ein angeklicktes schon', () => {
        // Der Server weiß evtl. mehr, zum Beispiel dass der Lieferant im Voraus bezahlt wird.
        for (const b of [rechnung, geprueft]) {
            expect(anfrage(b, { lieferantId: 9 })).not.toHaveProperty('zahlungsstatus');
            expect(anfrage(b, { lieferantId: 9 })).not.toHaveProperty('bezahltAm');
            expect(anfrage(b, { lieferantId: 9, wegGewaehlt: true })).toMatchObject({ zahlungsstatus: 'OFFEN', bezahltAm: null });
        }
    });
    it('ein gespeichertes „Noch nicht“ zählt als Wahl, ein vorbelegtes „bezahlt“ geht mit', () => {
        expect(anfrage(beleg({ ...rechnung, eingangsrechnungBezahlt: false }))).toMatchObject({ zahlungsstatus: 'OFFEN' });
        expect(anfrage(beleg({ ...rechnung, zahlstandVorschlag: { bezahlt: true, grund: 'LAUT_RECHNUNG' } }))).toMatchObject({ zahlungsstatus: 'BEZAHLT' });
    });
    it('muss nicht noch einmal gewählt werden, wenn die Rechnung schon als bezahlt eingetragen ist', () => {
        const hinterher = beleg({ ...geprueft, zahlungsart: 'Rechnung', eingangsrechnungBezahlt: true });
        expect(pruefFormular(hinterher).weg).toBeNull();
        expect(hindernis(hinterher, pruefFormular(hinterher))).toBeNull();
        const doppelt = beleg({ ...rechnung, zahlungsart: 'Rechnung', belegNummer: 'RE-1', vorhandenesDokument: { dokumentTyp: 'RECHNUNG', dokumentNummer: 'RE-1', bezahlt: true, offenWeil: null } });
        expect(hindernis(doppelt, pruefFormular(doppelt))).toBeNull();
        expect(pruefAnfrage(doppelt, pruefFormular(doppelt), true)).not.toHaveProperty('zahlungsstatus');
        expect(hindernis(doppelt, { ...pruefFormular(doppelt), belegNummer: 'RE-2' })).toBe('Wähl aus, womit bezahlt wurde.');
    });
});

describe('mitMwstSatz', () => {
    it('setzt den Satz und rechnet das Netto aus', () => {
        expect(mitMwstSatz({ ...pruefFormular(bon), betragBrutto: '107' }, 7)).toMatchObject({ mwstSatz: '7', betragNetto: '100' });
    });
    it('ohne gültigen Betrag ändert sich nur der Satz', () => {
        expect(mitMwstSatz({ ...pruefFormular(bon), betragBrutto: '', betragNetto: '20' }, 7)).toMatchObject({ mwstSatz: '7', betragNetto: '20' });
    });
});

describe('mitBetraegen: das Netto rechnet mit wie auf dem Server', () => {
    const start = pruefFormular(bon);
    const netto = (b: typeof bon, teile: Parameters<typeof mitBetraegen>[2][], f = pruefFormular(b)) =>
        teile.reduce((alt, teil) => mitBetraegen(b, alt, teil), f).betragNetto;

    it('folgt Betrag und getipptem Satz und kehrt mit dem alten Betrag zurück', () => {
        expect(netto(bon, [{ betragBrutto: '238' }])).toBe('200');
        expect(netto(bon, [{ betragBrutto: '107' }, { mwstSatz: '7' }])).toBe('100');
        expect(netto(bon, [{ betragBrutto: '238' }, { betragBrutto: '23,8' }])).toBe('20');
        expect(netto(bon, [{ betragBrutto: '-119' }])).toBe('-100');
    });
    it('bleibt bei einem unfertigen Betrag stehen', () => {
        expect(netto(bon, [{ betragBrutto: '238' }, { betragBrutto: '238,' }])).toBe('200');
        expect(netto(bon, [{ betragBrutto: '' }])).toBe('20');
    });
    it('ein von Hand geändertes Netto bleibt, auch über kleine Zwischenstände beim Tippen', () => {
        const vonHand = mitNetto(start, '90');
        expect(netto(bon, [{ betragBrutto: '1' }, { betragBrutto: '120' }], vonHand)).toBe('90');
        expect(netto(bon, [{ betragBrutto: '50' }], vonHand)).toBe('42,02');
    });
    it('gemischte Steuer bleibt nur auf hochgeladenen Belegen', () => {
        const gemischt = { ...bon, betragBrutto: 100, betragNetto: 88, quelle: 'SCAN' as const };
        expect(netto(gemischt, [{ betragBrutto: '120' }])).toBe('88');
        expect(netto({ ...gemischt, quelle: 'QUITTUNG' }, [{ betragBrutto: '119' }])).toBe('100');
        expect(netto({ ...gemischt, betragNetto: 84.02 }, [{ betragBrutto: '119' }])).toBe('100');
    });
    it('ein Satz-Knopf gibt das Netto wieder frei', () => {
        expect(netto(bon, [{ betragBrutto: '107' }], mitMwstSatz(mitNetto(start, '19'), 7))).toBe('100');
    });
});
