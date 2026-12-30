import { ToastProvider, useToast } from './toast';
import { useState } from 'react';
import { Select } from './select-custom';
import { DatePicker } from './datepicker';
import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, it, expect, vi } from 'vitest';
import {
    Dialog,
    DialogEbene,
    DialogContent,
    DialogHeader,
    DialogTitle,
    DialogDescription,
    DialogFooter,
} from './dialog';

describe('Dialog', () => {
    it('rendert nichts wenn open=false', () => {
        const { container } = render(
            <Dialog open={false}>
                <DialogContent>Inhalt</DialogContent>
            </Dialog>
        );
        expect(container.firstChild).toBeNull();
    });

    it('schließt beim Klick daneben nur mit `aussenklickSchliesst`', () => {
        const schliessen = vi.fn();
        const dialog = (aussenklick?: boolean) => (
            <Dialog open onOpenChange={schliessen} aria-label="Frage" aussenklickSchliesst={aussenklick}><p>Inhalt</p></Dialog>
        );
        const { rerender } = render(dialog());
        const daneben = () => screen.getByRole('dialog', { name: 'Frage' }).parentElement!;
        fireEvent.click(daneben());
        expect(schliessen).not.toHaveBeenCalled();

        rerender(dialog(true));
        fireEvent.click(screen.getByText('Inhalt'));
        expect(schliessen).not.toHaveBeenCalled();
        fireEvent.click(daneben());
        expect(schliessen).toHaveBeenCalledExactlyOnceWith(false);
    });

    it('rendert Inhalt wenn open=true', () => {
        render(
            <Dialog open={true}>
                <DialogContent>
                    <DialogHeader>
                        <DialogTitle>Titel</DialogTitle>
                        <DialogDescription>Beschreibung</DialogDescription>
                    </DialogHeader>
                </DialogContent>
            </Dialog>
        );
        expect(screen.getByText('Titel')).toBeInTheDocument();
        expect(screen.getByText('Beschreibung')).toBeInTheDocument();
    });

    it('hat einen Schließen-Button', () => {
        render(
            <Dialog open={true}>
                <DialogContent>Inhalt</DialogContent>
            </Dialog>
        );
        expect(screen.getByText('Fenster schließen')).toBeInTheDocument();
    });

    it('zeigt am X einen Tooltip und animiert weder X noch Panel mit transition-all', () => {
        render(
            <Dialog open={true}>
                <DialogContent>Inhalt</DialogContent>
            </Dialog>
        );
        const x = screen.getByRole('button', { name: 'Fenster schließen' });
        expect(x).toHaveAttribute('title', 'Schließen');
        expect(x.className).not.toMatch(/transition-all/);
        expect(screen.getByRole('dialog').className).not.toMatch(/transition-all/);
    });

    it('ruft onOpenChange beim Klick auf X auf', async () => {
        const handleOpenChange = vi.fn();
        const user = userEvent.setup();
        render(
            <Dialog open={true} onOpenChange={handleOpenChange}>
                <DialogContent>Inhalt</DialogContent>
            </Dialog>
        );
        // Der X-Button hat sr-only "Schließen"
        await user.click(screen.getByText('Fenster schließen').closest('button')!);
        expect(handleOpenChange).toHaveBeenCalledWith(false);
    });

    it('rendert DialogFooter', () => {
        render(
            <Dialog open={true}>
                <DialogContent>
                    <DialogFooter>
                        <button>Speichern</button>
                    </DialogFooter>
                </DialogContent>
            </Dialog>
        );
        expect(screen.getByText('Speichern')).toBeInTheDocument();
    });
});

// Regression: keyboard and pointer focus must remain in the uppermost dialog,
// while real picker portals retain their own keyboard behavior.

