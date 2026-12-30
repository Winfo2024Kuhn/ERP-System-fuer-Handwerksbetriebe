import { afterEach, describe, expect, it, vi } from 'vitest';

class Kanal {
  static alle: Kanal[] = [];
  hoerer = new Set<(e: MessageEvent) => void>();
  constructor() { Kanal.alle.push(this); }
  addEventListener(_: string, h: (e: MessageEvent) => void) { this.hoerer.add(h); }
  removeEventListener(_: string, h: (e: MessageEvent) => void) { this.hoerer.delete(h); }
  postMessage = vi.fn();
}

afterEach(() => { vi.unstubAllGlobals(); vi.resetModules(); Kanal.alle = []; });

describe('organigrammChannel', () => {
  it('ruft bei einer Meldung aus einem anderen Tab auf, bis man sich abmeldet', async () => {
    vi.stubGlobal('BroadcastChannel', Kanal);
    const { beiOrganigrammGespeichert, meldeOrganigrammGespeichert } = await import('./organigrammChannel');
    const ruf = vi.fn();
    const abmelden = beiOrganigrammGespeichert(ruf);
    meldeOrganigrammGespeichert();
    const nachricht = Kanal.alle[0].postMessage.mock.calls[0][0] as string;
    const sende = (data: unknown) => Kanal.alle[0].hoerer.forEach((h) => h({ data } as MessageEvent));
    sende('fremd');
    expect(ruf).not.toHaveBeenCalled();
    sende(nachricht);
    expect(ruf).toHaveBeenCalledTimes(1);
    abmelden();
    sende(nachricht);
    expect(ruf).toHaveBeenCalledTimes(1);
  });

  it('tut ohne BroadcastChannel nichts, statt zu stürzen', async () => {
    vi.stubGlobal('BroadcastChannel', undefined);
    const { beiOrganigrammGespeichert, meldeOrganigrammGespeichert } = await import('./organigrammChannel');
    expect(() => { meldeOrganigrammGespeichert(); beiOrganigrammGespeichert(() => {})(); }).not.toThrow();
  });
});
