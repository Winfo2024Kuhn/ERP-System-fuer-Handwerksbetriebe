import { useState } from 'react';
import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../components/ui/toast';
import { EmailListenKopf, type EmailListenKopfProps } from './EmailListenKopf';
import type { ReadFilter } from './emailCenterModel';
import type { SuchModus } from './emailSuche';

interface Start {
    ordner?: EmailListenKopfProps['ordner'];
    begriff?: string;
    modus?: SuchModus;
    suche?: Partial<EmailListenKopfProps['suche']>;
    ungelesen?: number;
    verdacht?: boolean;
    sortierung?: 'asc' | 'desc';
    hatMehr?: boolean;
}

/** Kopf mit echtem Zustand wie im E-Mail-Center, daneben etwas Fokussierbares außerhalb. */
function zeige({ ordner = 'inbox', begriff: startBegriff = '', modus: startModus = 'ordner', suche, ungelesen = 0,
    verdacht: startVerdacht = false, sortierung: startSortierung = 'desc', hatMehr = false }: Start = {}) {
    const onAlleGelesen = vi.fn();
    function Seite() {
        const [begriff, setBegriff] = useState(startBegriff);
        const [modus, setModus] = useState<SuchModus>(startModus);
        const [leseFilter, setLeseFilter] = useState<ReadFilter>('unread');
        const [sortierung, setSortierung] = useState(startSortierung);
        const [verdacht, setVerdacht] = useState(startVerdacht);
        return (
            <ToastProvider>
                <EmailListenKopf ordner={ordner} ungelesen={ungelesen} hatMehr={hatMehr} onAlleGelesen={onAlleGelesen} onAbgerufen={() => {}}
                    suche={{ begriff, setBegriff, modus, setModus, aktiv: false, laedt: false, fehler: false, hatMehr: false, treffer: [], ...suche }}
                    ansicht={{ leseFilter, setLeseFilter, sortierung, setSortierung, verdacht: { aktiv: verdacht, setzen: setVerdacht } }} />
                <button type="button">Draußen</button>
                <p>Text daneben</p>
            </ToastProvider>
        );
    }
    render(<Seite />);
    return { onAlleGelesen, user: userEvent.setup() };
}

const feld = () => screen.getByRole('searchbox', { name: 'E-Mails durchsuchen' });
const ort = () => screen.queryByRole('radiogroup', { name: 'Wo suchen' });
const lesefilter = () => screen.queryByRole('radiogroup', { name: 'Lesestatus' });
const option = (name: string) => screen.getByRole('radio', { name });
const oeffneMenue = (user: ReturnType<typeof userEvent.setup>) => user.click(screen.getByRole('button', { name: 'Mehr' }));

describe('EmailListenKopf: Zeile mit der Suche', () => {
    it('nennt im Platzhalter den Ordner, begrenzt auf 200 Zeichen und hat den Abruf-Knopf daneben', () => {
        zeige({ ordner: 'newsletter' });
        expect(feld()).toHaveAttribute('placeholder', 'Newsletter durchsuchen …');
        expect(feld()).toHaveAttribute('maxLength', '200');
        expect(screen.getByRole('button', { name: 'E-Mails abrufen' })).toBeInTheDocument();
    });

    it('leert mit dem X den Begriff, springt auf den Ordner zurück und lässt den Fokus im Feld', async () => {
        const { user } = zeige({ begriff: 'geländer', modus: 'alle' });
        expect(feld()).toHaveAttribute('placeholder', 'Alle Ordner durchsuchen …');
        await user.click(screen.getByRole('button', { name: 'Suche leeren' }));
        expect(feld()).toHaveValue('');
        expect(feld()).toHaveFocus();
        expect(option('Posteingang')).toBeChecked();
    });

    it('führt mit dem X auch ohne Begriff von „Alle Ordner“ zurück zum Ordner', async () => {
        const { user } = zeige({ modus: 'alle' });
        await user.click(screen.getByRole('button', { name: 'Zurück zum Ordner' }));
        expect(option('Posteingang')).toBeChecked();
        expect(feld()).toHaveFocus();
        expect(screen.queryByRole('button', { name: /Zurück zum Ordner|Suche leeren/ })).toBeNull();
    });

    it('leert mit Escape den Begriff und springt auf den Ordner zurück', async () => {
        const { user } = zeige({ begriff: 'geländer', modus: 'alle' });
        await user.click(feld());
        await user.keyboard('{Escape}');
        expect(feld()).toHaveValue('');
        expect(option('Posteingang')).toBeChecked();
    });
});