function FocusExample() {
    const [open, setOpen] = useState(false);
    const [nested, setNested] = useState(false);
    const [option, setOption] = useState('a');
    const [date, setDate] = useState('2026-09-09');
    return <><button onClick={() => setOpen(true)}>Öffnen</button><button>Außerhalb</button>
        <Dialog open={open} onOpenChange={setOpen} aria-label="Hauptdialog">
            <input aria-label="Grund" /><button disabled>Gesperrt</button>
            <Select aria-label="Auswahl" value={option} onChange={setOption} options={[{ value: 'a', label: 'Erste' }, { value: 'b', label: 'Zweite' }]} />
            <DatePicker aria-label="Datum" value={date} onChange={setDate} />
            <button onClick={() => setNested(true)}>Unterdialog</button>
            <button onClick={() => setOpen(false)}>Abbrechen</button>
            <Dialog open={nested} onOpenChange={setNested} aria-label="Unterdialog">
                <input aria-label="Notiz" /><button onClick={() => setNested(false)}>Zurück</button>
            </Dialog>
        </Dialog>
    </>;
}
it('fängt Tab und ShiftTab und führt nach Abbrechen zum Öffner zurück', async () => {
    const user = userEvent.setup(); render(<FocusExample />);
    const opener = screen.getByRole('button', { name: 'Öffnen' }); await user.click(opener);
    const first = screen.getByRole('textbox', { name: 'Grund' }); expect(first).toHaveFocus();
    const close = within(screen.getByRole('dialog', { name: 'Hauptdialog' })).getByRole('button', { name: 'Fenster schließen' });
    await user.tab({ shift: true }); expect(close).toHaveFocus(); await user.tab(); expect(first).toHaveFocus();
    await user.click(screen.getByRole('button', { name: 'Abbrechen' })); await waitFor(() => expect(opener).toHaveFocus());
});
it('weist Klickfokus außerhalb zurück und schließt nur den obersten verschachtelten Dialog', async () => {
    const user = userEvent.setup(); render(<FocusExample />); await user.click(screen.getByRole('button', { name: 'Öffnen' }));
    await user.click(screen.getByRole('button', { name: 'Unterdialog' })); expect(screen.getByRole('textbox', { name: 'Notiz' })).toHaveFocus();
    await user.click(screen.getByRole('button', { name: 'Außerhalb' })); expect(screen.getByRole('textbox', { name: 'Notiz' })).toHaveFocus();
    await user.keyboard('{Escape}'); await waitFor(() => expect(screen.queryByRole('dialog', { name: 'Unterdialog' })).not.toBeInTheDocument());
    expect(screen.getByRole('dialog', { name: 'Hauptdialog' })).toBeVisible(); expect(screen.getByRole('button', { name: 'Unterdialog' })).toHaveFocus();
    await user.keyboard('{Escape}'); await waitFor(() => expect(screen.getByRole('button', { name: 'Öffnen' })).toHaveFocus());
});
it('gibt bei Unmount den Fokus zurück und entfernt die Fokuswache', async () => {
    const opener = document.createElement('button'); document.body.append(opener); opener.focus();
    const view = render(<Dialog open><input aria-label="Feld" /></Dialog>);
    expect(screen.getByRole('textbox', { name: 'Feld' })).toHaveFocus();
    view.unmount(); await waitFor(() => expect(opener).toHaveFocus()); opener.remove();
});
it('lässt eigene Select- und Kalenderportale arbeiten; Escape schließt zuerst den Picker', async () => {
    const user = userEvent.setup(); render(<FocusExample />); await user.click(screen.getByRole('button', { name: 'Öffnen' }));
    const select = screen.getByRole('combobox', { name: 'Auswahl' }); await user.click(select); await user.keyboard('{ArrowDown}{Enter}'); expect(select).toHaveTextContent('Zweite');
    await user.click(select); await user.keyboard('{Escape}'); expect(screen.queryByRole('listbox')).not.toBeInTheDocument(); expect(select).toHaveFocus();
    const date = screen.getByRole('button', { name: 'Datum', exact: true }); await user.click(date);
    expect(screen.getByRole('button', { name: '09.09.2026' })).toHaveFocus(); await user.keyboard('{ArrowRight}{Enter}'); expect(date).toHaveTextContent('10.09.2026');
    await user.click(date); await user.keyboard('{Escape}'); expect(screen.queryByRole('dialog', { name: 'Datum auswählen' })).not.toBeInTheDocument(); expect(date).toHaveFocus(); expect(screen.getByRole('dialog', { name: 'Hauptdialog' })).toBeVisible();
});
it('lässt eine darüber geöffnete externe Bestätigung ihren Fokus behalten', async () => {
    const user = userEvent.setup(); render(<FocusExample />); await user.click(screen.getByRole('button', { name: 'Öffnen' }));
    const confirmation = document.createElement('div'); confirmation.setAttribute('role', 'dialog'); confirmation.setAttribute('aria-modal', 'true'); confirmation.style.zIndex = '10001';
    const button = document.createElement('button'); confirmation.append(button); document.body.append(confirmation);
    await act(async () => button.focus()); expect(button).toHaveFocus(); fireEvent.keyDown(button, { key: 'Escape' }); expect(screen.getByRole('dialog', { name: 'Hauptdialog' })).toBeVisible(); confirmation.remove();
});

