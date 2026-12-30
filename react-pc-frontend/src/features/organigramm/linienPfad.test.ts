import { describe, expect, it } from 'vitest';
import { linienPfad } from './linienPfad';

describe('linienPfad', () => {
  it('zeichnet genau die gespeicherten Punkte, Ecken leicht gerundet', () => {
    expect(linienPfad([{ x: 0, y: 0 }, { x: 0, y: 10 }, { x: 20, y: 10 }], 2)).toBe('M0 0L0 8C0 10 0 10 2 10L20 10');
    expect(linienPfad([{ x: 0, y: 0 }, { x: 0, y: 10 }], 2, 2)).toBe('M0 0L0 20');
  });
  it('rundet nie mehr als die halbe Strecke', () => {
    expect(linienPfad([{ x: 0, y: 0 }, { x: 0, y: 2 }, { x: 20, y: 2 }], 5)).toBe('M0 0L0 1C0 2 0 2 1 2L20 2');
  });
});
