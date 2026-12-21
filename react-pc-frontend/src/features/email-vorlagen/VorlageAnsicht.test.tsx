import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../components/ui/toast';
import { VorlageAnsicht } from './VorlageAnsicht';
import type { EmailTemplate } from './typen';

// DSGVO: nur Dummy-Daten.
const VORLAGE: EmailTemplate = {
  id: 1,
  dokumentTyp: 'RECHNUNG',
  kategorie: 'DOKUMENT',
  name: 'Rechnung Standard',
  subjectTemplate: 'Rechnung {{DOKUMENTNUMMER}}',
  htmlBody: '<p>Hallo Max Mustermann</p>',
  aktiv: true
};

function rendere() {
  return render(
    <ToastProvider>
      <VorlageAnsicht
        template={VORLAGE}
        dokumenttypLabel="Rechnung"
        kategorie="DOKUMENT"
        useSampleData
        onToggleSample={() => {}}
      />
    </ToastProvider>
  );
}

function zwischenablage(writeText: (text: string) => Promise<void>) {
  Object.defineProperty(navigator, 'clipboard', { value: { writeText }, configurable: true });
}

const ORIGINAL_CLIPBOARD = Object.getOwnPropertyDescriptor(navigator, 'clipboard');

describe('VorlageAnsicht', () => {
  afterEach(() => {
    vi.restoreAllMocks();
    if (ORIGINAL_CLIPBOARD) Object.defineProperty(navigator, 'clipboard', ORIGINAL_CLIPBOARD);
    else delete (navigator as { clipboard?: unknown }).clipboard;
  });

  it('kopiert den Text und zeigt den Haken in Erfolgsfarbe', async () => {
    const user = userEvent.setup();
    rendere();
    const writeText = vi.fn(() => Promise.resolve());
    zwischenablage(writeText);

    await user.click(screen.getByRole('button', { name: 'Text kopieren' }));

    expect(writeText).toHaveBeenCalledWith(expect.stringContaining('Hallo Max Mustermann'));
    const knopf = await screen.findByRole('button', { name: 'Text kopiert' });
    expect(knopf).toHaveTextContent('Kopiert');
    expect(knopf).not.toHaveTextContent('!');
    expect(knopf.querySelector('svg')).toHaveClass('text-emerald-600');
  });

  it('meldet per Toast, wenn das Kopieren nicht klappt', async () => {
    const user = userEvent.setup();
    rendere();
    zwischenablage(() => Promise.reject(new Error('NotAllowedError')));

    await user.click(screen.getByRole('button', { name: 'HTML kopieren' }));

    expect(
      await screen.findByText('Kopieren hat nicht geklappt. Bitte den Text von Hand markieren und kopieren.')
    ).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'HTML kopieren' })).toBeInTheDocument();
  });
});
