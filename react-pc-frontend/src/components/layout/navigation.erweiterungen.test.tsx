import { fireEvent, render, screen, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { FinanzenSchutz } from '../../features/finanzen/FinanzenSchutz';
import { ZeiterfassungSchutz } from '../../features/zeiterfassung/ZeiterfassungSchutz';
import { MobileBottomNav } from './MobileBottomNav';
import { NAVIGATION, NUR_ADMIN_PFADE, istFinanzenPfad, istZeiterfassungPfad } from './navigation';
import { RibbonNavigation } from './RibbonNav';

/** Menü und Bereichsschutz mit einer erfundenen Erweiterung. */
const { rechte } = vi.hoisted(() => ({ rechte: { isAdmin: false, zeit: false, finanzen: false } }));
vi.mock('../../erweiterungen/gefunden', async () => {
    const { beispielErweiterung, beispielMenuepunkt } = await import('../../test/beispielErweiterung');
    const seite = () => null;
    return {
        ERWEITERUNGEN: [beispielErweiterung({
            seiten: [
                { pfad: '/erweiterungen/beispiel/plan', seite },
                { pfad: '/erweiterungen/beispiel/planung', seite },
                { pfad: '/erweiterungen/beispiel/maschinen', seite },
                { pfad: '/erweiterungen/beispiel/geheim', seite, nurAdmin: true },
                { pfad: '/erweiterungen/beispiel/zahlen', seite },
                { pfad: '/erweiterungen/beispiel/stunden', seite },
            ],
            menue: [
                beispielMenuepunkt({ kategorie: 'Vorlagen & Stammdaten', gruppe: 'Katalog' }, 'plan', 'Planvorlagen'),
                beispielMenuepunkt(),
                beispielMenuepunkt({ kategorie: 'Werkstatt', gruppe: 'Geräte' }, 'maschinen', 'Maschinen'),
                beispielMenuepunkt({ kategorie: 'Werkstatt', gruppe: 'Geräte' }, 'geheim', 'Geheimliste'),
                beispielMenuepunkt({ kategorie: 'Finanzen & Controlling', gruppe: 'Auswertung' }, 'zahlen', 'Werkzahlen'),
                beispielMenuepunkt({ kategorie: 'Zeiterfassung', gruppe: 'Berichte' }, 'stunden', 'Werkstunden'),
            ],
        })],
    };
});
vi.mock('../../auth/AuthContext', () => ({ useAuth: () => ({ isAdmin: rechte.isAdmin, user: null, logout: vi.fn() }) }));
vi.mock('../../features/telefon/useTelefonBerechtigung', () => ({ useTelefonBerechtigung: () => false }));
vi.mock('../../features/telefon/useNeueSprachnachrichten', () => ({ useNeueSprachnachrichten: () => 0 }));
vi.mock('../../features/ki/useKiAktiv', () => ({ useKiFunktionAktiv: () => false }));
vi.mock('../../features/zeiterfassung/useZeiterfassungSichtbarkeit', () => ({ useZeiterfassungSichtbarkeit: () => rechte.zeit }));
vi.mock('../../features/finanzen/useFinanzenSichtbarkeit', () => ({ useFinanzenSichtbarkeit: () => rechte.finanzen }));
vi.mock('./NotificationBell', () => ({ NotificationBell: () => null }));

const zeige = (inhalt: React.ReactNode, pfad = '/projekte') => render(<MemoryRouter initialEntries={[pfad]}>{inhalt}</MemoryRouter>);

beforeEach(() => Object.assign(rechte, { isAdmin: false, zeit: false, finanzen: false }));

describe('Erweiterungen: Menüdaten und Rechte', () => {
    it('stehen im Menü, die neue Kategorie hinten', () => {
        expect(NAVIGATION.at(-1)!.category).toBe('Werkstatt');
        expect(NUR_ADMIN_PFADE.has('/erweiterungen/beispiel/geheim')).toBe(true);
        expect(NUR_ADMIN_PFADE.has('/erweiterungen/beispiel/maschinen')).toBe(false);
    });

    it('erben den Schutz von Finanzen und Zeiterfassung, auch für Unterseiten', () => {
        expect(istFinanzenPfad('/erweiterungen/beispiel/zahlen/7')).toBe(true);
        expect(istZeiterfassungPfad('/erweiterungen/beispiel/stunden')).toBe(true);
        expect(istFinanzenPfad('/erweiterungen/beispiel/planung')).toBe(false);
        expect(istZeiterfassungPfad('/erweiterungen/beispiel/planung')).toBe(false);
    });

    it('sperren die Seite ohne Recht und zeigen sie mit Recht', () => {
        const inhalt = <ZeiterfassungSchutz><FinanzenSchutz><p>Seiteninhalt</p></FinanzenSchutz></ZeiterfassungSchutz>;
        for (const pfad of ['/erweiterungen/beispiel/zahlen', '/erweiterungen/beispiel/stunden']) {
            Object.assign(rechte, { zeit: false, finanzen: false });
            const ohne = zeige(inhalt, pfad);
            expect(screen.queryByText('Seiteninhalt')).toBeNull();
            ohne.unmount();
            Object.assign(rechte, { zeit: true, finanzen: true });
            const mit = zeige(inhalt, pfad);
            expect(screen.getByText('Seiteninhalt')).toBeInTheDocument();
            mit.unmount();
        }
    });
});

describe('Erweiterungen in der Menüleiste', () => {
    it('zeigt den Eintrag in der bestehenden Gruppe', () => {
        zeige(<RibbonNavigation />);
        expect(screen.getByRole('link', { name: 'Werkplanung' })).toHaveAttribute('href', '/erweiterungen/beispiel/planung');
        expect(screen.getAllByText('Planung')).toHaveLength(1);
    });

    it('öffnet die neue Kategorie, die Admin-Seite nur für Admins', () => {
        const { unmount } = zeige(<RibbonNavigation />);
        fireEvent.click(screen.getByRole('button', { name: 'Werkstatt' }));
        expect(screen.getByRole('link', { name: 'Maschinen' })).toBeInTheDocument();
        expect(screen.queryByRole('link', { name: 'Geheimliste' })).toBeNull();
        unmount();

        rechte.isAdmin = true;
        zeige(<RibbonNavigation />);
        fireEvent.click(screen.getByRole('button', { name: 'Werkstatt' }));
        expect(screen.getByRole('link', { name: 'Geheimliste' })).toBeInTheDocument();
    });

    it('markiert auf einer Seite der Erweiterung ihre Kategorie', () => {
        zeige(<RibbonNavigation />, '/erweiterungen/beispiel/maschinen');
        expect(screen.getByRole('link', { name: 'Maschinen' })).toBeInTheDocument();
    });

    it('verwechselt beim Markieren ähnlich beginnende Adressen nicht, Unterseiten zählen mit', () => {
        for (const pfad of ['/erweiterungen/beispiel/planung', '/erweiterungen/beispiel/planung/7']) {
            const { unmount } = zeige(<RibbonNavigation />, pfad);
            expect(screen.getByRole('link', { name: 'Werkplanung' })).toBeInTheDocument();
            expect(screen.queryByRole('link', { name: 'Planvorlagen' })).toBeNull();
            unmount();
        }
    });

    it.each([
        ['/artikel/7', 'Artikel'], ['/kostenstellen/7', 'Kostenstellen'], ['/emails/inbox', 'E-Mail Center'], ['/emails/inbox/7', 'E-Mail Center'],
    ])('markiert Core-Seiten weiter wie bisher: %s', (pfad, eintrag) => {
        rechte.finanzen = true;
        zeige(<RibbonNavigation />, pfad);
        expect(screen.getByRole('link', { name: eintrag })).toBeInTheDocument();
    });

    it('zeigt Finanzen und Zeiterfassung nur mit Recht', () => {
        const { unmount } = zeige(<RibbonNavigation />);
        fireEvent.click(screen.getByRole('button', { name: 'Zeiterfassung' }));
        expect(screen.queryByRole('link', { name: 'Werkstunden' })).toBeNull();
        expect(screen.queryByRole('button', { name: 'Finanzen & Controlling' })).toBeNull();
        unmount();

        Object.assign(rechte, { zeit: true, finanzen: true });
        zeige(<RibbonNavigation />);
        fireEvent.click(screen.getByRole('button', { name: 'Zeiterfassung' }));
        expect(screen.getByRole('link', { name: 'Werkstunden' })).toBeInTheDocument();
        fireEvent.click(screen.getByRole('button', { name: 'Finanzen & Controlling' }));
        expect(screen.getByRole('link', { name: 'Werkzahlen' })).toBeInTheDocument();
    });
});

describe('Erweiterungen in der Handy-Leiste', () => {
    function oeffneMehr() {
        zeige(<MobileBottomNav />);
        fireEvent.click(screen.getByRole('button', { name: /Mehr/ }));
        return within(screen.getByRole('heading', { name: 'Weitere Bereiche' }).closest('div.fixed') as HTMLElement);
    }

    it('stehen unter „Mehr“ nach Kategorie, ohne Rechte nur die freien', () => {
        const mehr = oeffneMehr();
        expect(mehr.getByText('Werkstatt')).toBeInTheDocument();
        expect(mehr.getByRole('link', { name: 'Maschinen' })).toHaveAttribute('href', '/erweiterungen/beispiel/maschinen');
        expect(mehr.getByRole('link', { name: 'Werkplanung' })).toBeInTheDocument();
        for (const name of ['Geheimliste', 'Werkzahlen', 'Werkstunden']) expect(mehr.queryByRole('link', { name })).toBeNull();
    });

    it('zeigt mit allen Rechten alle', () => {
        Object.assign(rechte, { isAdmin: true, zeit: true, finanzen: true });
        const mehr = oeffneMehr();
        for (const name of ['Geheimliste', 'Werkzahlen', 'Werkstunden']) expect(mehr.getByRole('link', { name })).toBeInTheDocument();
    });
});