describe('EmailListenKopf: nur mit der Tastatur', () => {
    it('lässt beim Durchtabben durchs leere Suchfeld Lesefilter, (i) und „Mehr“ erreichbar', async () => {
        const { user } = zeige();
        await user.tab();
        expect(feld()).toHaveFocus();
        expect(ort()).toBeNull();
        await user.tab();
        expect(screen.getByRole('button', { name: 'E-Mails abrufen' })).toHaveFocus();
        await user.tab();
        expect(option('Ungelesen')).toHaveFocus();
        await user.tab();
        expect(screen.getByRole('button', { name: 'Mehr zu: Posteingang' })).toHaveFocus();
        await user.tab();
        expect(screen.getByRole('button', { name: 'Mehr' })).toHaveFocus();
    });

    it('zeigt die Ortswahl, sobald getippt wird, und behält sie nach dem Löschen des Begriffs', async () => {
        const { user } = zeige();
        await user.tab();
        await user.keyboard('m');
        expect(ort()).toBeInTheDocument();
        await user.keyboard('{Backspace}');
        expect(feld()).toHaveValue('');
        expect(ort()).toBeInTheDocument();
    });

    it('beendet die Suche mit Escape im leeren Feld, der Fokus bleibt, und ein Klick oder Tippen öffnet sie wieder', async () => {
        const { user } = zeige();
        await user.click(feld());
        expect(ort()).toBeInTheDocument();
        await user.keyboard('{Escape}');
        expect(feld()).toHaveFocus();
        expect(lesefilter()).toBeInTheDocument();
        await user.click(feld());
        expect(ort()).toBeInTheDocument();
        await user.keyboard('{Escape}');
        await user.tab();
        await user.tab();
        expect(option('Ungelesen')).toHaveFocus();
    });
});

