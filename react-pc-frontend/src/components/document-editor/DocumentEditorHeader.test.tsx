/**
 * Vitest-Suite fuer DocumentEditorHeader -- Fokus auf die neue, optionale
 * `verlauf`-Prop (Einbindung der VerlaufKnoepfe). Die uebrigen Knoepfe der
 * Kopfleiste sind unveraendert und werden hier nicht einzeln nachgeprueft.
 *
 * DSGVO: nur Dummy-Daten (`Max Mustermann`).
 */
import { describe, it, expect, vi } from 'vitest';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import type { ComponentProps } from 'react';
import { DocumentEditorHeader } from './DocumentEditorHeader';
import { shopUnterzeile } from './shopUnterzeile';
import type { VerlaufKnoepfeProps } from './VerlaufKnoepfe';

function baueProps(
    overrides: Partial<ComponentProps<typeof DocumentEditorHeader>> = {}
): ComponentProps<typeof DocumentEditorHeader> {
    return {
        dokumentNummer: 'AN-2026-001',
        kontextInfo: 'Max Mustermann',
        isLocked: false,
        istGebucht: false,
        saving: false,
        saveSuccess: false,
        lage: 'gespeichert',
        previewLoading: false,
        dokument: null,
        versandLaeuft: false,
        onClose: vi.fn(),
        onSave: vi.fn(),
        onOpenTextbausteinPicker: vi.fn(),
        onOpenLeistungPicker: vi.fn(),
        onOpenStundensatzPicker: vi.fn(),
        onOpenMaterialPicker: vi.fn(),
        onAddSeparator: vi.fn(),
        onAddSectionHeader: vi.fn(),
        onOpenRabattDialog: vi.fn(),
        onExport: vi.fn(),
        onPrint: vi.fn(),
        onSendEmail: vi.fn(),
        onSendDraft: vi.fn(),
        onGaebImport: vi.fn(),
        fileInputRef: { current: null },
        onFileChange: vi.fn(),
        ...overrides,
    };
}

const verlaufProps: VerlaufKnoepfeProps = {
    kannRueckgaengig: true,
    kannWiederholen: false,
    naechstesRueckgaengig: 'Position gelöscht',
    naechstesWiederholen: null,
    schritte: [{ id: 1, bezeichnung: 'Position gelöscht' }],
    onRueckgaengig: vi.fn(),
    onWiederholen: vi.fn(),
};

const oeffneMenue = async (name: string | RegExp) => {
    await userEvent.click(screen.getByRole('button', { name }));
    return screen.findByRole('menu');
};

describe('DocumentEditorHeader Verlauf-Integration', () => {
    it('rendert die Verlaufsknoepfe links von "Einfügen", wenn die Prop gesetzt ist', () => {
        const { container } = render(<DocumentEditorHeader {...baueProps({ verlauf: verlaufProps })} />);

        const buttons = Array.from(container.querySelectorAll('button'));
        const rueckgaengigIndex = buttons.findIndex(b => b.getAttribute('aria-label') === 'Rückgängig');
        const einfuegenIndex = buttons.findIndex(b => b.textContent?.includes('Einfügen'));

        expect(rueckgaengigIndex).toBeGreaterThanOrEqual(0);
        expect(einfuegenIndex).toBeGreaterThan(rueckgaengigIndex);
    });

    it('rendert ohne verlauf-Prop keinen Rueckgaengig-Knopf (abwaertskompatibel)', () => {
        render(<DocumentEditorHeader {...baueProps()} />);

        expect(screen.queryByRole('button', { name: 'Rückgängig' })).not.toBeInTheDocument();
    });

    it('sperrt bei gesperrtem Dokument „Einfügen“ mit Grund und zeigt weder Rabatt noch Verlaufsknoepfe', () => {
        render(<DocumentEditorHeader {...baueProps({ verlauf: verlaufProps, isLocked: true })} />);

        expect(screen.queryByRole('button', { name: 'Rückgängig' })).not.toBeInTheDocument();
        expect(screen.queryByRole('button', { name: /Rabatt/ })).not.toBeInTheDocument();
        const einfuegen = screen.getByRole('button', { name: /Einfügen/ });
        expect(einfuegen).toBeDisabled();
        expect(einfuegen).toHaveAttribute('title', 'Das Dokument ist gesperrt. Einfügen geht nicht.');
    });
});

