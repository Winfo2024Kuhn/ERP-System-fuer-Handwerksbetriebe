import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { FarbWahl } from './FarbWahl';

const farbe = (name: string) => screen.getByRole('radio', { name });

describe('FarbWahl', () => {
  it('zeigt alle drei Farben und hakt die gewählte ab', async () => {
    const onChange = vi.fn();
    render(<FarbWahl beschriftung="Farbe" wert="SCHLICHT" onChange={onChange} />);
    expect(screen.getAllByRole('radio').map((r) => r.getAttribute('aria-label'))).toEqual(['Firmenfarbe', 'Hell', 'Weiß']);
    expect(farbe('Weiß')).toBeChecked();
    expect(farbe('Weiß').querySelector('.lucide-check')).not.toBeNull();
    expect(farbe('Hell').querySelector('.lucide-check')).toBeNull();
    await userEvent.click(farbe('Hell'));
    expect(onChange).toHaveBeenCalledExactlyOnceWith('HELL');
  });
  it('wandert mit den Pfeiltasten und wählt dabei', async () => {
    const onChange = vi.fn();
    render(<FarbWahl beschriftung="Farbe" wert="SCHLICHT" onChange={onChange} />);
    await userEvent.tab();
    expect(farbe('Weiß')).toHaveFocus();
    await userEvent.keyboard('{ArrowRight}');
    expect(farbe('Firmenfarbe')).toHaveFocus();
    expect(onChange).toHaveBeenLastCalledWith('KRAEFTIG');
  });
  it('hakt bei gemischten Farben nichts ab und bleibt erreichbar', async () => {
    render(<FarbWahl beschriftung="Farbe" wert={null} onChange={vi.fn()} />);
    for (const r of screen.getAllByRole('radio')) expect(r).not.toBeChecked();
    await userEvent.tab();
    expect(farbe('Firmenfarbe')).toHaveFocus();
  });
});
