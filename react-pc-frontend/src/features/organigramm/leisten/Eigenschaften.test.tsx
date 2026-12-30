import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { ConfirmProvider } from '../../../components/ui/confirm-dialog';
import { ToastProvider } from '../../../components/ui/toast';
import { testInhalt, testKarte } from '../testDaten';
import type { Karte } from '../typen';
import { useEditorAktionen } from '../useEditorAktionen';
import { useEditorVerlauf } from '../useEditorVerlauf';
import { Eigenschaften } from './Eigenschaften';

const FIRMA = { name: 'Mustermann Metallbau', farbe: '#500010', logoVorhanden: false };
const BAUSTEINE = { mitarbeiter: [], abteilungen: [], positionen: [] };
const START = [
  testKarte('abt', 100, 40, { art: 'ABTEILUNG', titel: 'Werkstatt', stil: 'KRAEFTIG' }),
  testKarte('a', 20, 100, { art: 'MITARBEITER', titel: 'Max Mustermann', gesperrt: true }),
  testKarte('b', 100, 100, { art: 'MITARBEITER', titel: 'Erika Musterfrau' }),
  testKarte('c', 180, 100, { art: 'POSITION', titel: null, rolle: 'Bauleiter', offen: true }),
];

function Leiste({ karten, gewaehlt }: { karten: Karte[]; gewaehlt: string[] }) {
  const inhalt = testInhalt({ karten });
  const verlauf = useEditorVerlauf(inhalt, inhalt);
  const auswahl = { karten: new Set(gewaehlt), linien: new Set<string>() };
  const aktionen = useEditorAktionen({
    verlauf, auswahl, setAuswahl: vi.fn(), bausteine: BAUSTEINE, firma: FIRMA, untergebeneMitnehmen: false, sichtMitte: () => ({ x: 0, y: 0 }),
  });
  return (
    <>
      <Eigenschaften verlauf={verlauf} auswahl={auswahl} bausteine={BAUSTEINE} aktionen={aktionen} farbe={FIRMA.farbe} onUngueltig={vi.fn()} onZuklappen={vi.fn()} />
      <button type="button" onClick={verlauf.rueckgaengig}>Zurück</button>
      <output aria-label="Farben">{verlauf.inhalt.karten.map((k) => k.stil).join(' ')}</output>
    </>
  );
}
const zeige = (gewaehlt: string[], karten = START) => render(<ToastProvider><ConfirmProvider><Leiste karten={karten} gewaehlt={gewaehlt} /></ConfirmProvider></ToastProvider>);
const wahl = (name: string) => within(screen.getByRole('radiogroup', { name }));
const farben = () => screen.getByLabelText('Farben').textContent;
const klick = (element: HTMLElement) => userEvent.click(element);
const davor = (a: Element, b: Element) => (a.compareDocumentPosition(b) & Node.DOCUMENT_POSITION_FOLLOWING) !== 0;

describe('Farbe einer Karte', () => {
  it('steht vor dem Namen und zeigt die echte Firmenfarbe', () => {
    zeige(['b']);
    const gruppe = screen.getByRole('radiogroup', { name: 'Farbe' });
    expect(davor(gruppe, screen.getByLabelText('Name'))).toBe(true);
    expect(gruppe.closest<HTMLElement>('[style]')?.style.getPropertyValue('--org-farbe')).toBe('#500010');
  });

  it('färbt nur diese Karte, „Für alle Mitarbeiter“ übernimmt sie in einem Schritt für die Gruppe', async () => {
    zeige(['b']);
    expect(screen.queryByRole('button', { name: 'Für alle Mitarbeiter' })).not.toBeInTheDocument();
    await klick(wahl('Farbe').getByRole('radio', { name: 'Hell' }));
    expect(farben()).toBe('KRAEFTIG SCHLICHT HELL SCHLICHT');
    await klick(screen.getByRole('button', { name: 'Für alle Mitarbeiter' }));
    expect(farben()).toBe('KRAEFTIG HELL HELL HELL');
    expect(screen.queryByRole('button', { name: 'Für alle Mitarbeiter' })).not.toBeInTheDocument();
    await klick(screen.getByRole('button', { name: 'Zurück' }));
    expect(farben()).toBe('KRAEFTIG SCHLICHT HELL SCHLICHT');
  });

  it('lässt sich auch bei einer festgesetzten Karte ändern', async () => {
    zeige(['a']);
    await klick(wahl('Farbe').getByRole('radio', { name: 'Firmenfarbe' }));
    expect(farben()).toBe('KRAEFTIG KRAEFTIG SCHLICHT SCHLICHT');
  });

  it('bietet bei einer Abteilung „Für alle Abteilungen“ an', async () => {
    zeige(['abt'], [...START, testKarte('abt2', 200, 40, { art: 'ABTEILUNG', titel: 'Büro', stil: 'HELL' })]);
    await klick(screen.getByRole('button', { name: 'Für alle Abteilungen' }));
    expect(farben()).toBe('KRAEFTIG SCHLICHT SCHLICHT SCHLICHT KRAEFTIG');
  });

  it('sagt nur bei der offenen Stelle, wann die Farbe zu sehen ist', () => {
    const satz = 'Die Farbe siehst du, sobald die Stelle besetzt ist.';
    const { unmount } = zeige(['c']);
    expect(screen.getByText(satz)).toBeInTheDocument();
    unmount();
    zeige(['b']);
    expect(screen.queryByText(satz)).not.toBeInTheDocument();
  });
});

describe('Farbe mehrerer Karten', () => {
  it('hakt bei gemischten Farben nichts ab und färbt alle gewählten', async () => {
    zeige(['abt', 'a']);
    const gruppe = wahl('Farbe');
    expect(davor(screen.getByRole('radiogroup', { name: 'Farbe' }), screen.getByText('Ausrichten'))).toBe(true);
    for (const r of gruppe.getAllByRole('radio')) expect(r).not.toBeChecked();
    await klick(gruppe.getByRole('radio', { name: 'Hell' }));
    expect(farben()).toBe('HELL HELL SCHLICHT SCHLICHT');
    expect(gruppe.getByRole('radio', { name: 'Hell' })).toBeChecked();
  });
});

describe('Farben auf dem ganzen Blatt', () => {
  it('setzt Abteilungen und Mitarbeiter getrennt, auf einmal', async () => {
    zeige([]);
    expect(davor(screen.getByRole('radiogroup', { name: 'Farbe der Abteilungen' }), screen.getByLabelText('Titel'))).toBe(true);
    expect(wahl('Farbe der Abteilungen').getByRole('radio', { name: 'Firmenfarbe' })).toBeChecked();
    await klick(wahl('Farbe der Mitarbeiter').getByRole('radio', { name: 'Hell' }));
    expect(farben()).toBe('KRAEFTIG HELL HELL HELL');
    await klick(screen.getByRole('button', { name: 'Zurück' }));
    expect(farben()).toBe('KRAEFTIG SCHLICHT SCHLICHT SCHLICHT');
  });

  it('lässt die Zeile einer leeren Gruppe weg', () => {
    zeige([], START.slice(1));
    expect(screen.queryByRole('radiogroup', { name: 'Farbe der Abteilungen' })).not.toBeInTheDocument();
    expect(screen.getByRole('radiogroup', { name: 'Farbe der Mitarbeiter' })).toBeInTheDocument();
  });
});
