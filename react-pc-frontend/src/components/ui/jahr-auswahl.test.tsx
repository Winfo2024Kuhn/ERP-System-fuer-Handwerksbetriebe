import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { JahrRasterAuswahl } from './jahr-auswahl';

const jahre = () => screen.getAllByRole('button', { name: /^20\d\d$/ }).slice(1).map(b => b.textContent);

describe('JahrRasterAuswahl', () => {
    it('zeigt nur Jahre zwischen minYear und maxYear und meldet die Wahl als Zahl', async () => {
        const user = userEvent.setup();
        const onChange = vi.fn();
        render(<JahrRasterAuswahl value={2023} onChange={onChange} minYear={2021} maxYear={2024} />);
        expect(screen.queryByText('2020 - 2031')).toBeNull();

        await user.click(screen.getByRole('button', { name: '2023' }));
        expect(jahre()).toEqual(['2021', '2022', '2023', '2024']);
        await user.click(screen.getByRole('button', { name: '2022' }));

        expect(onChange).toHaveBeenCalledExactlyOnceWith(2022);
        expect(screen.queryByText('2020 - 2031')).toBeNull();
    });

    it('springt mit „Aktuelles Jahr“ auf heute', async () => {
        const user = userEvent.setup();
        const onChange = vi.fn();
        render(<JahrRasterAuswahl value={2016} onChange={onChange} />);
        await user.click(screen.getByRole('button', { name: '2016' }));
        await user.click(screen.getByRole('button', { name: 'Aktuelles Jahr' }));
        expect(onChange).toHaveBeenCalledExactlyOnceWith(new Date().getFullYear());
    });
});
