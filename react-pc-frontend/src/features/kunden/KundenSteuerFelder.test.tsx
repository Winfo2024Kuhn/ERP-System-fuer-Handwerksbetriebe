import { fireEvent, render, screen } from '@testing-library/react';
import { useState } from 'react';
import { describe, expect, it } from 'vitest';
import { LEITWEG_FEHLER, USTID_FEHLER, type KundenArt } from '../../lib/kundenSteuerAngaben';
import { KundenSteuerFelder, type SteuerFeld } from './KundenSteuerFelder';

function MitZustand({ art, fehlerZeigen = false, start = {} }: { art: KundenArt; fehlerZeigen?: boolean; start?: Partial<Record<SteuerFeld, string>> }) {
    const [werte, setWerte] = useState({ ustIdNr: '', leitwegId: '', ...start });
    return (
        <KundenSteuerFelder
            kundenart={art}
            ustIdNr={werte.ustIdNr}
            leitwegId={werte.leitwegId}
            onAendern={(feld, wert) => setWerte(prev => ({ ...prev, [feld]: wert }))}
            fehlerZeigen={fehlerZeigen}
        />
    );
}

describe('KundenSteuerFelder', () => {
    it('zeigt bei Privatkunden weder USt-IdNr. noch Leitweg-ID', () => {
        render(<MitZustand art="PRIVAT" />);
        expect(screen.queryByLabelText('USt-IdNr.')).not.toBeInTheDocument();
        expect(screen.queryByLabelText('Leitweg-ID')).not.toBeInTheDocument();
    });

    it('zeigt bei Firmen nur die USt-IdNr. mit Beispiel', () => {
        render(<MitZustand art="FIRMA" />);
        expect(screen.getByLabelText('USt-IdNr.')).toHaveAttribute('placeholder', 'z. B. DE123456789');
        expect(screen.queryByLabelText('Leitweg-ID')).not.toBeInTheDocument();
    });

    it('zeigt bei öffentlichen Auftraggebern Leitweg-ID und USt-IdNr.', () => {
        render(<MitZustand art="OEFFENTLICH" />);
        expect(screen.getByLabelText('Leitweg-ID')).toHaveAttribute('placeholder', 'z. B. 04011000-1234512345-06');
        expect(screen.getByLabelText('USt-IdNr.')).toBeInTheDocument();
    });

    it('prüft die USt-IdNr. beim Verlassen des Feldes und zeigt die Meldung am Feld', () => {
        render(<MitZustand art="FIRMA" />);
        const feld = screen.getByLabelText('USt-IdNr.');
        fireEvent.change(feld, { target: { value: 'DE1234' } });
        expect(screen.queryByText(USTID_FEHLER)).not.toBeInTheDocument();
        fireEvent.blur(feld);
        expect(screen.getByText(USTID_FEHLER)).toBeInTheDocument();
        expect(feld).toHaveAttribute('aria-invalid', 'true');
        expect(feld).toHaveAccessibleDescription(USTID_FEHLER);

        fireEvent.change(feld, { target: { value: 'de 123 456 789' } });
        expect(screen.queryByText(USTID_FEHLER)).not.toBeInTheDocument();
        expect(feld).toHaveAttribute('aria-invalid', 'false');
    });

    it('prüft die Prüfziffer der Leitweg-ID', () => {
        render(<MitZustand art="OEFFENTLICH" />);
        const feld = screen.getByLabelText('Leitweg-ID');
        fireEvent.change(feld, { target: { value: '04011000-1234512345-07' } });
        fireEvent.blur(feld);
        expect(screen.getByText(LEITWEG_FEHLER)).toBeInTheDocument();
        fireEvent.change(feld, { target: { value: '04011000-1234512345-06' } });
        expect(screen.queryByText(LEITWEG_FEHLER)).not.toBeInTheDocument();
    });

    it('zeigt alle Meldungen nach einem Speicherversuch, auch ohne Verlassen des Feldes', () => {
        render(<MitZustand art="OEFFENTLICH" fehlerZeigen start={{ leitwegId: 'falsch', ustIdNr: 'X' }} />);
        expect(screen.getByText(LEITWEG_FEHLER)).toBeInTheDocument();
        expect(screen.getByText(USTID_FEHLER)).toBeInTheDocument();
    });

    it('erklärt beide Felder per Info-Button', () => {
        render(<MitZustand art="OEFFENTLICH" />);
        fireEvent.click(screen.getByRole('button', { name: /Leitweg-ID/ }));
        expect(screen.getByText(/Käuferreferenz/)).toBeInTheDocument();
        fireEvent.click(screen.getByRole('button', { name: /USt-IdNr\./ }));
        expect(screen.getByText(/Bauleistungen an Baubetriebe \(§ 13b\)/)).toBeInTheDocument();
        expect(screen.queryByText(/später/)).not.toBeInTheDocument();
    });
});