describe('EmailListenKopf: Wechsel zwischen Filter und Suche', () => {
    it('zeigt die Ortswahl statt des Lesefilters, solange der Fokus im Kopf ist, und danach wieder den Filter', async () => {
        const { user } = zeige();
        expect(ort()).toBeNull();
        await user.click(feld());
        expect(ort()).toBeInTheDocument();
        expect(lesefilter()).toBeNull();
        expect(screen.queryByRole('button', { name: 'Mehr' })).toBeNull();
        await user.click(screen.getByRole('button', { name: 'Draußen' }));
        await waitFor(() => expect(lesefilter()).toBeInTheDocument());
        expect(ort()).toBeNull();
    });

    it('geht auch beim Klick auf reinen Text daneben zurück', async () => {
        const { user } = zeige();
        await user.click(feld());
        await user.click(screen.getByText('Text daneben'));
        await waitFor(() => expect(lesefilter()).toBeInTheDocument());
    });

    it.each([['mit Begriff', { begriff: 'm' }], ['bei „Alle Ordner“', { modus: 'alle' as const }]])(
        'bleibt %s bei der Ortswahl, auch wenn der Fokus draußen ist', async (_fall, start) => {
            const { user } = zeige(start);
            expect(ort()).toBeInTheDocument();
            await user.click(feld());
            await user.click(screen.getByRole('button', { name: 'Draußen' }));
            await act(() => new Promise(fertig => { setTimeout(fertig, 20); }));
            expect(ort()).toBeInTheDocument();
        });

    it('nimmt dem Suchfeld beim Klick auf „Alle Ordner“ nicht den Fokus (Safari fokussiert Knöpfe nicht)', async () => {
        const { user } = zeige();
        await user.click(feld());
        // false = preventDefault: Der Browser verschiebt den Fokus nicht, die Zeile kann nicht vorher zuklappen.
        expect(fireEvent.mouseDown(option('Alle Ordner'))).toBe(false);
        await user.click(option('Alle Ordner'));
        expect(option('Alle Ordner')).toBeChecked();
        expect(feld()).toHaveFocus();
    });

    it('wechselt den Ort mit den Pfeiltasten', async () => {
        const { user } = zeige();
        await user.click(feld());
        act(() => option('Posteingang').focus());
        await user.keyboard('{ArrowRight}');
        expect(option('Alle Ordner')).toBeChecked();
        expect(option('Alle Ordner')).toHaveFocus();
    });

    it('bleibt bei offenem Such-(i) stehen und geht danach erst beim Verlassen zurück', async () => {
        const { user } = zeige();
        await user.click(feld());
        await user.click(screen.getByRole('button', { name: 'Mehr zu: So sucht das E-Mail-Center' }));
        const info = await screen.findByRole('dialog', { name: 'So sucht das E-Mail-Center' });
        await act(() => new Promise(fertig => { setTimeout(fertig, 20); }));
        expect(info).toBeVisible();
        expect(info).toHaveTextContent('„wurth“, „wuerth“ und „Würth“ finden dasselbe.');
        expect(info).toHaveTextContent('Auch Wortteile zählen: „gel“ findet „Geländer“.');
        expect(info).toHaveTextContent('„Alle Ordner“ sucht auch im Papierkorb, im Spam und in Gesendet');
        expect(info).toHaveTextContent('Die neuesten Treffer stehen oben.');
        expect(info).toHaveTextContent('Entwürfe werden nicht durchsucht.');
        await user.click(screen.getByRole('button', { name: 'Draußen' }));
        await waitFor(() => expect(lesefilter()).toBeInTheDocument());
    });

    it('zeigt den Stand der Suche kurz an', () => {
        zeige({ begriff: 'geländer', suche: { aktiv: true, laedt: true } });
        expect(screen.getByTestId('such-status')).toHaveTextContent('Suche läuft …');
        expect(screen.getByTestId('such-status')).toHaveAttribute('role', 'status');
    });

    it('bittet bei einem Zeichen um ein zweites, in den Entwürfen nicht', async () => {
        const { user } = zeige({ ordner: 'drafts', begriff: 'm' });
        expect(screen.getByTestId('such-status')).toBeEmptyDOMElement();
        await user.click(option('Alle Ordner'));
        expect(screen.getByTestId('such-status')).toHaveTextContent('Mind. 2 Zeichen');
    });
});

