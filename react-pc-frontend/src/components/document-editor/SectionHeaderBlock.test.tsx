/**
 * Vitest-Suite fuer SectionHeaderBlock – Schwerpunkt: Startzustand.
 *
 * Ein Bauabschnitt startet zugeklappt, damit ein Dokument mit mehreren
 * Abschnitten beim Oeffnen auf einen Bildschirm passt. Der Zustand ist reine
 * Ansichtssache und wird bewusst nicht persistiert.
 *
 * DSGVO: ausschliesslich Dummy-Daten.
 */
import { describe, it, expect, vi } from 'vitest';
import { render, screen, fireEvent } from '@testing-library/react';
import { SectionHeaderBlock } from './SectionHeaderBlock';
import type { DocBlock } from './types';
import { ZiehZustandContext } from './ziehZustand';
import { abschnittsAbwurfId } from './blockVerschieben';

vi.mock('@dnd-kit/core', () => ({ useDroppable: () => ({ setNodeRef: vi.fn(), isOver: false }) }));
vi.mock('@dnd-kit/sortable', () => ({
    SortableContext: ({ children }: { children: React.ReactNode }) => <>{children}</>,
}));
vi.mock('./SortableBlock', () => ({
    SortableBlock: ({ children, block }: { children: React.ReactNode; block: { id: string } }) => <div data-block-id={block.id}>{children}</div>,
}));
vi.mock('./TextBlock', () => ({
    TextBlock: ({ block, isLocked, onUpdate, onRemove, onAuswerfen, onInStammdatenSpeichern }: {
        block: { id: string }; isLocked: boolean;
        onUpdate: (id: string, updates: object, art?: string) => void; onRemove: (id: string) => void;
        onAuswerfen?: () => void; onInStammdatenSpeichern?: (id: string) => void;
    }) => (
        <div data-testid="text" data-gesperrt={String(isLocked)}>
            <button onClick={() => onUpdate(block.id, { content: '<p>neu</p>' }, 'tippen')}>tippen</button>
            <button onClick={() => onRemove(block.id)}>löschen</button>
            {onAuswerfen && <button onClick={onAuswerfen}>auswerfen</button>}
            {onInStammdatenSpeichern && <button onClick={() => onInStammdatenSpeichern(block.id)}>stammdaten</button>}
        </div>
    ),
}));
vi.mock('./ServiceBlock', () => ({
    ServiceBlock: ({ onUpdate, verlaufsModus }: { onUpdate: (id: string, updates: object, art?: string) => void; verlaufsModus?: boolean }) => (
        <button data-testid="service" data-verlaufsmodus={String(!!verlaufsModus)}
                onClick={() => onUpdate('k1', { title: 'neu' }, 'sonstiges')} />
    ),
}));

const block: DocBlock = {
    id: 'sec', type: 'SECTION_HEADER', sectionLabel: 'Stahlbau',
    children: [{ id: 'k1', type: 'SERVICE', title: 'Träger', quantity: 1, unit: 'Stk', price: 500 }],
};

const props = {
    block, isLocked: false, isActive: false, activeEditorId: null,
    editorRefs: { current: {} } as never,
    onUpdate: vi.fn(), onUpdateChild: vi.fn(), onRemove: vi.fn(), onRemoveChild: vi.fn(),
    onEjectChild: vi.fn(), onChildModusWechsel: vi.fn(), onAlternativOeffnen: vi.fn(),
    onFocus: vi.fn(), onEditorFocus: vi.fn(),
    getPositionString: () => '1.1', sectionPosition: '1',
};

describe('SectionHeaderBlock', () => {
    it('ist beim Oeffnen zugeklappt und zeigt nur die Zusammenfassung', () => {
        render(<SectionHeaderBlock {...props} />);

        expect(screen.getByText('Stahlbau')).toBeInTheDocument();
        expect(screen.getByText(/1 Leistung/)).toBeInTheDocument();
        expect(screen.queryByTestId('service')).not.toBeInTheDocument();
    });

    it('zeigt die Kinder nach dem Aufklappen', () => {
        render(<SectionHeaderBlock {...props} />);
        fireEvent.click(screen.getByRole('button', { name: /aufklappen/i }));

        expect(screen.getByTestId('service')).toBeInTheDocument();
    });
});

