import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { VorlagenListe } from './VorlagenListe';
import type { EmailTemplate } from './typen';

// DSGVO: nur Dummy-Daten.
function vorlage(id: number, name: string): EmailTemplate {
  return { id, dokumentTyp: 'RECHNUNG', kategorie: 'DOKUMENT', name, subjectTemplate: 'Betreff', htmlBody: '<p>Hallo</p>', aktiv: true };
}

function rendere(props: Partial<Parameters<typeof VorlagenListe>[0]> = {}) {
  return render(
    <VorlagenListe
      templates={[vorlage(1, 'Rechnung Standard')]}
      aktiveVorlage={null}
      bearbeitet={false}
      ladeFehler={false}
      onNeuLaden={() => {}}
      dokumenttypLabel={() => 'Rechnung'}
      dokumenttypKategorie={() => 'DOKUMENT'}
      onSelect={() => {}}
      {...props}
    />
  );
}

describe('VorlagenListe', () => {
  it('benennt die Symbol-Knöpfe einer Karte mit dem Namen der Vorlage', async () => {
    const user = userEvent.setup();
    const onEdit = vi.fn();
    const onDelete = vi.fn();
    const onSelect = vi.fn();
    rendere({ onEdit, onDelete, onSelect });

    await user.click(screen.getByRole('button', { name: 'Vorlage „Rechnung Standard“ bearbeiten' }));
    await user.click(screen.getByRole('button', { name: 'Vorlage „Rechnung Standard“ löschen' }));

    expect(onEdit).toHaveBeenCalledWith(expect.objectContaining({ id: 1 }));
    expect(onDelete).toHaveBeenCalledWith(expect.objectContaining({ id: 1 }));
    expect(onSelect).not.toHaveBeenCalled();
  });

  it('sagt bei leerer Liste nach Ladefehler, dass nichts geladen wurde, statt „Noch keine Vorlagen“', () => {
    rendere({ templates: [], ladeFehler: true });

    expect(screen.getByText('Mailtexte konnten nicht geladen werden.')).toBeInTheDocument();
    expect(screen.queryByText('Noch keine Vorlagen.')).toBeNull();
  });

  it('bietet nach Ladefehler „Erneut laden“ an', async () => {
    const user = userEvent.setup();
    const onNeuLaden = vi.fn();
    rendere({ templates: [], ladeFehler: true, onNeuLaden });

    await user.click(screen.getByRole('button', { name: 'Erneut laden' }));

    expect(onNeuLaden).toHaveBeenCalledTimes(1);
  });

  it('zeigt ab vier Vorlagen eine Suche und duzt im Hinweis', () => {
    rendere({ templates: [1, 2, 3, 4].map((id) => vorlage(id, `Vorlage ${id}`)) });

    expect(screen.getByPlaceholderText('Vorlage suchen…')).toBeInTheDocument();
    expect(screen.getByText(/kannst du genau eine/)).toBeInTheDocument();
  });
});
