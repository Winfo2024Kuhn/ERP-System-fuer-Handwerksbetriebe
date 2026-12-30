import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import type { OrganigrammBausteine } from '../typen';
import { BausteinLeiste } from './BausteinLeiste';

const bausteine: OrganigrammBausteine = {
  mitarbeiter: [
    { id: 1, name: 'Max Mustermann', positionId: null, positionName: null, abteilungen: [], geschaeftsfuehrung: false },
    { id: 2, name: 'Erika Musterfrau', positionId: null, positionName: null, abteilungen: [], geschaeftsfuehrung: false },
  ],
  abteilungen: [{ id: 5, name: 'Montage' }], positionen: [{ id: 7, name: 'Bauleiter' }],
};
const KEINE = { neueMitarbeiter: [], ausgeschieden: 0, neueAbteilungen: [], entfallen: 0 };

const zeige = (neu = KEINE as Parameters<typeof BausteinLeiste>[0]['aenderungen']) => {
  const onEinsetzen = vi.fn();
  const ansicht = render(<BausteinLeiste bausteine={bausteine} karten={[]} aenderungen={neu} onEinsetzen={onEinsetzen} onZuklappen={() => {}} />);
  return { ...ansicht, onEinsetzen, user: userEvent.setup() };
};
const kopf = (name: string) => screen.getByRole('button', { name: new RegExp(`^${name}, \\d+`) });

beforeEach(() => localStorage.clear());

describe('BausteinLeiste', () => {
  it('stellt Offene Stelle und Freies Feld nach oben, mit Anzahl im Kopf', () => {
    zeige();
    expect(screen.getAllByRole('heading', { level: 3 }).map((h) => h.textContent)).toEqual(['Offene Stelle1', 'Freies Feld1', 'Mitarbeiter2', 'Abteilungen1']);
    expect(kopf('Mitarbeiter')).toHaveAttribute('aria-expanded', 'true');
  });

  it('klappt einen Abschnitt zu und merkt sich das', async () => {
    const { user, unmount } = zeige();
    await user.click(kopf('Mitarbeiter'));
    expect(kopf('Mitarbeiter')).toHaveAttribute('aria-expanded', 'false');
    expect(screen.queryByTitle('Max Mustermann einsetzen')).not.toBeInTheDocument();
    expect(screen.getByTitle('Montage einsetzen')).toBeVisible();
    unmount();
    zeige();
    expect(kopf('Mitarbeiter')).toHaveAttribute('aria-expanded', 'false');
  });

  it('klappt bei einer Suche Abschnitte mit Treffern auf und danach wieder zu', async () => {
    const { user } = zeige();
    await user.click(kopf('Mitarbeiter'));
    const suche = screen.getByRole('searchbox', { name: 'Bausteine suchen' });
    await user.type(suche, 'erika');
    expect(screen.getByTitle('Erika Musterfrau einsetzen')).toBeVisible();
    expect(screen.queryByRole('button', { name: /^Abteilungen/ })).not.toBeInTheDocument();
    await user.clear(suche);
    expect(kopf('Mitarbeiter')).toHaveAttribute('aria-expanded', 'false');
  });

  it('zeigt am zugeklappten Kopf, dass Neues darin steckt', async () => {
    const { user } = zeige({ ...KEINE, neueMitarbeiter: [{ id: 2, name: 'Erika Musterfrau' }] });
    await user.click(kopf('Mitarbeiter'));
    expect(within(kopf('Mitarbeiter')).getByText('Neu')).toBeVisible();
  });

  it('findet Positionen über die Suche und setzt sie als offene Stelle ein', async () => {
    const { user, onEinsetzen } = zeige();
    expect(screen.queryByTitle('Bauleiter einsetzen')).not.toBeInTheDocument();
    await user.type(screen.getByRole('searchbox', { name: 'Bausteine suchen' }), 'bauleiter');
    await user.click(screen.getByTitle('Bauleiter einsetzen'));
    expect(onEinsetzen).toHaveBeenCalledWith(expect.objectContaining({ schluessel: 'p-7' }));
  });
});