describe('SectionHeaderBlock Verlaufsmodus (DOM-Vertraege fuer "Stelle zeigen")', () => {
    it('traegt data-block-id des Kindes am Kind-Wrapper', () => {
        const { container } = render(<SectionHeaderBlock {...props} />);
        fireEvent.click(screen.getByRole('button', { name: /aufklappen/i }));

        expect(container.querySelector('[data-block-id="k1"]')).not.toBeNull();
    });

    it('traegt am Namensfeld data-verlauf-feld="sectionLabel" und data-eigenes-rueckgaengig="true" nach Klick zum Bearbeiten', () => {
        render(<SectionHeaderBlock {...props} />);

        // Das Namensfeld ist erst nach Klick ein <input> - vorher ein reiner Text.
        fireEvent.click(screen.getByText('Stahlbau'));

        const input = screen.getByPlaceholderText('z.B. Rohbauarbeiten, Stahlkonstruktion...');
        expect(input).toHaveAttribute('data-verlauf-feld', 'sectionLabel');
        expect(input).toHaveAttribute('data-eigenes-rueckgaengig', 'true');
    });

    it('reicht verlaufsModus an die Kind-ServiceBlocks durch', () => {
        render(<SectionHeaderBlock {...props} verlaufsModus />);
        fireEvent.click(screen.getByRole('button', { name: /aufklappen/i }));

        expect(screen.getByTestId('service')).toHaveAttribute('data-verlaufsmodus', 'true');
    });

    it('reicht die Aenderungsart eines Kindes an onUpdateChild durch', () => {
        const onUpdateChild = vi.fn();
        render(<SectionHeaderBlock {...props} onUpdateChild={onUpdateChild} />);
        fireEvent.click(screen.getByRole('button', { name: /aufklappen/i }));

        fireEvent.click(screen.getByTestId('service'));

        expect(onUpdateChild).toHaveBeenCalledWith('sec', 'k1', { title: 'neu' }, 'sonstiges');
    });
});

describe('SectionHeaderBlock Textbaustein im Bauabschnitt', () => {
    const mitText: DocBlock = {
        ...block,
        children: [{ id: 't1', type: 'TEXT', content: '<p>Statik: Die Typenstatik liegt zugrunde.</p>' }],
    };
    const textAnbindung = {
        prepareContent: (t: string) => t,
        serializeContent: (h: string) => h,
        onInStammdatenSpeichern: vi.fn(),
    };

    it('ist bearbeitbar, löschbar, herausholbar und in die Stammdaten übernehmbar', () => {
        const onUpdateChild = vi.fn();
        const onRemoveChild = vi.fn();
        const onEjectChild = vi.fn();
        render(<SectionHeaderBlock {...props} block={mitText} textAnbindung={textAnbindung}
            onUpdateChild={onUpdateChild} onRemoveChild={onRemoveChild} onEjectChild={onEjectChild} />);
        fireEvent.click(screen.getByRole('button', { name: /aufklappen/i }));

        fireEvent.click(screen.getByRole('button', { name: 'tippen' }));
        fireEvent.click(screen.getByRole('button', { name: 'löschen' }));
        fireEvent.click(screen.getByRole('button', { name: 'auswerfen' }));
        fireEvent.click(screen.getByRole('button', { name: 'stammdaten' }));

        expect(onUpdateChild).toHaveBeenCalledWith('sec', 't1', { content: '<p>neu</p>' }, 'tippen');
        expect(onRemoveChild).toHaveBeenCalledWith('sec', 't1');
        expect(onEjectChild).toHaveBeenCalledWith('sec', 't1');
        expect(textAnbindung.onInStammdatenSpeichern).toHaveBeenCalledWith('t1');
        expect(screen.queryByText('Hinweis')).not.toBeInTheDocument();
    });

    it('reicht die Sperre an den Textbaustein durch', () => {
        render(<SectionHeaderBlock {...props} block={mitText} textAnbindung={textAnbindung} isLocked />);
        fireEvent.click(screen.getByRole('button', { name: /aufklappen/i }));

        expect(screen.getByTestId('text')).toHaveAttribute('data-gesperrt', 'true');
        expect(screen.queryByRole('button', { name: 'auswerfen' })).not.toBeInTheDocument();
    });
});

