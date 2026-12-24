import { forwardRef, useEffect, useImperativeHandle } from 'react';
import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { createMemoryRouter, RouterProvider, useSearchParams } from 'react-router-dom';
import { ToastProvider } from '../components/ui/toast';
import DocumentEditorPage from './DocumentEditorPage';

/**
 * Deckt die Umstellung von DocumentEditorPage auf das neue,
 * verallgemeinerte Sperr-Fundament ab (useDatensatzLock/BearbeitenLeiste/
 * GesperrtHinweis statt des alten, hart blockierenden Sperr-Hooks/-Modals)
 * -- Abschnitt 7a, Issue #82. `DocumentEditor` (riesige Komponente mit Tiptap/dnd-kit) wird
 * hier bewusst gemockt (siehe ArtikelDetail.test.tsx fuer denselben Ansatz
 * mit TiptapEditor) -- diese Seite testet die Zustands-Verdrahtung
 * (Lock-Zustand -> readOnly/Banner/Leiste, Untaetigkeits-Reihenfolge), nicht
 * den Editor selbst (der ist in document-editor/index.test.tsx abgedeckt).
 * `useDatensatzLock` bleibt dagegen ECHT (nur `fetch` gefakt, Stil aus
 * useDatensatzLock.test.tsx/LieferantDokumentModal.test.tsx) -- die
 * Kern-Eigenschaft dieser Seite ist gerade das Zusammenspiel mit dem echten
 * Zustandsautomaten (kein Flackern beim Uebergang "neu -> gerade angelegt").
 *
 * DSGVO: ausschliesslich Dummy-Namen.
 */

const mockState = vi.hoisted(() => ({
    speichernSpy: vi.fn(async () => true),
    mountCount: 0,
}));

vi.mock('../components/DocumentEditor', () => ({
    default: forwardRef(function MockDocumentEditor(props: Record<string, unknown>, ref: unknown) {
        useImperativeHandle(ref as never, () => ({
            speichernFuerFreigabe: mockState.speichernSpy,
        }));
        useEffect(() => {
            mockState.mountCount += 1;
        }, []);
        const [, setSearchParams] = useSearchParams();
        const onLockFreigeben = props.onLockFreigeben as (() => Promise<void>) | undefined;
        const onClose = props.onClose as () => void;
        const onVersandLaeuft = props.onVersandLaeuft as (laeuft: boolean) => void;
        return (
            <div
                data-testid="mock-editor"
                data-readonly={String(!!props.readOnly)}
                data-dokument-id={String(props.dokumentId ?? '')}
            >
                {/* Simuliert genau das, was document-editor/index.tsx nach dem
                    Anlegen eines neuen Dokuments tut: die neu vergebene Id per
                    Router in die URL schreiben (syncDocumentIdInUrl). */}
                <button
                    onClick={() => {
                        setSearchParams(
                            prev => {
                                const naechste = new URLSearchParams(prev);
                                naechste.set('dokumentId', '1');
                                return naechste;
                            },
                            { replace: true }
                        );
                    }}
                >
                    Simuliere Anlegen
                </button>
                {onLockFreigeben && (
                    <button onClick={() => void onLockFreigeben()}>LockFreigebenAufrufen</button>
                )}
                <button onClick={onClose}>SchliessenFallback</button>
                <button onClick={() => onVersandLaeuft(true)}>Versand startet</button>
                <button onClick={() => onVersandLaeuft(false)}>Versand fertig</button>
            </div>
        );
    }),
}));

const DOKUMENT_ID = 1;
const HALTER_NAME = 'Anna Beispiel';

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
        holderDisplayName: HALTER_NAME,
        acquiredAt: new Date().toISOString(),
        lastHeartbeatAt: new Date().toISOString(),
        ...overrides,
    };
    return new Response(JSON.stringify(body), { status: body.status === 'ACQUIRED' ? 200 : 409 });
}

interface FetchSzenario {
    /** aufrufNummer beginnt bei 1 -- unterscheidet Mount-Acquire von einem spaeteren Retry-Klick. */
    acquire?: (aufrufNummer: number) => Response | Promise<Response>;
    onDelete?: () => void;
}