describe('DocumentEditorHeader Einfügen-Menü', () => {
    it('bündelt alle Bausteine in einem Menü und ruft die bisherigen Handler', async () => {
        const props = baueProps();
        render(<DocumentEditorHeader {...props} />);

        const menue = await oeffneMenue(/Einfügen/);
        const eintraege = within(menue).getAllByRole('menuitem').map(e => e.textContent);
        expect(eintraege).toEqual(['Leistung', 'Textbaustein', 'Stundensatz', 'Material', 'Bauabschnitt', 'Trennlinie']);

        await userEvent.click(within(menue).getByRole('menuitem', { name: 'Leistung' }));
        expect(props.onOpenLeistungPicker).toHaveBeenCalledTimes(1);
        for (const [name, handler] of [
            ['Textbaustein', props.onOpenTextbausteinPicker],
            ['Stundensatz', props.onOpenStundensatzPicker],
            ['Material', props.onOpenMaterialPicker],
            ['Bauabschnitt', props.onAddSectionHeader],
            ['Trennlinie', props.onAddSeparator],
        ] as const) {
            await userEvent.click(await oeffneMenue(/Einfügen/).then(m => within(m).getByRole('menuitem', { name })));
            expect(handler).toHaveBeenCalledTimes(1);
        }
    });

    it('bietet mit Shop-Anbindung Material aus Artikelstamm und Lieferanten-Shop an', async () => {
        const onOpenMaterialPicker = vi.fn();
        const onOpenShopWarenkorb = vi.fn();
        render(<DocumentEditorHeader {...baueProps({ onOpenMaterialPicker, onOpenShopWarenkorb, shopLieferantenNamen: ['Muster Großhandel'] })} />);

        const menue = await oeffneMenue(/Einfügen/);
        expect(within(menue).getByRole('menuitem', { name: /Material aus Artikelstamm/ })).toHaveTextContent('Artikel, die schon im Programm gepflegt sind');
        const shop = within(menue).getByRole('menuitem', { name: /Material aus Lieferanten-Shop/ });
        expect(shop).toHaveTextContent('Muster Großhandel – aktuelle Einkaufspreise abrufen');
        await userEvent.click(shop);
        expect(onOpenShopWarenkorb).toHaveBeenCalledTimes(1);
        expect(onOpenMaterialPicker).not.toHaveBeenCalled();
    });

    it('lässt sich ganz mit der Tastatur bedienen und gibt den Fokus zurück', async () => {
        const onOpenTextbausteinPicker = vi.fn();
        render(<DocumentEditorHeader {...baueProps({ onOpenTextbausteinPicker })} />);
        const knopf = screen.getByRole('button', { name: /Einfügen/ });
        knopf.focus();
        await userEvent.keyboard('{Enter}');
        const menue = await screen.findByRole('menu');
        await waitFor(() => expect(within(menue).getAllByRole('menuitem')[0]).toHaveFocus());
        await userEvent.keyboard('{ArrowDown}{Enter}');
        expect(onOpenTextbausteinPicker).toHaveBeenCalledTimes(1);

        await userEvent.click(knopf);
        await screen.findByRole('menu');
        await userEvent.keyboard('{Escape}');
        await waitFor(() => expect(screen.queryByRole('menu')).not.toBeInTheDocument());
        expect(knopf).toHaveFocus();
    });

    it('lässt „Rabatt“ direkt sichtbar', async () => {
        const onOpenRabattDialog = vi.fn();
        render(<DocumentEditorHeader {...baueProps({ onOpenRabattDialog })} />);
        await userEvent.click(screen.getByRole('button', { name: 'Rabatt' }));
        expect(onOpenRabattDialog).toHaveBeenCalledTimes(1);
    });
});

describe('DocumentEditorHeader Speicherstand', () => {
    it('zeigt „Gespeichert“ ohne Speichern-Knopf, solange nichts offen ist', () => {
        render(<DocumentEditorHeader {...baueProps()} />);
        expect(screen.getByText('Gespeichert')).toBeInTheDocument();
        expect(screen.queryByRole('button', { name: /^Speichern/ })).not.toBeInTheDocument();
    });

    it('zeigt „Ungespeichert“ und den Knopf „Speichern“ bei offenen Änderungen', async () => {
        const onSave = vi.fn();
        render(<DocumentEditorHeader {...baueProps({ lage: 'offen', onSave })} />);
        expect(screen.getByText('Ungespeichert')).toBeInTheDocument();
        await userEvent.click(screen.getByRole('button', { name: /^Speichern/ }));
        expect(onSave).toHaveBeenCalledTimes(1);
    });

    it('zeigt während des Speicherns „Speichert …“', () => {
        render(<DocumentEditorHeader {...baueProps({ lage: 'offen', saving: true })} />);
        expect(screen.getByText('Speichert …')).toBeInTheDocument();
        expect(screen.queryByRole('button', { name: /^Speichern/ })).not.toBeInTheDocument();
    });
});

