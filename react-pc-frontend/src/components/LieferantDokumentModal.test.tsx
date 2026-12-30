import { act, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import type { ComponentProps } from 'react';
import LieferantDokumentModal from './LieferantDokumentModal';
import { ToastProvider } from './ui/toast';
import { ConfirmProvider } from './ui/confirm-dialog';
import type { LieferantDokument } from '../types';

/**
 * Deckt die Umstellung von LieferantDokumentModal auf das neue,
 * verallgemeinerte Sperr-Fundament ab (useDatensatzLock/BearbeitenLeiste/
 * GesperrtHinweis statt useDocumentLock/DocumentLockedModal). Fetch wird wie
 * in useDatensatzLock.test.tsx gefakt, keine echten Netzwerkaufrufe.
 *
 * DSGVO: ausschliesslich Dummy-Namen/-Firmen.
 */

const DOKUMENT_ID = 42;
const LIEFERANT_ID = 7;

const DUMMY_DOKUMENT: LieferantDokument = {
    id: DOKUMENT_ID,
    typ: 'RECHNUNG',
    originalDateiname: 'rechnung-dummy.pdf',
    uploadDatum: '2026-08-01T10:00:00',
    geschaeftsdaten: {
        dokumentNummer: 'RE-2026-100',
        dokumentDatum: '2026-08-01',
        betragNetto: 100,
        betragBrutto: 119,
        mwstSatz: 0.19,
    },
    projektAnteile: [],
    verknuepfteDokumente: [],
};

/** Dummy-Response-Fabrik fuer DatensatzLockDto -- Stil aus useDatensatzLock.test.tsx uebernommen. */
function lockResponse(
    overrides: Partial<{
        status: 'ACQUIRED' | 'LOCKED_BY_OTHER';
        holderDisplayName: string;
        acquiredAt: string;
    }> = {}
) {
    const body = {
        status: 'ACQUIRED' as const,
        holderUserId: 9,
        holderDisplayName: 'Thomas Beispiel',
        acquiredAt: '2026-08-01T09:00:00.000Z',
        lastHeartbeatAt: '2026-08-01T09:00:00.000Z',
        ...overrides,
    };
    return new Response(JSON.stringify(body), { status: body.status === 'ACQUIRED' ? 200 : 409 });
}

interface FetchSzenario {
    /** Antwort auf den PDF-Download; Standard: ein Dummy-PDF. */
    download?: () => Response | Promise<Response>;
    /** aufrufNummer beginnt bei 1 -- so kann ein Test den 1. (Mount) vom 2. (Retry-Klick) Acquire unterscheiden. */
    acquire?: (aufrufNummer: number) => Response | Promise<Response>;
    put?: () => Response | Promise<Response>;
    /** Gespeicherte Zuordnungen (GET …/zuordnungen/{id}); Standard: keine. */
    zuordnungen?: unknown[];
    /** Antwort auf POST …/zuordnen; Standard: 200. */
    zuordnen?: () => Response | Promise<Response>;
}

function buildFetchMock(szenario: FetchSzenario = {}) {
    let acquireAufrufe = 0;
    return vi.fn((url: string, options?: RequestInit) => {
        const methode = options?.method ?? 'GET';

        if (typeof url === 'string' && url.includes('/download')) {
            if (szenario.download) return Promise.resolve(szenario.download());
            return Promise.resolve(new Response('dummy', { headers: { 'Content-Type': 'application/pdf' } }));
        }
        if (typeof url === 'string' && url.endsWith('/acquire')) {
            acquireAufrufe += 1;
            return Promise.resolve(szenario.acquire ? szenario.acquire(acquireAufrufe) : lockResponse());
        }
        if (typeof url === 'string' && url.endsWith('/heartbeat')) {
            return Promise.resolve(lockResponse());
        }
        if (typeof url === 'string' && url.includes('/api/datensatz-locks/') && methode === 'DELETE') {
            return Promise.resolve(new Response(null, { status: 204 }));
        }
        if (typeof url === 'string' && url.startsWith('/api/bestellungen-uebersicht/zuordnungen/')) {
            return Promise.resolve(new Response(JSON.stringify(szenario.zuordnungen ?? [])));
        }
        if (typeof url === 'string' && url.startsWith('/api/bestellungen-uebersicht/zuordnung/') && methode === 'DELETE') {
            return Promise.resolve(new Response('{}', { status: 200 }));
        }
        if (typeof url === 'string' && url === '/api/bestellungen-uebersicht/zuordnen' && methode === 'POST') {
            return Promise.resolve(szenario.zuordnen ? szenario.zuordnen() : new Response('{}', { status: 200 }));
        }
        if (typeof url === 'string' && url.startsWith('/api/lieferant-dokumente/') && methode === 'PUT') {
            return Promise.resolve(
                szenario.put ? szenario.put() : new Response(JSON.stringify({ ...DUMMY_DOKUMENT }), { status: 200 })
            );
        }
        return Promise.resolve(new Response(null, { status: 404 }));
    });
}

function renderModal(props: Partial<ComponentProps<typeof LieferantDokumentModal>> = {}) {
    const onClose = vi.fn();
    const onSave = vi.fn();
    render(
        <ToastProvider>
            <ConfirmProvider>
                <LieferantDokumentModal
                    isOpen
                    onClose={onClose}
                    dokument={DUMMY_DOKUMENT}
                    lieferantId={LIEFERANT_ID}
                    onSave={onSave}
                    {...props}
                />
            </ConfirmProvider>
        </ToastProvider>
    );
    return { onClose, onSave };
}

describe('LieferantDokumentModal', () => {
    beforeEach(() => {
        // jsdom kennt keine Blob-URLs -- fuer die PDF-Vorschau gefakt.
        global.URL.createObjectURL = vi.fn(() => `blob:vorschau-${Math.random()}`);
        global.URL.revokeObjectURL = vi.fn();
    });

    afterEach(() => {
        vi.restoreAllMocks();
        // Sicherheitsnetz: ein abgebrochener Fake-Timer-Test darf nachfolgende
        // Tests nicht unbemerkt unter Fake-Timern haengen lassen.
        vi.useRealTimers();
    });

    describe('Sperre beim Oeffnen', () => {
        it('ruft beim Oeffnen die Acquire-Route mit EINGANG und der Dokument-ID auf', async () => {
            const fetchMock = buildFetchMock();
            global.fetch = fetchMock as unknown as typeof fetch;

            renderModal();

            await waitFor(() =>
                expect(fetchMock).toHaveBeenCalledWith(
                    `/api/datensatz-locks/EINGANG/${DOKUMENT_ID}/acquire`,
                    expect.objectContaining({ method: 'POST' })
                )
            );
        });

        it('ruft keine Sperr-Route auf, wenn das Modal geschlossen ist', () => {
            const fetchMock = buildFetchMock();
            global.fetch = fetchMock as unknown as typeof fetch;

            renderModal({ isOpen: false });

            expect(fetchMock.mock.calls.some(call => String(call[0]).includes('/datensatz-locks/'))).toBe(false);
        });
    });

    describe('Freies Lock (Zustand "acquired")', () => {
        it('Formular ist nach dem Oeffnen sofort frei, Leiste zeigt "Fertig" -- kein Extra-Klick auf Bearbeiten noetig', async () => {
            const fetchMock = buildFetchMock();
            global.fetch = fetchMock as unknown as typeof fetch;

            renderModal();

            expect(await screen.findByRole('button', { name: 'Fertig' })).toBeEnabled();
            expect(screen.getByPlaceholderText('RE-2024-001')).toBeEnabled();
            expect(screen.getByRole('button', { name: 'Speichern' })).toBeEnabled();
            expect(screen.queryByRole('button', { name: 'Bearbeiten' })).not.toBeInTheDocument();
        });

        it('ruft die Acquire-Route nur einmal auf -- der fruehere Modal-Effekt (6b-Behelf) entfaellt seit Task 7b, der Hook selbst schaltet nach Erfolg auf "bearbeiten" um', async () => {
            const fetchMock = buildFetchMock();
            global.fetch = fetchMock as unknown as typeof fetch;

            renderModal();

            await screen.findByRole('button', { name: 'Fertig' });
            // Ein paar Mikrotask-Ticks "nachschwingen" lassen, damit ein
            // etwaiger uebrig gebliebener Effekt Zeit haette, noch zuzuschlagen.
            await act(async () => {
                await Promise.resolve();
                await Promise.resolve();
            });

            expect(
                fetchMock.mock.calls.filter(call => String(call[0]).endsWith('/acquire'))
            ).toHaveLength(1);
        });

        it('Klick auf "Fertig" gibt die Sperre per DELETE frei; Formular wieder gesperrt, "Bearbeiten" aktiv', async () => {
            const user = userEvent.setup();
            const fetchMock = buildFetchMock();
            global.fetch = fetchMock as unknown as typeof fetch;

            renderModal();
            await user.click(await screen.findByRole('button', { name: 'Fertig' }));

            await waitFor(() =>
                expect(fetchMock).toHaveBeenCalledWith(
                    `/api/datensatz-locks/EINGANG/${DOKUMENT_ID}`,
                    expect.objectContaining({ method: 'DELETE' })
                )
            );
            expect(await screen.findByRole('button', { name: 'Bearbeiten' })).toBeEnabled();
            expect(screen.getByPlaceholderText('RE-2024-001')).toBeDisabled();
            expect(screen.getByRole('button', { name: 'Speichern' })).toBeDisabled();
        });

        it('traegt nach eigenem "Fertig" KEIN title auf dem wieder anklickbaren Bearbeiten-Knopf (Task 7d: bearbeitenGesperrtGrund nur bei loading/error gesetzt)', async () => {
            const user = userEvent.setup();
            const fetchMock = buildFetchMock();
            global.fetch = fetchMock as unknown as typeof fetch;

            renderModal();
            await user.click(await screen.findByRole('button', { name: 'Fertig' }));

            const bearbeiten = await screen.findByRole('button', { name: 'Bearbeiten' });
            expect(bearbeiten).toBeEnabled();
            expect(bearbeiten).not.toHaveAttribute('title');
            expect(bearbeiten).not.toHaveAttribute('aria-describedby');
        });

        it('zeigt nach eigenem "Fertig" den Hinweis "Sie lesen nur mit." in der Leiste (Lesen-Modus ohne fremden Halter)', async () => {
            const user = userEvent.setup();
            const fetchMock = buildFetchMock();
            global.fetch = fetchMock as unknown as typeof fetch;

            renderModal();
            await user.click(await screen.findByRole('button', { name: 'Fertig' }));

            expect(await screen.findByText('Du liest nur mit.')).toBeInTheDocument();
        });
    });

    describe('Fremdes Lock (Zustand "locked-by-other")', () => {
        it('zeigt GesperrtHinweis, sperrt das Formular, und "Bearbeiten" versucht die Uebernahme', async () => {
            const user = userEvent.setup();
            const fetchMock = buildFetchMock({
                acquire: aufrufNummer =>
                    aufrufNummer === 1
                        ? lockResponse({ status: 'LOCKED_BY_OTHER', holderDisplayName: 'Thomas Beispiel' })
                        : lockResponse(),
            });
            global.fetch = fetchMock as unknown as typeof fetch;

            renderModal();

            expect(await screen.findByText(/Thomas Beispiel/)).toBeInTheDocument();
            expect(screen.getByText(/bearbeitet das gerade/)).toBeInTheDocument();
            expect(screen.getByPlaceholderText('RE-2024-001')).toBeDisabled();
            expect(screen.getByRole('button', { name: 'Speichern' })).toBeDisabled();

            const bearbeiten = screen.getByRole('button', { name: 'Bearbeiten' });
            expect(bearbeiten).toBeEnabled();

            await user.click(bearbeiten);

            expect(await screen.findByRole('button', { name: 'Fertig' })).toBeInTheDocument();
            expect(screen.getByPlaceholderText('RE-2024-001')).toBeEnabled();
            expect(
                fetchMock.mock.calls.filter(call => call[0] === `/api/datensatz-locks/EINGANG/${DOKUMENT_ID}/acquire`)
            ).toHaveLength(2);
        });

        it('zeigt bei Fremdsperre KEINEN "Sie lesen nur mit."-Hinweis -- GesperrtHinweis erklaert den Zustand bereits, kein doppelter Text', async () => {
            const fetchMock = buildFetchMock({
                acquire: aufrufNummer =>
                    aufrufNummer === 1
                        ? lockResponse({ status: 'LOCKED_BY_OTHER', holderDisplayName: 'Thomas Beispiel' })
                        : lockResponse(),
            });
            global.fetch = fetchMock as unknown as typeof fetch;

            renderModal();

            expect(await screen.findByText(/Thomas Beispiel/)).toBeInTheDocument();
            expect(screen.queryByText('Du liest nur mit.')).not.toBeInTheDocument();
        });
    });

    describe('Waehrend des Sperren-Abrufs (Zustand "loading")', () => {
        it('zeigt einen Ladehinweis statt eines leeren Kastens; "Bearbeiten" ist deaktiviert', async () => {
            let acquireAufloesen: (r: Response) => void = () => {};
            const fetchMock = buildFetchMock({
                acquire: () => new Promise<Response>(resolve => { acquireAufloesen = resolve; }),
            });
            global.fetch = fetchMock as unknown as typeof fetch;

            renderModal();

            expect(await screen.findByText('Sperre wird geprüft…')).toBeInTheDocument();
            const bearbeiten = screen.getByRole('button', { name: 'Bearbeiten' });
            expect(bearbeiten).toBeDisabled();
            expect(bearbeiten).toHaveAttribute('title', 'Sperre wird gerade geholt …');
            expect(screen.getByPlaceholderText('RE-2024-001')).toBeDisabled();
            // Task 8a: waehrend des Abrufs (Ladeband) darf der ruhige
            // "Sie lesen nur mit."-Hinweis nicht ZUSAETZLICH auftauchen.
            expect(screen.queryByText('Du liest nur mit.')).not.toBeInTheDocument();

            // Aufraeumen, damit die haengende Promise den Test nicht ueberlebt.
            acquireAufloesen(lockResponse());
            await screen.findByRole('button', { name: 'Fertig' });
        });
    });

    describe('Fehler beim Sperren (Zustand "error")', () => {
        it('zeigt Hinweis im Modal UND Toast; "Bearbeiten" und "Speichern" bleiben deaktiviert', async () => {
            const fetchMock = buildFetchMock({ acquire: () => new Response(null, { status: 500 }) });
            global.fetch = fetchMock as unknown as typeof fetch;

            renderModal();

            expect(await screen.findByRole('alert')).toHaveTextContent(
                'Sperre konnte nicht geholt werden — bitte neu laden.'
            );
            // Derselbe Wortlaut steht im eingeschwungenen Zustand DREIMAL im
            // Dokument: rotes Band, Toast, und der sr-only-Span, den
            // BearbeitenLeiste fuer aria-describedby des deaktivierten Knopfs
            // rendert (bearbeitenGesperrtGrund, seit Task 7d). Die fruehere
            // Zusicherung auf zwei ging nur durch, wenn waitFor VOR dem
            // Toast-Commit abtastete -- ein echter Wackler, kein Zufall
            // (Code-Review 7-2/8-1: 3 von 6 Laeufen rot).
            await waitFor(() =>
                expect(screen.getAllByText('Sperre konnte nicht geholt werden — bitte neu laden.')).toHaveLength(3)
            );
            const bearbeiten = screen.getByRole('button', { name: 'Bearbeiten' });
            expect(bearbeiten).toBeDisabled();
            expect(screen.getByRole('button', { name: 'Speichern' })).toBeDisabled();
        });

        it('zeigt bei Fehler KEINEN "Sie lesen nur mit."-Hinweis -- der drängt sonst das rote Fehlerband zusammen (Task 8a: Regel jetzt lock.status === "idle", wie auf der Editor-Seite)', async () => {
            const fetchMock = buildFetchMock({ acquire: () => new Response(null, { status: 500 }) });
            global.fetch = fetchMock as unknown as typeof fetch;

            renderModal();

            await screen.findByRole('alert');
            expect(screen.queryByText('Du liest nur mit.')).not.toBeInTheDocument();
        });

        it('traegt denselben Wortlaut wie das rote Fehlerband als title auf dem deaktivierten Bearbeiten-Knopf (Task 7d: bearbeitenGesperrtGrund)', async () => {
            const fetchMock = buildFetchMock({ acquire: () => new Response(null, { status: 500 }) });
            global.fetch = fetchMock as unknown as typeof fetch;

            renderModal();

            await screen.findByRole('alert');
            const bearbeiten = screen.getByRole('button', { name: 'Bearbeiten' });
            expect(bearbeiten).toBeDisabled();
            expect(bearbeiten).toHaveAttribute('title', 'Sperre konnte nicht geholt werden — bitte neu laden.');
            expect(bearbeiten.getAttribute('aria-describedby')).toBeTruthy();
        });
    });

    describe('Schliessen', () => {
        it('X-Button gibt die Sperre aktiv per DELETE frei (nicht erst beim Unmount) und ruft onClose', async () => {
            const user = userEvent.setup();
            const fetchMock = buildFetchMock();
            global.fetch = fetchMock as unknown as typeof fetch;

            const { onClose } = renderModal();
            await screen.findByRole('button', { name: 'Fertig' });

            await user.click(screen.getByRole('button', { name: 'Schließen' }));

            expect(onClose).toHaveBeenCalledTimes(1);
            await waitFor(() =>
                expect(fetchMock).toHaveBeenCalledWith(
                    `/api/datensatz-locks/EINGANG/${DOKUMENT_ID}`,
                    expect.objectContaining({ method: 'DELETE' })
                )
            );
        });

        it('"Abbrechen" gibt die Sperre ebenfalls aktiv frei', async () => {
            const user = userEvent.setup();
            const fetchMock = buildFetchMock();
            global.fetch = fetchMock as unknown as typeof fetch;

            const { onClose } = renderModal();
            await screen.findByRole('button', { name: 'Fertig' });

            await user.click(screen.getByRole('button', { name: 'Abbrechen' }));

            expect(onClose).toHaveBeenCalledTimes(1);
            await waitFor(() =>
                expect(fetchMock).toHaveBeenCalledWith(
                    `/api/datensatz-locks/EINGANG/${DOKUMENT_ID}`,
                    expect.objectContaining({ method: 'DELETE' })
                )
            );
        });
    });

    describe('Speichern', () => {
        it('speichert erfolgreich, ruft onSave/onClose und gibt danach die Sperre frei', async () => {
            const user = userEvent.setup();
            const fetchMock = buildFetchMock();
            global.fetch = fetchMock as unknown as typeof fetch;

            const { onSave, onClose } = renderModal();
            await screen.findByRole('button', { name: 'Fertig' });

            await user.click(screen.getByRole('button', { name: 'Speichern' }));

            await waitFor(() =>
                expect(fetchMock).toHaveBeenCalledWith(
                    `/api/lieferant-dokumente/${DOKUMENT_ID}`,
                    expect.objectContaining({ method: 'PUT' })
                )
            );
            await waitFor(() => expect(onSave).toHaveBeenCalledTimes(1));
            expect(onClose).toHaveBeenCalledTimes(1);
            expect(fetchMock).toHaveBeenCalledWith(
                `/api/datensatz-locks/EINGANG/${DOKUMENT_ID}`,
                expect.objectContaining({ method: 'DELETE' })
            );
        });

        it('zeigt bei einem Versionskonflikt (409) die Neu-laden-Meldung und speichert nicht lokal weiter', async () => {
            const user = userEvent.setup();
            const fetchMock = buildFetchMock({
                put: () =>
                    new Response(
                        JSON.stringify({
                            message:
                                'Jemand anders hat diese Daten gerade gespeichert. Deine Änderungen wurden nicht übernommen — bitte neu laden.',
                        }),
                        { status: 409 }
                    ),
            });
            global.fetch = fetchMock as unknown as typeof fetch;

            const { onSave } = renderModal();
            await screen.findByRole('button', { name: 'Fertig' });

            await user.click(screen.getByRole('button', { name: 'Speichern' }));

            expect(await screen.findByText('Nicht gespeichert')).toBeInTheDocument();
            expect(onSave).not.toHaveBeenCalled();
        });

        it.each([
            ['nennt bei 409 den Grund vom Server', { code: 'KONTROLLIERT', message: 'Diese Lieferung wurde schon kontrolliert. Sie muss ein Lieferschein bleiben.' }, /muss ein Lieferschein bleiben/],
            ['hat bei 409 ohne Text einen eigenen Satz', null, /Jemand anders hat dieses Dokument gerade gespeichert/],
        ])('%s', async (_name, body, text) => {
            const user = userEvent.setup();
            const fetchMock = buildFetchMock({ put: () => new Response(body && JSON.stringify(body), { status: 409 }) });
            global.fetch = fetchMock as unknown as typeof fetch;

            renderModal();
            await screen.findByRole('button', { name: 'Fertig' });
            await user.click(screen.getByRole('button', { name: 'Speichern' }));

            expect(await screen.findByText(text)).toBeInTheDocument();
        });

        it('zeigt bei 400 die Meldung des Servers in Toast und Dialog', async () => {
            const user = userEvent.setup();
            const fetchMock = buildFetchMock({ put: () => new Response(JSON.stringify({ message: 'Das Rechnungsdatum liegt in der Zukunft.' }), { status: 400 }) });
            global.fetch = fetchMock as unknown as typeof fetch;

            const { onClose } = renderModal();
            await screen.findByRole('button', { name: 'Fertig' });
            await user.click(screen.getByRole('button', { name: 'Speichern' }));

            expect((await screen.findAllByText('Das Rechnungsdatum liegt in der Zukunft.')).length).toBe(2);
            expect(onClose).not.toHaveBeenCalled();
        });

        it('zeigt bei einem gewoehnlichen Speicherfehler (500) einen Toast und laesst das Modal offen', async () => {
            const user = userEvent.setup();
            const fetchMock = buildFetchMock({ put: () => new Response(null, { status: 500 }) });
            global.fetch = fetchMock as unknown as typeof fetch;

            const { onSave, onClose } = renderModal();
            await screen.findByRole('button', { name: 'Fertig' });

            await user.click(screen.getByRole('button', { name: 'Speichern' }));

            const treffer = await screen.findAllByText('Das Dokument konnte nicht gespeichert werden.');
            expect(treffer.length).toBeGreaterThanOrEqual(1);
            expect(onSave).not.toHaveBeenCalled();
            expect(onClose).not.toHaveBeenCalled();
        });
    });

    describe('Untaetigkeit', () => {
        it('gibt die Sperre nach 5 Minuten Untaetigkeit automatisch frei, faellt zurueck in "lesen", und zeigt vorher den Countdown', async () => {
            vi.useFakeTimers();
            const fetchMock = buildFetchMock();
            global.fetch = fetchMock as unknown as typeof fetch;

            renderModal();

            // Mount-Acquire ist reine Mikrotask-Kette, keine Timer beteiligt.
            await act(async () => {
                await Promise.resolve();
                await Promise.resolve();
                await Promise.resolve();
            });
            expect(screen.getByRole('button', { name: 'Fertig' })).toBeInTheDocument();

            // Vorwarnung 60s vor Ablauf (Standardwerte aus useIdleTimer).
            await act(async () => {
                await vi.advanceTimersByTimeAsync(300_000 - 60_000);
            });
            expect(
                screen.getByText('Wird in 60 Sekunden freigegeben — beweg die Maus, um weiterzuarbeiten.')
            ).toBeInTheDocument();

            await act(async () => {
                await vi.advanceTimersByTimeAsync(60_000);
            });

            expect(screen.getByRole('button', { name: 'Bearbeiten' })).toBeEnabled();
            expect(screen.getByPlaceholderText('RE-2024-001')).toBeDisabled();
            expect(fetchMock).toHaveBeenCalledWith(
                `/api/datensatz-locks/EINGANG/${DOKUMENT_ID}`,
                expect.objectContaining({ method: 'DELETE' })
            );
        });
    });

    describe('Werkstoffzeugnis', () => {
        const ZEUGNIS: LieferantDokument = {
            ...DUMMY_DOKUMENT,
            typ: 'WERKSTOFFZEUGNIS',
            geschaeftsdaten: { dokumentNummer: 'WZ-2026-7', dokumentDatum: '2026-08-02' },
        };

        it('zeigt die Erzeugnisse als Tabelle und blendet die Beträge aus', async () => {
            const basis = buildFetchMock();
            const fetchMock = vi.fn((url: string, options?: RequestInit) => {
                if (url === `/api/bestellungen-uebersicht/positionen/${DOKUMENT_ID}`) {
                    return Promise.resolve(new Response(JSON.stringify({
                        geschaeftsdokumentId: DOKUMENT_ID,
                        positionen: [{
                            id: 1, positionNr: 1, positionsArt: 'WARE', externeArtikelnummer: null,
                            bezeichnung: 'Flachstahl 50x5', menge: 12, mengeneinheit: 'Stück', einzelpreis: null,
                            preiseinheit: null, gesamtpreisNetto: null, projektId: null, projektName: null,
                            kostenstelleId: null, kostenstelleName: null,
                            werkstoff: 'S235JR', charge: '123456', abmessung: '50 x 5',
                        }],
                    }), { status: 200 }));
                }
                return basis(url, options);
            });
            global.fetch = fetchMock as unknown as typeof fetch;

            renderModal({ dokument: ZEUGNIS });

            expect(await screen.findByText('Flachstahl 50x5')).toBeInTheDocument();
            expect(screen.getByText('Inhalt des Werkstoffzeugnisses')).toBeInTheDocument();
            expect(screen.getByText('S235JR')).toBeInTheDocument();
            expect(screen.getByText('123456')).toBeInTheDocument();
            expect(screen.getByText('12 Stück')).toBeInTheDocument();
            expect(screen.queryByRole('heading', { name: 'Betrag' })).toBeNull();
        });

        it('lädt bei anderen Dokumenttypen keine Zeugnis-Positionen', async () => {
            const fetchMock = buildFetchMock();
            global.fetch = fetchMock as unknown as typeof fetch;

            renderModal();

            await waitFor(() => expect(fetchMock).toHaveBeenCalled());
            // Die Positionen fragt bei Rechnungen nur der Abschnitt „Zuordnung“ ab (Aufteilung nach Positionen?);
            // die Zeugnis-Tabelle erscheint nicht.
            expect(screen.queryByText('Inhalt des Werkstoffzeugnisses')).toBeNull();
            expect(screen.getByRole('heading', { name: 'Betrag' })).toBeInTheDocument();
        });
    });

    // Issue #266 Punkt 2: Der Knopf „Zuordnen“ im Warnband war ohne Funktion.
    describe('Beträge', () => {
        it('rechnet aus dem einen Bruttobetrag Netto und schickt den Satz als Bruchteil', async () => {
            const fetchMock = buildFetchMock();
            global.fetch = fetchMock as unknown as typeof fetch;
            const user = userEvent.setup();
            renderModal();

            const betrag = await screen.findByRole('textbox', { name: 'Betrag brutto' });
            await waitFor(() => expect(betrag).toBeEnabled());
            expect(betrag).toHaveValue('119');
            await user.clear(betrag);
            await user.type(betrag, '35,90');
            expect(screen.getByText('= 30,17 € netto · 5,73 € MwSt')).toBeInTheDocument();
            await user.click(screen.getByRole('button', { name: 'Speichern' }));

            await waitFor(() => expect(fetchMock.mock.calls.some(([, init]) => init?.method === 'PUT')).toBe(true));
            const put = fetchMock.mock.calls.find(([, init]) => init?.method === 'PUT');
            expect(JSON.parse(String(put?.[1]?.body)).geschaeftsdaten).toMatchObject({ betragNetto: 30.17, betragBrutto: 35.9, mwstSatz: 0.19 });
        });

        it('speichert halbfertige Beträge nicht und sagt am Feld, was fehlt', async () => {
            const fetchMock = buildFetchMock();
            global.fetch = fetchMock as unknown as typeof fetch;
            const user = userEvent.setup();
            const { onSave } = renderModal();

            const betrag = await screen.findByRole('textbox', { name: 'Betrag brutto' });
            await waitFor(() => expect(betrag).toBeEnabled());
            await user.clear(betrag);
            await user.type(betrag, '35,');
            await user.click(screen.getByRole('button', { name: 'Speichern' }));

            expect((await screen.findAllByText(/Bitte Betrag als vollständige Zahl/)).length).toBeGreaterThanOrEqual(1);
            expect(fetchMock.mock.calls.some(([, init]) => init?.method === 'PUT')).toBe(false);
            expect(onSave).not.toHaveBeenCalled();
        });
    });

    describe('Zuordnung im Dialog', () => {
        const GARAGE = { projektId: 30, projektName: 'Garage Musterweg', prozentanteil: 60, betrag: 60 };
        const FUHRPARK = { kostenstelleId: 3, kostenstelleName: 'Fuhrpark', prozentanteil: 40, betrag: 40 };

        it('zeigt den Abschnitt „Zuordnung“ statt eines Warnbands', async () => {
            global.fetch = buildFetchMock() as unknown as typeof fetch;
            renderModal();

            expect(await screen.findByText(/Noch nicht zugeordnet/)).toBeInTheDocument();
            expect(screen.queryByText('Kein Projekt zugeordnet')).toBeNull();
            expect(screen.getByRole('button', { name: 'Mehr zu: Zuordnung' })).toBeInTheDocument();
        });

        it('speichert Angaben und geänderte Zuordnung mit einem Klick', async () => {
            const fetchMock = buildFetchMock({ zuordnungen: [GARAGE, FUHRPARK] });
            global.fetch = fetchMock as unknown as typeof fetch;
            const user = userEvent.setup();
            const { onSave, onClose } = renderModal();

            const feld = await screen.findByRole('textbox', { name: 'Anteil Garage Musterweg in Prozent' });
            await waitFor(() => expect(feld).toBeEnabled());
            await user.clear(feld);
            await user.type(feld, '75');
            await user.click(screen.getByRole('button', { name: 'Speichern' }));

            await waitFor(() => expect(onClose).toHaveBeenCalled());
            const methoden = fetchMock.mock.calls.map(([url, init]) => `${init?.method ?? 'GET'} ${url}`);
            expect(methoden.indexOf(`PUT /api/lieferant-dokumente/${DOKUMENT_ID}`))
                .toBeLessThan(methoden.indexOf('POST /api/bestellungen-uebersicht/zuordnen'));
            expect(onSave).toHaveBeenCalledWith(expect.objectContaining({ id: DOKUMENT_ID }), { zuordnungGeaendert: true });
            expect(await screen.findByText('Dokument und Zuordnung gespeichert.')).toBeInTheDocument();
        });

        it('fragt vor dem Entfernen der ganzen Zuordnung nach und nennt, was entfernt wird', async () => {
            const fetchMock = buildFetchMock({ zuordnungen: [{ ...FUHRPARK, prozentanteil: 100 }] });
            global.fetch = fetchMock as unknown as typeof fetch;
            const user = userEvent.setup();
            const { onClose } = renderModal();

            const entfernen = await screen.findByRole('button', { name: 'Fuhrpark entfernen' });
            await waitFor(() => expect(entfernen).toBeEnabled());
            await user.click(entfernen);
            expect(screen.getByText('Die Zuordnung wird beim Speichern entfernt.')).toBeInTheDocument();

            await user.click(screen.getByRole('button', { name: 'Speichern' }));
            const frage = await screen.findByRole('dialog', { name: 'Zuordnung entfernen?' });
            expect(frage).toHaveTextContent('Fuhrpark');
            await user.click(within(frage).getByRole('button', { name: 'Abbrechen' }));
            expect(fetchMock.mock.calls.some(([, init]) => init?.method === 'PUT')).toBe(false);

            await user.click(screen.getByRole('button', { name: 'Speichern' }));
            await user.click(within(await screen.findByRole('dialog', { name: 'Zuordnung entfernen?' })).getByRole('button', { name: 'Zuordnung entfernen' }));

            await waitFor(() => expect(onClose).toHaveBeenCalled());
            expect(fetchMock.mock.calls.some(([url, init]) => url === `/api/bestellungen-uebersicht/zuordnung/${DOKUMENT_ID}` && init?.method === 'DELETE')).toBe(true);
        });

        it('schickt eine unveränderte Zuordnung nicht noch einmal', async () => {
            const fetchMock = buildFetchMock({ zuordnungen: [GARAGE, FUHRPARK] });
            global.fetch = fetchMock as unknown as typeof fetch;
            const user = userEvent.setup();
            const { onSave } = renderModal();

            await screen.findByRole('textbox', { name: 'Anteil Garage Musterweg in Prozent' });
            await screen.findByRole('button', { name: 'Fertig' });
            await user.click(screen.getByRole('button', { name: 'Speichern' }));

            await waitFor(() => expect(onSave).toHaveBeenCalledWith(expect.anything(), { zuordnungGeaendert: false }));
            expect(await screen.findByText('Dokument gespeichert.')).toBeInTheDocument();
            expect(fetchMock.mock.calls.some(([url]) => url === '/api/bestellungen-uebersicht/zuordnen')).toBe(false);
        });

        it('meldet einen Fehler der Zuordnung, behält die gespeicherten Angaben und lässt den Dialog offen', async () => {
            const fetchMock = buildFetchMock({
                zuordnungen: [GARAGE, FUHRPARK],
                zuordnen: () => new Response(JSON.stringify({ error: 'Projekt ist gesperrt.' }), { status: 400 }),
            });
            global.fetch = fetchMock as unknown as typeof fetch;
            const user = userEvent.setup();
            const { onSave, onClose } = renderModal();

            const feld = await screen.findByRole('textbox', { name: 'Anteil Garage Musterweg in Prozent' });
            await waitFor(() => expect(feld).toBeEnabled());
            await user.clear(feld);
            await user.type(feld, '75');
            await user.click(screen.getByRole('button', { name: 'Speichern' }));

            expect((await screen.findAllByText('Angaben gespeichert, Zuordnung nicht: Projekt ist gesperrt.')).length).toBeGreaterThanOrEqual(1);
            expect(onSave).toHaveBeenCalledWith(expect.objectContaining({ id: DOKUMENT_ID }), { zuordnungGeaendert: false });
            expect(onClose).not.toHaveBeenCalled();
        });

        it('behält Eingaben, wenn der Aufrufer dasselbe Dokument neu hereinreicht', async () => {
            global.fetch = buildFetchMock() as unknown as typeof fetch;
            const user = userEvent.setup();
            const props = { isOpen: true, onClose: vi.fn(), lieferantId: LIEFERANT_ID };
            const { rerender } = render(
                <ToastProvider><ConfirmProvider>
                    <LieferantDokumentModal {...props} dokument={DUMMY_DOKUMENT} />
                </ConfirmProvider></ToastProvider>
            );
            const nummer = screen.getByPlaceholderText('RE-2024-001');
            await waitFor(() => expect(nummer).toBeEnabled());
            await user.clear(nummer);
            await user.type(nummer, 'RE-2026-999');

            rerender(
                <ToastProvider><ConfirmProvider>
                    <LieferantDokumentModal {...props} dokument={{ ...DUMMY_DOKUMENT }} />
                </ConfirmProvider></ToastProvider>
            );

            expect(screen.getByPlaceholderText('RE-2024-001')).toHaveValue('RE-2026-999');
        });
    });

    describe('PDF-Vorschau', () => {
        it('zeigt „Die Datei wurde nicht gefunden.“ statt eines endlosen Spinners, wenn die Datei fehlt', async () => {
            global.fetch = buildFetchMock({ download: () => new Response(null, { status: 404 }) }) as unknown as typeof fetch;
            renderModal();

            expect(await screen.findByText('Die Datei wurde nicht gefunden.')).toBeInTheDocument();
            expect(screen.queryByText('PDF wird geladen...')).toBeNull();
            expect(screen.queryByTitle('PDF Vorschau')).toBeNull();
        });

        it('zeigt „Vorschau konnte nicht geladen werden.“ bei einem Serverfehler', async () => {
            global.fetch = buildFetchMock({ download: () => new Response(null, { status: 500 }) }) as unknown as typeof fetch;
            renderModal();

            expect(await screen.findByText('Vorschau konnte nicht geladen werden.')).toBeInTheDocument();
        });

        it('zeigt die Vorschau, wenn die Datei da ist', async () => {
            global.fetch = buildFetchMock() as unknown as typeof fetch;
            renderModal();

            expect(await screen.findByTitle('PDF Vorschau')).toBeInTheDocument();
        });
    });

    describe('Haken „Bereits bezahlt“', () => {
        it('zeigt bei automatisch erkannter Zahlung die Zahlungsart und verschwindet, wenn der Haken rausgenommen wird', async () => {
            global.fetch = buildFetchMock() as unknown as typeof fetch;
            const user = userEvent.setup();
            renderModal({
                dokument: {
                    ...DUMMY_DOKUMENT,
                    geschaeftsdaten: { ...DUMMY_DOKUMENT.geschaeftsdaten, bezahlt: true, bereitsGezahlt: true, zahlungsart: 'SEPA_LASTSCHRIFT' },
                },
            });

            expect(await screen.findByText('Beim Eingang als bezahlt markiert (Zahlungsart: SEPA-Lastschrift)')).toBeInTheDocument();
            expect(screen.getByRole('button', { name: 'Mehr zu: Bereits bezahlt' })).toBeInTheDocument();

            await screen.findByRole('button', { name: 'Fertig' });
            await user.click(screen.getByRole('checkbox', { name: 'Bereits bezahlt' }));

            expect(screen.queryByText(/Beim Eingang als bezahlt markiert/)).not.toBeInTheDocument();
        });
    });
});
