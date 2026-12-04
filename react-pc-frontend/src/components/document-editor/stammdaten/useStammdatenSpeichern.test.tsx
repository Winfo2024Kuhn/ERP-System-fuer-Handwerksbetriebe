/**
 * Verdrahtung „In Stammdaten speichern“ im Dokumenteditor.
 * DSGVO: nur Dummy-Daten.
 */
import { describe, expect, it, vi } from 'vitest';
import { act, renderHook } from '@testing-library/react';
import { useState } from 'react';
import type { ReactNode } from 'react';
import { ToastProvider } from '../../ui/toast';
import { useStammdatenSpeichern } from './useStammdatenSpeichern';
import type { AenderungsAuftrag, DokumentStand } from '../useDokumentVerlauf';
import type { DocBlock, LeistungApiDto, TextbausteinApiDto } from '../types';

const LEISTUNG: LeistungApiDto = { id: 7, name: 'Geländer montieren', description: '<p>Montage</p>', price: 100, unit: { name: 'STUECK', anzeigename: 'Stk' }, folderId: 12 };
const TEXTBAUSTEIN: TextbausteinApiDto = { id: 4, name: 'Statik', typ: 'FREITEXT', html: '<p>Statik</p>', dokumenttypen: ['Angebot'] };

const startBloecke = (): DocBlock[] => [
    { id: 'L', type: 'SERVICE', title: 'Geländer montieren, V4A', description: '<p>Montage</p>', price: 120, quantity: 1, unit: 'Stk', leistungId: 7 },
    { id: 'A', type: 'SECTION_HEADER', sectionLabel: 'Treppe', children: [
        { id: 'T', type: 'TEXT', content: '<p>Statik geändert</p>', textbausteinId: 4 },
        { id: 'T2', type: 'TEXT', content: '<p>Ohne Ursprung</p>' },
    ] },
    { id: 'V', type: 'TEXT', content: '<p>Vortext</p>', textbausteinId: 4, textbausteinRolle: 'VOR' },
];

function richteEin(isLocked = false) {
    const aendern = vi.fn<(auftrag: AenderungsAuftrag) => boolean>();
    const wrapper = ({ children }: { children: ReactNode }) => <ToastProvider>{children}</ToastProvider>;
    const ergebnis = renderHook(() => {
        const [blocks, setBlocks] = useState(startBloecke);
        const [leistungen, setLeistungen] = useState([LEISTUNG]);
        const [textbausteine, setTextbausteine] = useState([TEXTBAUSTEIN]);
        aendern.mockImplementation((auftrag) => {
            const neu = auftrag.berechne({ blocks } as DokumentStand);
            if (neu.blocks) setBlocks(neu.blocks);
            return true;
        });
        const stammdaten = useStammdatenSpeichern({ blocks, isLocked, leistungen, setLeistungen, textbausteine, setTextbausteine, aendern });
        return { stammdaten, blocks, leistungen, textbausteine };
    }, { wrapper });
    return { ...ergebnis, aendern };
}

describe('useStammdatenSpeichern – Leistung', () => {
    it('bietet den Knopf nur bei abweichender Position an und nie bei gesperrtem Dokument', () => {
        const { result } = richteEin();
        expect(result.current.stammdaten.kannLeistungSpeichern(result.current.blocks[0])).toBe(true);
        const gesperrt = richteEin(true);
        expect(gesperrt.result.current.stammdaten.kannLeistungSpeichern(gesperrt.result.current.blocks[0])).toBe(false);
    });

    it('„ändern“ ersetzt die Leistung in der Liste, danach weicht nichts mehr ab', () => {
        const { result } = richteEin();
        act(() => result.current.stammdaten.oeffneLeistung('L'));
        expect(result.current.stammdaten.leistungDialog?.ursprung).toEqual(LEISTUNG);
        expect(result.current.stammdaten.dialogOffen).toBe(true);

        act(() => result.current.stammdaten.leistungDialog!.onGespeichert(
            { ...LEISTUNG, name: 'Geländer montieren, V4A', price: 120 }, { modus: 'aendern' },
        ));

        expect(result.current.leistungen).toEqual([{ ...LEISTUNG, name: 'Geländer montieren, V4A', price: 120 }]);
        expect(result.current.stammdaten.kannLeistungSpeichern(result.current.blocks[0])).toBe(false);
        expect(result.current.stammdaten.leistungDialog).toBeNull();
    });

    it('„neu“ verknüpft die Position mit der neuen Leistung (ein Verlaufsschritt)', () => {
        const { result, aendern } = richteEin();
        act(() => result.current.stammdaten.oeffneLeistung('L'));
        act(() => result.current.stammdaten.leistungDialog!.onGespeichert(
            { ...LEISTUNG, id: 99, name: 'Geländer montieren, V4A', price: 120, folderId: 13 },
            { modus: 'neu', ordner: { id: 13, pfad: 'Geländer › Stahl' } },
        ));
        expect(aendern).toHaveBeenCalledTimes(1);
        expect(result.current.blocks[0]).toMatchObject({ leistungId: 99, kategorieId: 13 });
        expect(result.current.leistungen.map(l => l.id)).toEqual([7, 99]);
    });
});