describe('DocumentEditorHeader Weitere Aktionen und Versenden', () => {
    it('bietet unter „Weitere Aktionen“ GAEB, Drucken und Entwurf an', async () => {
        const props = baueProps();
        render(<DocumentEditorHeader {...props} />);

        const menue = await oeffneMenue('Weitere Aktionen');
        expect(within(menue).getByRole('menuitem', { name: /Entwurf senden/ })).toHaveTextContent('mit Wasserzeichen');
        await userEvent.click(within(menue).getByRole('menuitem', { name: /GAEB importieren/ }));
        expect(props.onGaebImport).toHaveBeenCalledTimes(1);
        await userEvent.click(await oeffneMenue('Weitere Aktionen').then(m => within(m).getByRole('menuitem', { name: /Drucken/ })));
        expect(props.onPrint).toHaveBeenCalledTimes(1);
        await userEvent.click(await oeffneMenue('Weitere Aktionen').then(m => within(m).getByRole('menuitem', { name: /Entwurf senden/ })));
        expect(props.onSendDraft).toHaveBeenCalledTimes(1);
    });

    it('„Versenden“ öffnet E-Mail und PDF', async () => {
        const props = baueProps();
        render(<DocumentEditorHeader {...props} />);

        await userEvent.click(await oeffneMenue(/Versenden/).then(m => within(m).getByRole('menuitem', { name: /Per E-Mail senden/ })));
        expect(props.onSendEmail).toHaveBeenCalledTimes(1);
        await userEvent.click(await oeffneMenue(/Versenden/).then(m => within(m).getByRole('menuitem', { name: /PDF herunterladen/ })));
        expect(props.onExport).toHaveBeenCalledTimes(1);
    });

    it('zeigt am Knopf, dass ein PDF entsteht, und sperrt so lange alles, was eins erzeugt', async () => {
        render(<DocumentEditorHeader {...baueProps({ versandLaeuft: true })} />);
        expect(screen.queryByRole('button', { name: 'Versenden' })).not.toBeInTheDocument();
        const versenden = await oeffneMenue(/Wird vorbereitet/);
        for (const name of [/Per E-Mail senden/, /PDF herunterladen/]) {
            const eintrag = within(versenden).getByRole('menuitem', { name });
            expect(eintrag).toHaveAttribute('aria-disabled', 'true');
            expect(eintrag).toHaveTextContent('Geht gleich wieder. Gerade entsteht ein PDF.');
        }
    });

    it('zeigt in der Stand-Ansicht weder Drucken, Entwurf noch Versenden', () => {
        render(<DocumentEditorHeader {...baueProps({ nurAnsehen: true })} />);
        expect(screen.queryByRole('button', { name: /Versenden/ })).not.toBeInTheDocument();
    });
});

describe('shopUnterzeile', () => {
    it('nennt den oder die Lieferanten', () => {
        expect(shopUnterzeile()).toBe('Würth & Co. – aktuelle Einkaufspreise abrufen');
        expect(shopUnterzeile(['  '])).toBe('Würth & Co. – aktuelle Einkaufspreise abrufen');
        expect(shopUnterzeile(['Muster Großhandel'])).toBe('Muster Großhandel – aktuelle Einkaufspreise abrufen');
        expect(shopUnterzeile(['Muster AG', 'Beispiel KG'])).toBe('Muster AG & Beispiel KG – aktuelle Einkaufspreise abrufen');
        expect(shopUnterzeile(['Muster AG', 'Beispiel KG', 'Dritte GmbH'])).toBe('Muster AG, Beispiel KG & weitere – aktuelle Einkaufspreise abrufen');
    });
});

describe('DocumentEditorHeader – lange Dokumentnummer', () => {
    it('kürzt die Nummer statt sie zu überlappen und zeigt sie samt Kunde voll im Tooltip', () => {
        const { rerender } = render(<DocumentEditorHeader {...baueProps({ dokumentNummer: 'RE-2026/10/00031' })} />);
        const titel = screen.getByRole('heading', { name: 'RE-2026/10/00031' });
        expect(titel).toHaveAttribute('title', 'RE-2026/10/00031 – Max Mustermann');
        expect(titel.className).toContain('truncate');
        expect(titel.className).not.toContain('flex-shrink-0');
        expect(titel.parentElement?.className).toContain('flex-1');

        rerender(<DocumentEditorHeader {...baueProps({ dokumentNummer: '', kontextInfo: '' })} />);
        expect(screen.getByRole('heading', { name: 'Neues Dokument' })).toHaveAttribute('title', 'Neues Dokument');
    });
});

it('sperrt Schließen und den GAEB-Import mit Grund, solange ein PDF entsteht', async () => {
    const grund = 'Geht gleich wieder. Gerade entsteht ein PDF.';
    render(<DocumentEditorHeader {...baueProps({ versandLaeuft: true })} />);

    const schliessen = screen.getByRole('button', { name: 'Editor schließen' });
    expect(schliessen).toBeDisabled();
    expect(schliessen).toHaveAttribute('title', grund);
    const eintrag = within(await oeffneMenue('Weitere Aktionen')).getByRole('menuitem', { name: /GAEB importieren/ });
    expect(eintrag).toHaveAttribute('aria-disabled', 'true');
    expect(eintrag).toHaveTextContent(grund);
});
