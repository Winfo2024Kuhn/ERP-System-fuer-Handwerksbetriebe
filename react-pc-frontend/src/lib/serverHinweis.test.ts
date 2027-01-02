import { expect, it, vi } from 'vitest';
import { zeigeServerHinweis } from './serverHinweis';

it('zeigt nur einen echten Hinweis, und zwar lange genug zum Lesen', () => {
    const warning = vi.fn();
    for (const antwort of [null, 'Text', {}, { hinweis: null }, { hinweis: ' ' }, { hinweis: 5 }]) zeigeServerHinweis({ warning }, antwort);
    expect(warning).not.toHaveBeenCalled();
    zeigeServerHinweis({ warning }, { hinweis: 'Prüf die Rechnung RE-2027-001.' });
    expect(warning).toHaveBeenCalledWith('Prüf die Rechnung RE-2027-001.', 15_000);
});