function buildFetchMock(szenario: FetchSzenario = {}) {
    let acquireAufrufe = 0;
    return vi.fn((url: string, options?: RequestInit) => {
        const methode = options?.method ?? 'GET';
        if (typeof url === 'string' && url.includes('/api/datensatz-locks/') && url.endsWith('/acquire')) {
            acquireAufrufe += 1;
            return Promise.resolve(szenario.acquire ? szenario.acquire(acquireAufrufe) : lockResponse());
        }
        if (typeof url === 'string' && url.includes('/api/datensatz-locks/') && url.endsWith('/heartbeat')) {
            return Promise.resolve(lockResponse());
        }
        if (typeof url === 'string' && url.includes('/api/datensatz-locks/') && methode === 'DELETE') {
            szenario.onDelete?.();
            return Promise.resolve(new Response(null, { status: 204 }));
        }
        return Promise.resolve(new Response(null, { status: 404 }));
    });
}

function renderSeite(pfad: string) {
    const router = createMemoryRouter([
        { path: '/dokument-editor', element: <DocumentEditorPage /> },
        { path: '*', element: <p>Andere Seite</p> },
    ], { initialEntries: ['/projekte', pfad] });
    const ansicht = render(
        <ToastProvider>
            <RouterProvider router={router} />
        </ToastProvider>
    );
    return { ...ansicht, router };
}