describe('EmailListenKopf: Filter und Menü „Mehr“', () => {
    it('zeigt den Lesefilter mit der Zahl der Ungelesenen und schaltet um', async () => {
        const { user } = zeige({ ungelesen: 3 });
        expect(within(lesefilter()!).getAllByRole('radio').map(r => r.textContent)).toEqual(['Alle', 'Ungelesen 3', 'Gelesen']);
        expect(option('Ungelesen 3')).toBeChecked();
        await user.click(option('Gelesen'));
        expect(option('Gelesen')).toBeChecked();
    });

    it.each([[999, 'Ungelesen 999'], [1234, 'Ungelesen 999+']])('kürzt große Zahlen: %i', (ungelesen, name) => {
        zeige({ ungelesen });
        expect(option(name)).toBeInTheDocument();
    });

    it('lässt die Zahl bei 0 weg', () => {
        zeige();
        expect(option('Ungelesen')).toBeInTheDocument();
    });

    it.each([['sent', 'Gesendet'], ['drafts', 'Entwürfe']] as const)('zeigt im Ordner %s den Namen statt des Lesefilters', (ordner, name) => {
        zeige({ ordner });
        expect(lesefilter()).toBeNull();
        expect(screen.getByRole('heading', { name })).toBeInTheDocument();
        expect(screen.getByRole('button', { name: `Mehr zu: ${name}` })).toBeInTheDocument();
    });

    it('markiert über das Menü alle als gelesen', async () => {
        const { user, onAlleGelesen } = zeige({ ungelesen: 3 });
        await oeffneMenue(user);
        await user.click(await screen.findByRole('menuitem', { name: 'Alle als gelesen markieren' }));
        expect(onAlleGelesen).toHaveBeenCalledTimes(1);
    });

    it.each([['ohne Ungelesene', { ungelesen: 0 }], ['in Gesendet', { ordner: 'sent' as const, ungelesen: 2 }]])(
        'bietet „Alle als gelesen markieren“ %s nicht an', async (_fall, start) => {
            const { user } = zeige(start);
            await oeffneMenue(user);
            expect(await screen.findByRole('menuitemradio', { name: 'Neueste zuerst' })).toBeInTheDocument();
            expect(screen.queryByRole('menuitem', { name: 'Alle als gelesen markieren' })).toBeNull();
        });

    it('schaltet „Vielleicht Spam“ ein: Leiste mit Rückweg, Ordnername statt Lesefilter, Lesefilter danach auf „Alle“', async () => {
        const { user } = zeige();
        await oeffneMenue(user);
        await user.click(await screen.findByRole('menuitem', { name: 'Nur „Vielleicht Spam“ zeigen' }));
        expect(screen.getByText('Nur E-Mails mit „Vielleicht Spam“')).toBeInTheDocument();
        expect(lesefilter()).toBeNull();
        expect(screen.getByRole('heading', { name: 'Posteingang' })).toBeInTheDocument();
        await user.click(screen.getByRole('button', { name: 'Alle E-Mails zeigen' }));
        expect(option('Alle')).toBeChecked();
    });

    it.each([['im Spam-Ordner', { ordner: 'spam' as const }], ['bei aktivem Filter', { verdacht: true }]])(
        'bietet „Vielleicht Spam“ %s nicht an', async (_fall, start) => {
            const { user } = zeige(start);
            await oeffneMenue(user);
            await screen.findByRole('menuitemradio', { name: 'Neueste zuerst' });
            expect(screen.queryByRole('menuitem', { name: /Vielleicht Spam/ })).toBeNull();
        });

    it('dreht die Reihenfolge per Tastatur, zeigt sie als Leiste und dreht sie dort zurück', async () => {
        const { user } = zeige();
        act(() => screen.getByRole('button', { name: 'Mehr' }).focus());
        await user.keyboard('{Enter}');
        expect(await screen.findByRole('menuitemradio', { name: 'Neueste zuerst' })).toBeChecked();
        await user.keyboard('{End}{Enter}');
        expect(screen.getByText('Älteste E-Mails zuerst')).toBeInTheDocument();
        await oeffneMenue(user);
        expect(await screen.findByRole('menuitemradio', { name: 'Älteste zuerst' })).toBeChecked();
        await user.keyboard('{Escape}');
        expect(screen.getByRole('button', { name: 'Mehr' })).toHaveFocus();
        await user.click(screen.getByRole('button', { name: 'Neueste zuerst' }));
        expect(screen.queryByText('Älteste E-Mails zuerst')).toBeNull();
    });

    it('sagt bei „Älteste zuerst“ dazu, dass nur das Geladene sortiert ist, solange noch E-Mails fehlen', () => {
        zeige({ sortierung: 'asc', hatMehr: true });
        expect(screen.getByText('Älteste der geladenen E-Mails zuerst')).toBeInTheDocument();
    });

    it('zeigt während einer Suche keine Leisten, weil beides auf Treffer nicht wirkt', () => {
        zeige({ begriff: 'geländer', verdacht: true, sortierung: 'asc', suche: { aktiv: true } });
        expect(screen.queryByText('Älteste E-Mails zuerst')).toBeNull();
        expect(screen.queryByText('Nur E-Mails mit „Vielleicht Spam“')).toBeNull();
    });
});