describe('SectionHeaderBlock – Bedienung', () => {
    const gemischt: DocBlock = {
        ...block,
        children: [
            { id: 'k1', type: 'SERVICE', title: 'Träger', quantity: 1, unit: 'Stk', price: 500 },
            { id: 't1', type: 'TEXT', content: '<p>Hinweis</p>' },
        ],
    };

    it('zählt zugeklappt Leistungen und Textbausteine getrennt', () => {
        render(<SectionHeaderBlock {...props} block={gemischt} />);
        expect(screen.getByText('1 Leistung, 1 Textbaustein')).toBeInTheDocument();
    });

    it('ein Klick auf eine Karte im Abschnitt macht nur die Karte aktiv, nicht den Abschnitt', () => {
        const onFocus = vi.fn();
        render(<SectionHeaderBlock {...props} onFocus={onFocus} />);
        fireEvent.click(screen.getByRole('button', { name: /aufklappen/i }));
        onFocus.mockClear();

        fireEvent.click(screen.getByTestId('service'));
        expect(onFocus).not.toHaveBeenCalledWith('sec');

        fireEvent.click(screen.getByText('Bauabschnitt 1'));
        expect(onFocus).toHaveBeenCalledWith('sec');
    });

    it('zugeklappt nimmt der Kopf gezogene Karten an und zeigt „Hier ablegen“', () => {
        render(
            <ZiehZustandContext.Provider value={{ aktivId: 'x', ueberId: abschnittsAbwurfId('sec'), danach: false, zielBehaelter: 'sec' }}>
                <SectionHeaderBlock {...props} />
            </ZiehZustandContext.Provider>,
        );
        expect(screen.getByText('Hier ablegen')).toBeInTheDocument();
        expect(screen.getByRole('button', { name: /aufklappen/i })).toBeInTheDocument();
    });
});

describe('SectionHeaderBlock heller Kopf', () => {
    it('hat benannte Knöpfe zum Einfügen, Auf-/Zuklappen, Löschen und Umbenennen', () => {
        const onAddIntoSection = vi.fn();
        render(<SectionHeaderBlock {...props} onAddIntoSection={onAddIntoSection} />);

        fireEvent.click(screen.getByRole('button', { name: 'In diesen Bauabschnitt einfügen' }));
        expect(onAddIntoSection).toHaveBeenCalledWith('sec');
        expect(screen.getByRole('button', { name: 'Aufklappen' })).toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'Bauabschnitt löschen' })).toBeInTheDocument();

        fireEvent.click(screen.getByRole('button', { name: 'Bauabschnitt „Stahlbau“ umbenennen' }));
        expect(screen.getByPlaceholderText('z.B. Rohbauarbeiten, Stahlkonstruktion...')).toHaveValue('Stahlbau');
    });

    it('zeigt ohne Namen den Hinweis „Klicken zum Benennen…“', () => {
        render(<SectionHeaderBlock {...props} block={{ ...props.block, sectionLabel: '' }} />);
        expect(screen.getByRole('button', { name: 'Bauabschnitt benennen' })).toHaveTextContent('Klicken zum Benennen…');
    });

    it('nutzt keinen dunklen Kopfbalken mehr', () => {
        const { container } = render(<SectionHeaderBlock {...props} />);
        expect(container.querySelector('.bg-slate-800')).toBeNull();
        expect(container.querySelector('.text-white')).toBeNull();
    });
});
