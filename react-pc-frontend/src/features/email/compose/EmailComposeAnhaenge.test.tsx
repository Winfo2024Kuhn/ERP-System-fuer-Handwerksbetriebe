import { render, screen } from '@testing-library/react';
import { expect, it, vi } from 'vitest';
import { AutomatischAngehaengt } from './EmailComposeAnhaenge';

it('zeigt den Hinweis zum Anhang unter dem Dateinamen, nur wenn es einen gibt', () => {
    const { rerender } = render(<AutomatischAngehaengt beschriftung="ENTWURF_Angebot_AG-1.pdf" hinweis="Nur zur Ansicht." onPdfVorschau={vi.fn()} />);
    expect(screen.getByText('Nur zur Ansicht.')).toBeInTheDocument();

    rerender(<AutomatischAngehaengt beschriftung="Angebot_AG-1.pdf" onPdfVorschau={vi.fn()} />);
    expect(screen.queryByText('Nur zur Ansicht.')).not.toBeInTheDocument();
});
