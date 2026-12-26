import { useState } from 'react';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { AufbauAuswahl } from './AufbauAuswahl';
import type { AufbauId } from './signaturDaten';

function Probe({ beispiele }: { beispiele: { id: AufbauId; html: string }[] | null }) {
    const [wert, setWert] = useState<AufbauId>('klassisch-foto');
    return <AufbauAuswahl wert={wert} beispiele={beispiele} onChange={setWert} />;
}

describe('AufbauAuswahl', () => {
    it('zeigt fünf Aufbauten und „Eigenes HTML“, Pfeiltasten wechseln reihum', async () => {
        const user = userEvent.setup();
        render(<Probe beispiele={[{ id: 'kompakt', html: '<p>Beispiel kompakt</p>' }]} />);
        expect(screen.getAllByRole('radio')).toHaveLength(6);
        screen.getByRole('radio', { name: /Klassisch mit Foto/ }).focus();
        await user.keyboard('{ArrowLeft}');
        expect(screen.getByRole('radio', { name: /Eigenes HTML/ })).toBeChecked();
        expect(screen.getByRole('radio', { name: /Eigenes HTML/ })).toHaveFocus();
        await user.keyboard('{ArrowRight}');
        expect(screen.getByRole('radio', { name: /Klassisch mit Foto/ })).toBeChecked();
    });

    it('bleibt ohne Beispiele bedienbar', async () => {
        render(<Probe beispiele={null} />);
        await userEvent.click(screen.getByRole('radio', { name: /Mit Banner/ }));
        expect(screen.getByRole('radio', { name: /Mit Banner/ })).toBeChecked();
    });
});