describe('useStammdatenSpeichern – Textbaustein', () => {
    it('findet den Textbaustein im Bauabschnitt samt Original', () => {
        const { result } = richteEin();
        act(() => result.current.stammdaten.oeffneTextbaustein('T'));
        expect(result.current.stammdaten.textbausteinDialog).toMatchObject({ html: '<p>Statik geändert</p>', original: TEXTBAUSTEIN });

        act(() => result.current.stammdaten.oeffneTextbaustein('T2'));
        expect(result.current.stammdaten.textbausteinDialog?.original).toBeUndefined();
    });

    it('„ändern“ aktualisiert die Liste, ohne den Dokumenttext anzufassen', () => {
        const { result, aendern } = richteEin();
        act(() => result.current.stammdaten.oeffneTextbaustein('T'));
        act(() => result.current.stammdaten.textbausteinDialog!.onGespeichert(
            { id: 4, name: 'Statik', typ: 'FREITEXT', beschreibung: null, html: '<p>neu</p>', placeholders: [], dokumenttypen: ['Angebot'], sortOrder: null },
            'aendern',
        ));
        expect(result.current.textbausteine[0].html).toBe('<p>neu</p>');
        expect(aendern).not.toHaveBeenCalled();
        expect(result.current.blocks[1].children![0].content).toBe('<p>Statik geändert</p>');
    });

    it('„neu“ hängt die neue Id an den Block im Bauabschnitt', () => {
        const { result } = richteEin();
        act(() => result.current.stammdaten.oeffneTextbaustein('T2'));
        act(() => result.current.stammdaten.textbausteinDialog!.onGespeichert(
            { id: 51, name: 'Hinweis', typ: 'FREITEXT', beschreibung: null, html: '<p>Ohne Ursprung</p>', placeholders: [], dokumenttypen: ['Angebot'], sortOrder: null },
            'neu',
        ));
        expect(result.current.blocks[1].children![1].textbausteinId).toBe(51);
        expect(result.current.textbausteine.map(t => t.id)).toEqual([4, 51]);
    });

    it('verknüpft einen Standardtext nach „neu“ nicht neu (Bezugsdatum-Reparatur braucht die alte Id)', () => {
        const { result, aendern } = richteEin();
        act(() => result.current.stammdaten.oeffneTextbaustein('V'));
        act(() => result.current.stammdaten.textbausteinDialog!.onGespeichert(
            { id: 52, name: 'Vortext (Kopie)', typ: 'VORTEXT', beschreibung: null, html: '<p>Vortext</p>', placeholders: [], dokumenttypen: ['Angebot'], sortOrder: null },
            'neu',
        ));
        expect(aendern).not.toHaveBeenCalled();
        expect(result.current.blocks[2].textbausteinId).toBe(4);
        expect(result.current.textbausteine.map(t => t.id)).toEqual([4, 52]);
    });

    it('vergisst den Dialog, wenn der Block verschwindet', () => {
        const { result } = richteEin();
        act(() => result.current.stammdaten.oeffneTextbaustein('gibt-es-nicht'));
        expect(result.current.stammdaten.textbausteinDialog).toBeNull();
        expect(result.current.stammdaten.dialogOffen).toBe(false);
    });
});
