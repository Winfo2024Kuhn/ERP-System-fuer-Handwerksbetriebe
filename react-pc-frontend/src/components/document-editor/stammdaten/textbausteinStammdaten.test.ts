import { describe, it, expect } from 'vitest';
import { TEST_KATALOG } from '../../textbaustein/__tests__/testdaten';
import { entwurfFuerStammdaten, fehlendePlatzhalter } from './textbausteinStammdaten';
import type { TextbausteinApiDto } from '../types';

const ORIGINAL: TextbausteinApiDto = {
    id: 4,
    name: 'Statik',
    typ: 'FREITEXT',
    beschreibung: 'Hinweis zur Statik',
    html: '<p>{{Anrede}} {{KUNDENNAME}}, zahlbar bis {{ZAHLUNGSZIEL}}.</p>',
    dokumenttypen: ['Angebot', 'Auftragsbestätigung'],
    sortOrder: 7,
};

describe('fehlendePlatzhalter', () => {
    it('nennt die Platzhalter des Originals, die im Dokumenttext nicht mehr stehen', () => {
        const dokument = '<p>Sehr geehrter Herr Max Mustermann, zahlbar bis {{ZAHLUNGSZIEL}}.</p>';
        expect(fehlendePlatzhalter(ORIGINAL.html, dokument, TEST_KATALOG)).toEqual(['Anrede', 'Kundenname']);
    });

    it('ist leer ohne Original oder wenn alle Platzhalter noch stehen', () => {
        expect(fehlendePlatzhalter(undefined, '<p>x</p>', TEST_KATALOG)).toEqual([]);
        expect(fehlendePlatzhalter('<p>{{kundenname}}</p>', '<p>{{KUNDENNAME}}</p>', TEST_KATALOG)).toEqual([]);
    });

    it('nennt unbekannte Kürzel mit ihrem Kürzel', () => {
        expect(fehlendePlatzhalter('<p>{{Baustelle}}</p>', '<p>Musterstraße</p>', TEST_KATALOG)).toEqual(['{{Baustelle}}']);
    });
});

describe('entwurfFuerStammdaten', () => {
    const html = '<p>Neuer Text</p>';

    it('„ändern“ behält Name, Dokumentarten, Typ, Beschreibung und Reihenfolge des Originals', () => {
        expect(entwurfFuerStammdaten('aendern', { html, original: ORIGINAL, dokumentart: 'Rechnung' })).toEqual({
            id: 4,
            name: 'Statik',
            html,
            dokumenttypen: ['Angebot', 'Auftragsbestätigung'],
            typ: 'FREITEXT',
            beschreibung: 'Hinweis zur Statik',
            sortOrder: 7,
        });
    });

    it('„neu“ schlägt „Name (Kopie)“ und die aktuelle Dokumentart vor', () => {
        expect(entwurfFuerStammdaten('neu', { html, original: ORIGINAL, dokumentart: 'Rechnung' })).toEqual({
            id: null,
            name: 'Statik (Kopie)',
            html,
            dokumenttypen: ['Rechnung'],
            typ: 'FREITEXT',
            beschreibung: 'Hinweis zur Statik',
            sortOrder: null,
        });
    });

    it('„neu“ ohne Original startet mit leerem Namen', () => {
        expect(entwurfFuerStammdaten('neu', { html, dokumentart: 'Angebot' })).toMatchObject({
            id: null, name: '', dokumenttypen: ['Angebot'], typ: 'FREITEXT', beschreibung: null,
        });
    });
});
