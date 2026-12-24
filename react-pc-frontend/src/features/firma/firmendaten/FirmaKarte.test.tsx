import type { ReactNode } from 'react';
import { render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ConfirmProvider } from '../../../components/ui/confirm-dialog';
import { ToastProvider } from '../../../components/ui/toast';
import type { FirmenEntwurf } from '../firmaTypen';
import { UnfallversicherungReiter } from '../UnfallversicherungReiter';
import type { FirmaEntwurfSteuerung } from './firmaEntwurfSteuerung';
import { LogoThema } from './LogoThema';
import { MahnverfahrenThema } from './MahnverfahrenThema';

const firma = { id: 1, firmenname: 'Mustermann Metallbau', logoDateiname: 'logo.png', mahnverfahrenAktiv: true, tageBisZahlungserinnerung: '7', tageBisErsteMahnung: '7', tageBisZweiteMahnung: '7', mahnverfahrenNeuesZahlungszielTage: '7', bgSatzOverride: '' } as unknown as FirmenEntwurf;
const entwurf = (speichert: boolean): FirmaEntwurfSteuerung => ({ firma, aendern: vi.fn(), ungespeichert: true, speichert, verwerfen: vi.fn(), onSpeichern: vi.fn() });
const zeige = (inhalt: ReactNode) => render(<ToastProvider><ConfirmProvider>{inhalt}</ConfirmProvider></ToastProvider>);

afterEach(() => vi.unstubAllGlobals());

// Die Antwort des Servers ersetzt den ganzen Entwurf: Was währenddessen eingegeben würde, ginge verloren.
describe.each([[true, 'gesperrt'], [false, 'bedienbar']])('Firma, speichert=%s: Felder sind %s', (speichert) => {
    const pruefe = (element: HTMLElement) => (speichert ? expect(element).toBeDisabled() : expect(element).toBeEnabled());

    it('Mahnverfahren samt Schalter im Kartenkopf', () => {
        zeige(<MahnverfahrenThema entwurf={entwurf(speichert)} />);
        pruefe(screen.getByRole('switch', { name: 'Automatisch mahnen' }));
        pruefe(screen.getByRole('textbox', { name: 'Tage nach Fälligkeit' }));
    });

    it('Logo und Farbwahl', () => {
        zeige(<LogoThema entwurf={entwurf(speichert)} logo={{ logoSrc: null, laedtHoch: false, hochladen: vi.fn(), loeschen: vi.fn() }} />);
        pruefe(screen.getByRole('button', { name: 'Logo ersetzen' }));
        pruefe(screen.getByLabelText('Logo-Datei auswählen'));
        pruefe(screen.getByRole('button', { name: 'Löschen' }));
        pruefe(screen.getByRole('button', { name: 'Firmenfarbe wählen' }));
    });

    it('Gewerk-Auswahl der Unfallversicherung', async () => {
        vi.stubGlobal('fetch', vi.fn(() => new Promise(() => {})));
        zeige(<UnfallversicherungReiter thema="gewerk" entwurf={entwurf(speichert)} gewerke={[]} onSpeichern={async () => true} />);
        pruefe(screen.getByRole('combobox', { name: 'Gewerk' }));
        pruefe(screen.getByRole('textbox', { name: 'Eigener Satz, solange kein Bescheid vorliegt' }));
    });
});