describe('DocumentEditorPage', () => {
    beforeEach(() => {
        mockState.speichernSpy = vi.fn(async () => true);
        mockState.mountCount = 0;
    });

    afterEach(() => {
        vi.useRealTimers();
        vi.restoreAllMocks();
    });

    describe('Neues, noch ungespeichertes Dokument (keine Id)', () => {
        it('zeigt den Editor sofort editierbar, ohne Lock-Anfrage und ohne Bearbeiten-Leiste', async () => {
            const fetchMock = buildFetchMock();
            global.fetch = fetchMock as unknown as typeof fetch;

            renderSeite('/dokument-editor?dokumentTyp=ANGEBOT');

            const editor = await screen.findByTestId('mock-editor');
            expect(editor).toHaveAttribute('data-readonly', 'false');
            expect(editor).toHaveAttribute('data-dokument-id', '');
            expect(screen.queryByRole('button', { name: 'Fertig' })).not.toBeInTheDocument();
            expect(screen.queryByRole('button', { name: 'Bearbeiten' })).not.toBeInTheDocument();
            expect(screen.queryByText('Dokument wird geöffnet ...')).not.toBeInTheDocument();

            // Kein Lock-Konzept ohne Id -- der Hook darf keinen Request schicken.
            const lockAufrufe = fetchMock.mock.calls.filter(call =>
                typeof call[0] === 'string' && call[0].includes('/api/datensatz-locks/')
            );
            expect(lockAufrufe).toHaveLength(0);
        });

        it(
            'flackert beim Anlegen (Id kommt ueber die URL) nicht auf readOnly und mountet den Editor nicht neu',
            async () => {
                // Verzoegertes Acquire: haelt die Seite absichtlich laenger im
                // Uebergangs-Fenster fest, in dem der Server noch nicht
                // geantwortet hat -- genau das Fenster, in dem ein an
                // lock.modus geklammertes readOnly frueher geflackert haette.
                let aufloesen!: (r: Response) => void;
                const wartendeAntwort = new Promise<Response>(resolve => {
                    aufloesen = resolve;
                });
                const fetchMock = buildFetchMock({ acquire: () => wartendeAntwort });
                global.fetch = fetchMock as unknown as typeof fetch;

                renderSeite('/dokument-editor?dokumentTyp=ANGEBOT');
                await screen.findByTestId('mock-editor');
                expect(mockState.mountCount).toBe(1);

                await act(async () => {
                    (await screen.findByRole('button', { name: 'Simuliere Anlegen' })).click();
                });

                // Mitten im Acquire-Roundtrip (Server hat noch nicht geantwortet):
                // weiterhin editierbar, weiterhin derselbe Editor, keine Vollbild-Ladeanzeige.
                expect(screen.getByTestId('mock-editor')).toHaveAttribute('data-readonly', 'false');
                expect(screen.queryByText('Dokument wird geöffnet ...')).not.toBeInTheDocument();
                expect(mockState.mountCount).toBe(1);

                await act(async () => {
                    aufloesen(lockResponse());
                    await Promise.resolve();
                    await Promise.resolve();
                });

                // Danach haelt die Seite das Lock wirklich (kein Unterschied fuer den Nutzer sichtbar).
                await screen.findByRole('button', { name: 'Fertig' });
                expect(screen.getByTestId('mock-editor')).toHaveAttribute('data-readonly', 'false');
                expect(mockState.mountCount).toBe(1);
            }
        );
    });

    describe('Bestehendes Dokument (mit Id)', () => {
        it('zeigt eine Vollbild-Ladeanzeige, solange das Lock noch nicht aufgeloest ist -- kein Editor im DOM', async () => {
            const wartendeAntwort = new Promise<Response>(() => {}); // niemals aufloesen
            const fetchMock = buildFetchMock({ acquire: () => wartendeAntwort });
            global.fetch = fetchMock as unknown as typeof fetch;

            renderSeite(`/dokument-editor?dokumentId=${DOKUMENT_ID}&dokumentTyp=RECHNUNG`);

            expect(await screen.findByText('Dokument wird geöffnet ...')).toBeInTheDocument();
            expect(screen.queryByTestId('mock-editor')).not.toBeInTheDocument();
        });

        it('oeffnet mit freiem Lock editierbar und zeigt die Bearbeiten-Leiste im Modus "Fertig"', async () => {
            const fetchMock = buildFetchMock();
            global.fetch = fetchMock as unknown as typeof fetch;

            renderSeite(`/dokument-editor?dokumentId=${DOKUMENT_ID}&dokumentTyp=RECHNUNG`);

            await screen.findByRole('button', { name: 'Fertig' });
            expect(screen.getByTestId('mock-editor')).toHaveAttribute('data-readonly', 'false');
            expect(screen.getByTestId('mock-editor')).toHaveAttribute('data-dokument-id', String(DOKUMENT_ID));
            expect(screen.queryByText('Du liest nur mit.')).not.toBeInTheDocument();
        });

        it('"Fertig" gibt frei (readOnly, "Sie lesen nur mit."), "Bearbeiten" erwirbt danach neu', async () => {
            const user = userEvent.setup();
            const fetchMock = buildFetchMock();
            global.fetch = fetchMock as unknown as typeof fetch;

            renderSeite(`/dokument-editor?dokumentId=${DOKUMENT_ID}&dokumentTyp=RECHNUNG`);
            await screen.findByRole('button', { name: 'Fertig' });

            await user.click(screen.getByRole('button', { name: 'Fertig' }));

            await waitFor(() =>
                expect(fetchMock).toHaveBeenCalledWith(
                    `/api/datensatz-locks/AUSGANG/${DOKUMENT_ID}`,
                    expect.objectContaining({ method: 'DELETE' })
                )
            );
            expect(await screen.findByText('Du liest nur mit.')).toBeInTheDocument();
            expect(screen.getByTestId('mock-editor')).toHaveAttribute('data-readonly', 'true');
            expect(screen.getByRole('button', { name: 'Bearbeiten' })).toBeEnabled();

            await user.click(screen.getByRole('button', { name: 'Bearbeiten' }));

            await screen.findByRole('button', { name: 'Fertig' });
            expect(screen.getByTestId('mock-editor')).toHaveAttribute('data-readonly', 'false');
        });

        it('zeigt bei fremder Sperre den Gesperrt-Hinweis mit Dummy-Namen, Editor readOnly', async () => {
            const fetchMock = buildFetchMock({ acquire: () => lockResponse({ status: 'LOCKED_BY_OTHER' }) });
            global.fetch = fetchMock as unknown as typeof fetch;

            renderSeite(`/dokument-editor?dokumentId=${DOKUMENT_ID}&dokumentTyp=RECHNUNG`);

            expect(await screen.findByText(new RegExp(HALTER_NAME))).toBeInTheDocument();
            expect(screen.getByTestId('mock-editor')).toHaveAttribute('data-readonly', 'true');
            // Uebernahmeversuch bleibt moeglich (kannBearbeiten=true bei locked-by-other).
            expect(screen.getByRole('button', { name: 'Bearbeiten' })).toBeEnabled();
        });

        it('zeigt bei einem Acquire-Fehler Hinweis + Toast und einen deaktivierten Knopf mit Tooltip', async () => {
            const fetchMock = buildFetchMock({
                acquire: () => new Response(null, { status: 500 }),
            });
            global.fetch = fetchMock as unknown as typeof fetch;

            renderSeite(`/dokument-editor?dokumentId=${DOKUMENT_ID}&dokumentTyp=RECHNUNG`);

            const treffer = await screen.findAllByText('Sperre konnte nicht geholt werden — bitte neu laden.');
            // Einmal als Inline-Hinweis auf der Seite, einmal als Toast.
            expect(treffer.length).toBeGreaterThanOrEqual(2);
            expect(screen.getByTestId('mock-editor')).toHaveAttribute('data-readonly', 'true');
            const bearbeitenKnopf = screen.getByRole('button', { name: 'Bearbeiten' });
            expect(bearbeitenKnopf).toBeDisabled();
            expect(bearbeitenKnopf).toHaveAttribute(
                'title',
                'Sperre konnte nicht geholt werden — bitte neu laden.'
            );
        });
    });

    describe('X-Button-Schliessen (onLockFreigeben)', () => {
        it(
            'blendet die eigene Leiste aus, sobald der Editor darueber die Sperre freigibt -- ' +
                'sonst wuerde sie den TabSchliessenHinweis des Editors (ganze Flaeche, keine Aktion) ueberlagern',
            async () => {
                const user = userEvent.setup();
                const fetchMock = buildFetchMock();
                global.fetch = fetchMock as unknown as typeof fetch;

                renderSeite(`/dokument-editor?dokumentId=${DOKUMENT_ID}&dokumentTyp=RECHNUNG`);
                await screen.findByRole('button', { name: 'Fertig' });

                await user.click(screen.getByRole('button', { name: 'LockFreigebenAufrufen' }));

                await waitFor(() => {
                    expect(screen.queryByRole('button', { name: 'Fertig' })).not.toBeInTheDocument();
                    expect(screen.queryByRole('button', { name: 'Bearbeiten' })).not.toBeInTheDocument();
                    expect(screen.queryByText('Du liest nur mit.')).not.toBeInTheDocument();
                });
                // Der Editor-Bereich selbst bleibt (der echte Editor entscheidet
                // intern, ob er TabSchliessenHinweis zeigt) -- nur die Leiste der
                // Seite verschwindet.
                expect(screen.getByTestId('mock-editor')).toBeInTheDocument();
            }
        );

        it(
            'blendet die Leiste SYNCHRON aus (bevor die Freigabe beim Server bestaetigt ist) -- ' +
                'sonst zeigt sie waehrend der gesamten Netzwerk-Laufzeit weiterhin einen aktiven "Bearbeiten"-Knopf ' +
                '(Design-/Code-Review Abschnitt 7-2, Befund 3: setSchliesstGerade muss VOR dem await stehen)',
            async () => {
                const fetchMock = buildFetchMock();
                global.fetch = fetchMock as unknown as typeof fetch;

                renderSeite(`/dokument-editor?dokumentId=${DOKUMENT_ID}&dokumentTyp=RECHNUNG`);
                await screen.findByRole('button', { name: 'Fertig' });

                // Bewusst `fireEvent` statt `userEvent.click(...)` und OHNE ein
                // umschliessendes `await`: der onClick-Handler ruft eine async
                // Funktion auf, deren synchroner Anteil (alles bis zum ersten
                // await) sofort innerhalb dieses `act()`-Aufrufs laeuft und
                // durchflusht wird -- die Netzwerkantwort (das DELETE) ist zu
                // diesem Zeitpunkt garantiert noch NICHT eingetroffen.
                act(() => {
                    fireEvent.click(screen.getByRole('button', { name: 'LockFreigebenAufrufen' }));
                });

                expect(screen.queryByRole('button', { name: 'Fertig' })).not.toBeInTheDocument();
                expect(screen.queryByRole('button', { name: 'Bearbeiten' })).not.toBeInTheDocument();

                // Sauber auslaufen lassen: der `await lock.freigeben()`-Teil
                // loest danach noch aus, ausserhalb des synchronen act()-Blocks
                // oben -- ohne diesen Abschluss meldet React-Testing-Library
                // eine State-Aenderung ausserhalb von act() (Warnung, kein
                // Testfehler, aber unsauber fuer nachfolgende Tests).
                await act(async () => {
                    await Promise.resolve();
                    await Promise.resolve();
                });
            }
        );

        it('normales "Fertig" (nicht ueber X-Button) blendet die Leiste NICHT aus -- "Sie lesen nur mit." bleibt sichtbar', async () => {
            const user = userEvent.setup();
            const fetchMock = buildFetchMock();
            global.fetch = fetchMock as unknown as typeof fetch;

            renderSeite(`/dokument-editor?dokumentId=${DOKUMENT_ID}&dokumentTyp=RECHNUNG`);
            await screen.findByRole('button', { name: 'Fertig' });

            await user.click(screen.getByRole('button', { name: 'Fertig' }));

            expect(await screen.findByText('Du liest nur mit.')).toBeInTheDocument();
            expect(screen.getByRole('button', { name: 'Bearbeiten' })).toBeInTheDocument();
        });
    });

    describe('„Fertig“ speichert zuerst', () => {
        async function oeffne() {
            const freigeben = vi.fn();
            global.fetch = buildFetchMock({ onDelete: freigeben }) as unknown as typeof fetch;
            renderSeite(`/dokument-editor?dokumentId=${DOKUMENT_ID}&dokumentTyp=RECHNUNG`);
            return { freigeben, fertig: await screen.findByRole('button', { name: 'Fertig' }) };
        }

        it('gibt erst nach dem Speichern frei; ein Doppelklick speichert nur einmal', async () => {
            let gespeichert: (ok: boolean) => void = () => { };
            mockState.speichernSpy = vi.fn(() => new Promise<boolean>(fertig => { gespeichert = fertig; }));
            const { freigeben, fertig } = await oeffne();

            act(() => { fertig.click(); fertig.click(); });
            fireEvent.click(fertig);
            expect(mockState.speichernSpy).toHaveBeenCalledTimes(1);
            expect(fertig).toBeDisabled();
            expect(freigeben).not.toHaveBeenCalled();

            await act(async () => gespeichert(true));
            expect(await screen.findByRole('button', { name: 'Bearbeiten' })).toBeEnabled();
            expect(freigeben).toHaveBeenCalledTimes(1);
        });

        it('behält die Sperre, wenn das Speichern scheitert', async () => {
            mockState.speichernSpy = vi.fn(async () => false);
            const { freigeben, fertig } = await oeffne();
            await act(async () => fertig.click());

            expect(freigeben).not.toHaveBeenCalled();
            expect(screen.getByRole('button', { name: 'Fertig' })).toBeEnabled();
            expect(screen.getByTestId('mock-editor')).toHaveAttribute('data-readonly', 'false');
        });
    });

    describe('Untaetigkeits-Timer', () => {
        it('speichert VOR dem Freigeben (Reihenfolge per Spy) und faellt danach in den Lesen-Modus zurueck', async () => {
            vi.useFakeTimers();
            const reihenfolge: string[] = [];
            mockState.speichernSpy = vi.fn(async () => {
                reihenfolge.push('speichern');
                return true;
            });
            const fetchMock = buildFetchMock({ onDelete: () => reihenfolge.push('freigeben') });
            global.fetch = fetchMock as unknown as typeof fetch;

            renderSeite(`/dokument-editor?dokumentId=${DOKUMENT_ID}&dokumentTyp=RECHNUNG`);
            await act(async () => {
                await vi.advanceTimersByTimeAsync(0);
            });
            expect(screen.getByRole('button', { name: 'Fertig' })).toBeInTheDocument();

            // Standard-Timeout aus useIdleTimer: 5 Minuten Untaetigkeit.
            await act(async () => {
                await vi.advanceTimersByTimeAsync(300_000);
            });

            expect(reihenfolge).toEqual(['speichern', 'freigeben']);
            expect(mockState.speichernSpy).toHaveBeenCalledTimes(1);
            expect(screen.getByRole('button', { name: 'Bearbeiten' })).toBeEnabled();
        });

        it('ist im Lesen-Modus (Fremdsperre) deaktiviert -- kein automatisches Freigeben ohne eigenes Lock', async () => {
            vi.useFakeTimers();
            const fetchMock = buildFetchMock({ acquire: () => lockResponse({ status: 'LOCKED_BY_OTHER' }) });
            global.fetch = fetchMock as unknown as typeof fetch;

            renderSeite(`/dokument-editor?dokumentId=${DOKUMENT_ID}&dokumentTyp=RECHNUNG`);
            await act(async () => {
                await vi.advanceTimersByTimeAsync(0);
            });

            await act(async () => {
                await vi.advanceTimersByTimeAsync(300_000);
            });

            // Kein Countdown-Band -- der Timer war nie aktiv (modus war nie 'bearbeiten').
            expect(screen.queryByText(/Wird in \d+ Sekunden freigegeben/)).not.toBeInTheDocument();
            expect(mockState.speichernSpy).not.toHaveBeenCalled();
        });
    });
});

