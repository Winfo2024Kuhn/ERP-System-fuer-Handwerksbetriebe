import { expect, it } from 'vitest';
import indexHtml from '../index.html?raw';

it('zeigt im Browser-Tab „Handwerkerprogramm“', () => {
    expect(new DOMParser().parseFromString(indexHtml, 'text/html').title).toBe('Handwerkerprogramm');
});
