import { describe, it, expect, vi } from 'vitest';
import { render, screen, fireEvent } from '@testing-library/react';
import { StammdatenSpeicherWahl } from './StammdatenSpeicherWahl';

describe('StammdatenSpeicherWahl', () => {
    it('bietet für Leistungen „ändern“ und „neu“ an und meldet die Wahl', () => {
        const onModus = vi.fn();
        render(<StammdatenSpeicherWahl art="leistung" modus="aendern" onModus={onModus} />);

        const aendern = screen.getByRole('radio', { name: 'Gespeicherte Leistung überschreiben' });
        expect(aendern).toHaveAttribute('aria-checked', 'true');
        fireEvent.click(screen.getByRole('radio', { name: 'Als neue Leistung speichern' }));
        expect(onModus).toHaveBeenCalledWith('neu');
    });

    it('nennt die Wahl für Textbausteine passend', () => {
        render(<StammdatenSpeicherWahl art="textbaustein" modus="neu" onModus={() => {}} />);
        expect(screen.getByRole('radio', { name: 'Gespeicherten Textbaustein überschreiben' })).toBeInTheDocument();
        expect(screen.getByRole('radio', { name: 'Als neuen Textbaustein speichern' })).toHaveAttribute('aria-checked', 'true');
    });

    it('sperrt „ändern“ mit Grund, wenn es nichts zu ändern gibt', () => {
        const onModus = vi.fn();
        render(<StammdatenSpeicherWahl art="textbaustein" modus="neu" onModus={onModus} aendernGesperrt="Dieser Text stammt aus keinem gespeicherten Textbaustein." />);
        const aendern = screen.getByRole('radio', { name: 'Gespeicherten Textbaustein überschreiben' });
        expect(aendern).toHaveAttribute('aria-disabled', 'true');
        expect(aendern).toHaveAttribute('title', 'Dieser Text stammt aus keinem gespeicherten Textbaustein.');
        fireEvent.click(aendern);
        expect(onModus).not.toHaveBeenCalled();
    });

    it('lässt während des Speicherns nicht umschalten', () => {
        const onModus = vi.fn();
        render(<StammdatenSpeicherWahl art="leistung" modus="aendern" onModus={onModus} gesperrt />);
        fireEvent.click(screen.getByRole('radio', { name: 'Als neue Leistung speichern' }));
        expect(onModus).not.toHaveBeenCalled();
    });

    it('erklärt per Info-Knopf, was „in Stammdaten speichern“ heißt', () => {
        render(<StammdatenSpeicherWahl art="leistung" modus="aendern" onModus={() => {}} />);
        fireEvent.click(screen.getByRole('button', { name: /Was heißt „in Stammdaten speichern“\?/ }));
        expect(screen.getByText(/„Überschreiben“ ersetzt den gespeicherten Eintrag/)).toBeInTheDocument();
        expect(screen.getByText(/auch dieses Dokument/)).toBeInTheDocument();
    });
});