describe('DocumentEditorPage, solange ein PDF entsteht', () => {
    const GRUND = 'Geht gleich wieder. Gerade entsteht ein PDF.';
    const klick = (name: string) => act(async () => { fireEvent.click(screen.getByRole('button', { name })); });

    beforeEach(() => { vi.stubGlobal('fetch', buildFetchMock()); });
    afterEach(() => { vi.unstubAllGlobals(); });

    it('sperrt „Fertig“ mit Grund und warnt beim Schließen des Tabs', async () => {
        renderSeite('/dokument-editor?dokumentId=1');
        const fertig = await screen.findByRole('button', { name: 'Fertig' });
        const verlassen = () => {
            const ereignis = new Event('beforeunload', { cancelable: true });
            window.dispatchEvent(ereignis);
            return ereignis.defaultPrevented;
        };

        await klick('Versand startet');
        expect(fertig).toBeDisabled();
        expect(fertig).toHaveAttribute('title', GRUND);
        expect(verlassen()).toBe(true);

        await klick('Versand fertig');
        expect(fertig).toBeEnabled();
        expect(verlassen()).toBe(false);
    });

    it('hält „Zurück“ an und sagt warum; danach geht es wieder', async () => {
        const { router } = renderSeite('/dokument-editor?dokumentId=1');
        await screen.findByRole('button', { name: 'Fertig' });

        await klick('Versand startet');
        await act(async () => { await router.navigate(-1); });
        expect(await screen.findByText(GRUND)).toBeInTheDocument();
        expect(screen.getByTestId('mock-editor')).toBeInTheDocument();

        await klick('Versand fertig');
        await act(async () => { await router.navigate(-1); });
        expect(await screen.findByText('Andere Seite')).toBeInTheDocument();
    });

    it('ein neues Dokument bekommt seine Nummer trotzdem in die Adresse', async () => {
        renderSeite('/dokument-editor?dokumentTyp=ANGEBOT');
        await klick('Versand startet');
        await klick('Simuliere Anlegen');
        await waitFor(() => expect(screen.getByTestId('mock-editor')).toHaveAttribute('data-dokument-id', '1'));
    });
});
