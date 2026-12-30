import { act, renderHook } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { testInhalt, testKarte } from './testDaten';
import { useEditorVerlauf } from './useEditorVerlauf';

const start = testInhalt({ karten: [testKarte('a', 50, 50)] });
const setup = () => renderHook(() => useEditorVerlauf(start, start));
const ruecke = (x: number) => (i: typeof start) => ({ ...i, karten: i.karten.map((k) => ({ ...k, x })) });

describe('useEditorVerlauf', () => {
  it('nimmt zurück und wiederholt', () => {
    const { result } = setup();
    act(() => result.current.aendere('Karte verschoben', ruecke(80)));
    expect(result.current.inhalt.karten[0].x).toBe(80);
    expect(result.current.ungespeichert).toBe(true);
    expect(result.current.rueckgaengigText).toBe('Karte verschoben');
    act(() => result.current.rueckgaengig());
    expect(result.current.inhalt.karten[0].x).toBe(50);
    expect(result.current.ungespeichert).toBe(false);
    act(() => result.current.wiederhole());
    expect(result.current.inhalt.karten[0].x).toBe(80);
  });
  it('merkt sich deutlich mehr als 20 Schritte', () => {
    const { result } = setup();
    for (let i = 1; i <= 50; i++) act(() => result.current.aendere('Karte verschoben', ruecke(50 + i)));
    for (let i = 1; i <= 50; i++) act(() => result.current.rueckgaengig());
    expect(result.current.inhalt.karten[0].x).toBe(50);
  });
  it('fasst gleiche Tastenschritte zusammen', () => {
    const { result } = setup();
    act(() => result.current.aendere('Karte verschoben', ruecke(51), 'pfeil'));
    act(() => result.current.aendere('Karte verschoben', ruecke(52), 'pfeil'));
    act(() => result.current.rueckgaengig());
    expect(result.current.inhalt.karten[0].x).toBe(50);
  });
  it('gilt nach dem Speichern als gespeichert, Rückgängig geht weiter', () => {
    const { result } = setup();
    act(() => result.current.aendere('Karte verschoben', ruecke(80)));
    const gesendet = result.current.inhalt;
    act(() => result.current.gespeichert(gesendet, { ...gesendet }));
    expect(result.current.ungespeichert).toBe(false);
    act(() => result.current.rueckgaengig());
    expect(result.current.ungespeichert).toBe(true);
  });
  it('behält Änderungen, die während des Speicherns dazukamen', () => {
    const { result } = setup();
    act(() => result.current.aendere('Karte verschoben', ruecke(80)));
    const gesendet = result.current.inhalt;
    act(() => result.current.aendere('Karte verschoben', ruecke(90)));
    act(() => result.current.gespeichert(gesendet, { ...gesendet }));
    expect(result.current.inhalt.karten[0].x).toBe(90);
    expect(result.current.ungespeichert).toBe(true);
  });
});
