import { useState, type ReactNode } from 'react';
import { act, renderHook, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { ConfirmProvider } from '../../ui/confirm-dialog';
import type { SkontoWerte } from '../../../lib/skonto';
import { useSkontoZusage } from './useSkontoZusage';

const ZUSAGE = { dokumentNummer: 'AN-2027-001', dokumentArt: 'Angebot', prozent: 2, tage: 10 };
const ZUGESAGT = { prozent: 2, tage: 10 };
const WENIGER = { prozent: 1, tage: 10 };

const huelle = ({ children }: { children: ReactNode }) => <ConfirmProvider>{children}</ConfirmProvider>;

/** Editor im Kleinen: Skonto und offenes Popover als Zustand. */
function starte({ start = ZUGESAGT as SkontoWerte | null, gespeichert = start, zusage = ZUSAGE as typeof ZUSAGE | null } = {}) {
    return renderHook(() => {
        const [skonto, setSkonto] = useState(start);
        const [offen, setOffen] = useState(true);
        const pruefung = useSkontoZusage({
            zusage, skonto, gespeichert, popoverOffen: offen, schliessePopover: () => setOffen(false), uebernimm: setSkonto,
        });
        return { ...pruefung, skonto, setSkonto, offen, schliesse: () => setOffen(false), oeffne: () => setOffen(true) };
    }, { wrapper: huelle });
}
const klick = (name: string) => userEvent.setup().click(screen.getByRole('button', { name }));
const frageOffen = () => screen.queryByText('Zugesagtes Skonto ändern?') !== null;

describe('useSkontoZusage', () => {
    it('besser geht sofort, ohne Rückfrage', () => {
        const { result } = starte();
        act(() => result.current.aendere({ prozent: 3, tage: 14 }));
        act(() => result.current.schliesse());
        expect(result.current.skonto).toEqual({ prozent: 3, tage: 14 });
        expect(frageOffen()).toBe(false);
    });

    it('ohne Zusage geht alles ohne Rückfrage', () => {
        const { result } = starte({ zusage: null });
        act(() => result.current.aendere(null));
        expect(result.current.skonto).toBeNull();
        expect(frageOffen()).toBe(false);
    });

    it('weniger fragt erst beim Schließen, nicht beim Tippen', async () => {
        const { result } = starte();
        act(() => result.current.aendere(WENIGER));
        expect(frageOffen()).toBe(false);
        expect(result.current.skonto).toEqual(ZUGESAGT);

        act(() => result.current.schliesse());
        expect(screen.getByText(/^Im Angebot AN-2027-001 sind dem Kunden 2\s% Skonto bei Zahlung in 10\sTagen zugesagt\./)).toBeInTheDocument();
        await klick('Trotzdem ändern');
        await waitFor(() => expect(result.current.skonto).toEqual(WENIGER));
        expect(result.current.schlechter).toBe(true);
        expect(result.current.felder(WENIGER)).toEqual({ skontoAbweichungBestaetigt: true });
    });

    it('kurz kleiner getippt und wieder passend: keine Rückfrage', () => {
        const { result } = starte();
        act(() => result.current.aendere({ prozent: 2, tage: 1 }));
        act(() => result.current.aendere({ prozent: 2, tage: 14 }));
        act(() => result.current.schliesse());
        expect(result.current.skonto).toEqual({ prozent: 2, tage: 14 });
        expect(frageOffen()).toBe(false);
    });

    it('unfertige Eingabe verwirft die offene Änderung', () => {
        const { result } = starte();
        act(() => result.current.aendere(WENIGER));
        act(() => result.current.aendere(undefined));
        act(() => result.current.schliesse());
        expect(frageOffen()).toBe(false);
        expect(result.current.skonto).toEqual(ZUGESAGT);
    });

    it('ausschalten schließt die Auswahl und fragt sofort; „Zusage behalten“ ändert nichts', async () => {
        const { result } = starte();
        act(() => result.current.aendere(null));
        expect(result.current.offen).toBe(false);
        expect(screen.getByRole('button', { name: 'Zusage behalten' })).toHaveFocus();
        // Hier wird nichts gelöscht, also kein Papierkorb.
        expect(screen.getByRole('dialog').querySelector('.lucide-trash-2')).toBeNull();
        await klick('Zusage behalten');
        await waitFor(() => expect(frageOffen()).toBe(false));
        expect(result.current.skonto).toEqual(ZUGESAGT);
        expect(result.current.felder(ZUGESAGT)).toEqual({});
    });

    it('ist schon weniger gespeichert, fragt erst eine weitere Verschlechterung; „Zusage behalten“ stellt sie her', async () => {
        const { result } = starte({ start: WENIGER });
        expect(result.current.schlechter).toBe(true);
        act(() => result.current.aendere({ prozent: 1.5, tage: 10 }));
        expect(result.current.skonto).toEqual({ prozent: 1.5, tage: 10 });
        act(() => result.current.aendere(null));
        await klick('Zusage behalten');
        await waitFor(() => expect(result.current.skonto).toEqual(ZUGESAGT));
        expect(result.current.schlechter).toBe(false);
    });

    describe('wieder auf der Zusage: die Bestätigung ist verbraucht', () => {
        const AUS = { skontoAbweichungBestaetigt: true };
        const schalteAus = async (result: ReturnType<typeof starte>['result']) => {
            act(() => result.current.aendere(null));
            expect(frageOffen()).toBe(true);
            await klick('Trotzdem ändern');
            await waitFor(() => expect(result.current.skonto).toBeNull());
            expect(result.current.felder(null)).toEqual(AUS);
        };

        it.each([
            ['„Zusage übernehmen“', (r: ReturnType<typeof starte>['result']) => r.current.uebernimmZusage()],
            ['von Hand', (r: ReturnType<typeof starte>['result']) => r.current.aendere(ZUGESAGT)],
            ['Rückgängig', (r: ReturnType<typeof starte>['result']) => r.current.setSkonto(ZUGESAGT)],
        ])('%s, dann wieder aus: fragt erneut', async (_wie, zurueck) => {
            const { result } = starte();
            await schalteAus(result);
            act(() => zurueck(result));
            expect(result.current.felder(ZUGESAGT)).toEqual({});
            expect(result.current.felder(null)).toEqual({});
            act(() => result.current.oeffne());
            await schalteAus(result);
        });

        it('auch wenn das Dokument schon mit weniger gespeichert ist', async () => {
            const { result } = starte({ start: null });
            act(() => result.current.uebernimmZusage());
            expect(result.current.skonto).toEqual(ZUGESAGT);
            await schalteAus(result);
        });
    });

    describe('vor dem Speichern abschließen', () => {
        it('ohne offene Eingabe gibt es nichts zu warten', () => {
            expect(starte().result.current.abschliessen()).toBeNull();
        });

        it('übernimmt die offene Eingabe aus dem Fenster', async () => {
            const { result } = starte();
            result.current.eingabeRef.current = { abschliessen: () => { result.current.aendere({ prozent: 3, tage: 10 }); return true; } };
            await act(async () => { await result.current.abschliessen(); });
            expect(result.current.skonto).toEqual({ prozent: 3, tage: 10 });
            expect(result.current.offen).toBe(true);
        });

        it('weniger als zugesagt: schließt das Fenster, fragt einmal und wartet auf die Antwort', async () => {
            const { result } = starte();
            act(() => result.current.aendere(WENIGER));
            let fertig = false;
            act(() => { void result.current.abschliessen()!.then(() => { fertig = true; }); });
            expect(result.current.offen).toBe(false);
            expect(screen.getAllByText('Zugesagtes Skonto ändern?')).toHaveLength(1);
            expect(fertig).toBe(false);
            await klick('Trotzdem ändern');
            await waitFor(() => expect(fertig).toBe(true));
            expect(result.current.skonto).toEqual(WENIGER);
            expect(frageOffen()).toBe(false);
        });
    });

    it('Zusage mit einem Klick übernehmen', () => {
        const { result } = starte({ start: null });
        act(() => result.current.uebernimmZusage());
        expect(result.current.skonto).toEqual(ZUGESAGT);
    });

    it('fragt nach einer Ablehnung des Servers und merkt sich die Antwort', async () => {
        const { result } = starte({ start: WENIGER, gespeichert: ZUGESAGT, zusage: null });
        let fertig = false;
        act(() => { void result.current.klaereKonflikt(ZUSAGE, WENIGER).then(() => { fertig = true; }); });
        await klick('Trotzdem ändern');
        await waitFor(() => expect(fertig).toBe(true));
        expect(result.current.felder(WENIGER)).toEqual({ skontoAbweichungBestaetigt: true });
        expect(result.current.skonto).toEqual(WENIGER);
    });
});
