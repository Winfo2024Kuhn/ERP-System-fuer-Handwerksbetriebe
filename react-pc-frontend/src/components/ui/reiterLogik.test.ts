import { describe, expect, it } from 'vitest';
import { reiterIds, reiterZiel } from './reiterLogik';

describe('reiterZiel', () => {
    it.each([
        ['ArrowRight', 0, 1], ['ArrowRight', 2, 0], ['ArrowLeft', 1, 0], ['ArrowLeft', 0, 2], ['Home', 2, 0], ['End', 0, 2], ['Enter', 1, null],
    ])('%s von %i nach %s', (taste, von, nach) => expect(reiterZiel(taste, von, 3)).toBe(nach));
});

it('reiterIds: Knopf und Bereich haben verschiedene IDs mit demselben Vorsatz', () => {
    expect(reiterIds('x', 'a')).toEqual({ reiter: 'x-reiter-a', panel: 'x-panel-a' });
});
