import { afterEach, describe, expect, it, vi } from 'vitest';
import { ladeStaende, OrganigrammFehler, speichereOrganigramm, stelleStandWiederHer } from './organigrammApi';
import { testInhalt, testKarte } from './testDaten';

const antwort = (daten: unknown, status = 200) => Promise.resolve(new Response(JSON.stringify(daten), { status, headers: { 'Content-Type': 'application/json' } }));

const BEKANNT = { mitarbeiterIds: [1, 2], abteilungIds: [7] };

describe('organigrammApi', () => {
  afterEach(() => vi.unstubAllGlobals());

  it('speichert mit Version und ohne Stammdaten-Namen', async () => {
    const fetchMock = vi.fn<typeof fetch>(() => antwort({ version: 5 }));
    vi.stubGlobal('fetch', fetchMock);
    await speichereOrganigramm(4, testInhalt({ karten: [testKarte('a', 1, 1, { stammName: 'Max Mustermann' })] }), BEKANNT);
    const [url, init] = fetchMock.mock.calls[0];
    expect(url).toBe('/api/organigramm');
    expect(init?.method).toBe('PUT');
    const body = JSON.parse(String(init?.body));
    expect(body.version).toBe(4);
    expect(body.bekannt).toEqual(BEKANNT);
    expect(body.inhalt.karten[0]).not.toHaveProperty('stammName');
  });
  it('reicht bei 409 Meldung, Status und Code durch', async () => {
    const fetchMock = vi.fn<typeof fetch>(() => antwort({ message: 'Gerade belegt.', code: 'BELEGT' }, 409));
    vi.stubGlobal('fetch', fetchMock);
    const fehler = await stelleStandWiederHer(3, 1, BEKANNT).catch((e: unknown) => e);
    expect(fehler).toBeInstanceOf(OrganigrammFehler);
    expect(fehler).toMatchObject({ message: 'Gerade belegt.', status: 409, code: 'BELEGT' });
    expect(JSON.parse(String(fetchMock.mock.calls[0][1]?.body))).toEqual({ version: 1, bekannt: BEKANNT });
  });
  it('kommt ohne Code und ohne JSON im Fehler zurecht', async () => {
    vi.stubGlobal('fetch', vi.fn(() => Promise.resolve(new Response('kaputt', { status: 409 }))));
    const fehler = await stelleStandWiederHer(3, 1, BEKANNT).catch((e: unknown) => e);
    expect(fehler).toMatchObject({ message: 'Der Stand konnte nicht wiederhergestellt werden.', status: 409, code: null });
  });
  it('lädt Stände seitenweise', async () => {
    const fetchMock = vi.fn<typeof fetch>(() => antwort({ eintraege: [], gesamt: 0 }));
    vi.stubGlobal('fetch', fetchMock);
    await ladeStaende(2);
    expect(fetchMock.mock.calls[0][0]).toBe('/api/organigramm/staende?seite=2&groesse=25');
  });
});