it('bewahrt autoFocus und stellt trotzdem den ursprünglichen Öffner wieder her', async () => {
    const opener = document.createElement('button'); document.body.append(opener); opener.focus();
    const view = render(<Dialog open><input aria-label="Erstes" /><input aria-label="Autofokus" autoFocus /></Dialog>);
    expect(screen.getByRole('textbox', { name: 'Autofokus' })).toHaveFocus(); view.unmount();
    await waitFor(() => expect(opener).toHaveFocus()); opener.remove();
});
it('kehrt beim Abbrechen des Unterdialogs zu dessen Öffner zurück', async () => {
    const user = userEvent.setup(); render(<FocusExample />); await user.click(screen.getByRole('button', { name: 'Öffnen' }));
    const opener = screen.getByRole('button', { name: 'Unterdialog' }); await user.click(opener); await user.click(screen.getByRole('button', { name: 'Zurück' }));
    await waitFor(() => expect(opener).toHaveFocus()); expect(screen.getByRole('dialog', { name: 'Hauptdialog' })).toBeVisible();
});

it('erlaubt Meldungen per Tastatur, hält den Hintergrund gesperrt und kehrt mit Escape zum Entwurf zurück', async () => {
    const user = userEvent.setup();
    function Formular() {
        const toast = useToast();
        const [open, setOpen] = useState(true);
        return <><button>Hintergrund</button><Dialog open={open} onOpenChange={setOpen} aria-label="Entwurf">
            <input aria-label="Ungespeichert" defaultValue="Entwurf bleibt" />
            <button onClick={() => { toast.error('Erste Meldung'); toast.error('Zweite Meldung'); }}>Meldungen auslösen</button>
        </Dialog></>;
    }
    render(<ToastProvider><Formular /></ToastProvider>);
    await user.click(screen.getByRole('button', { name: 'Meldungen auslösen' }));
    const field = screen.getByRole('textbox', { name: 'Ungespeichert' });
    act(() => field.focus());
    const region = screen.getByRole('region', { name: 'Meldungen' });
    act(() => within(screen.getByRole('dialog', { name: 'Entwurf' })).getByRole('button', { name: 'Fenster schließen' }).focus());
    await user.tab(); expect(region).toHaveFocus();
    act(() => field.focus());
    act(() => region.focus());
    expect(region).toHaveFocus();
    await user.keyboard('{Escape}');
    expect(field).toHaveFocus(); expect(field).toHaveValue('Entwurf bleibt');
    await user.tab({ shift: true });
    expect(screen.getAllByRole('button', { name: 'Meldung schließen' }).at(-1)).toHaveFocus();
    act(() => screen.getByRole('button', { name: 'Hintergrund' }).focus());
    expect(screen.getAllByRole('button', { name: 'Meldung schließen' }).at(-1)).toHaveFocus();
    await user.tab(); expect(field).toHaveFocus();
});

describe('DialogEbene', () => {
    it('legt Dialoge über eine höhere Ebene wie das Anruf-Fenster (z-index 70)', () => {
        render(
            <DialogEbene ueberZIndex={70}>
                <Dialog open aria-label="Oben">
                    <DialogContent>Inhalt</DialogContent>
                </Dialog>
            </DialogEbene>,
        );
        expect(Number(screen.getByRole('dialog', { name: 'Oben' }).parentElement?.style.zIndex)).toBe(71);
    });

    it('senkt verschachtelte Dialoge nie ab', () => {
        render(
            <DialogEbene ueberZIndex={70}>
                <DialogEbene ueberZIndex={10}>
                    <Dialog open aria-label="Innen">
                        <DialogContent>Inhalt</DialogContent>
                    </Dialog>
                </DialogEbene>
            </DialogEbene>,
        );
        expect(Number(screen.getByRole('dialog', { name: 'Innen' }).parentElement?.style.zIndex)).toBe(71);
    });
});
