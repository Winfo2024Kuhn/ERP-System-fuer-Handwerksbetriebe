import { useEffect, useId, useRef, useState, type ClipboardEvent, type FormEvent } from 'react';
import { Gem, Undo2 } from 'lucide-react';
import { Link } from 'react-router-dom';
import { Button } from '../../../components/ui/button';
import { useConfirm } from '../../../components/ui/confirm-dialog';
import { HintergrundInfo } from '../../../components/ui/info-button';
import { LadeAnzeige, VerbindungsHinweis } from '../../../components/ui/lade-anzeige';
import { useToast } from '../../../components/ui/toast';
import { Label } from '../../../components/ui/label';
import { useDateiAblage } from '../../../hooks/useDateiAblage';
import { useGeladeneDaten } from '../../../hooks/useGeladeneDaten';
import { KiSchritteLive } from '../../ki/KiSchritte';
import { MusterbilderFeld } from './MusterbilderFeld';
import { ladeKiStand } from './signaturApi';
import { Abschnitt } from '../gemeinsam/FormularTeile';
import type { useKiGestalten } from './useKiGestalten';
import { useMusterbilder } from './useMusterbilder';

const BEISPIELE = ['Logo nach rechts', 'Name größer und fett', 'Alles in einer Zeile'];
/** Steht im leeren Wunschfeld, sobald ein Musterbild dabei ist. */
const WUNSCH_WIE_BILD = 'Gestalte die Signatur so wie auf dem Bild.';
const MIN_WUNSCH = 3;
const MAX_WUNSCH = 2000;

/** Signatur in eigenen Worten ändern lassen, Schritt für Schritt und nur im Entwurf. */
export function KiGestalten({ ki, gesperrt }: { ki: ReturnType<typeof useKiGestalten>; gesperrt: boolean }) {
    const toast = useToast();
    const { daten: stand, fehler, neuLaden } = useGeladeneDaten('ki-stand', ladeKiStand, toast.error);
    const aktiv = stand?.verfuegbar === true;
    return (
        <Abschnitt
            titel="Mit KI gestalten"
            icon={<Gem aria-hidden="true" className="h-4 w-4 text-rose-600" />}
            info={<HintergrundInfo titel="Mit KI gestalten"
                hintergrund="Dein Wunsch und der Aufbau der Signatur gehen an den eingestellten KI-Anbieter. Firmenangaben, Nummern, Adressen und Bilder ersetzt das Programm vorher, soweit es sie erkennt. Namen und anderer fest eingetippter Text gehen mit, ebenso alles, was du in den Wunsch schreibst. Musterbilder, die du hinzufügst, gehen vollständig an den KI-Anbieter, mit allem, was darauf zu sehen ist. Das Programm speichert sie nicht."
                wirkung="Die KI ändert nur den Entwurf hier. Deine Mails ändern sich erst, wenn du speicherst." />}
            satz={aktiv ? 'Sag, was anders werden soll. Gespeichert wird erst mit „Speichern“.' : undefined}
        >
            {!stand && (fehler ? <VerbindungsHinweis text={fehler} onErneut={neuLaden} /> : <LadeAnzeige text="KI-Hilfe wird geladen…" onErneut={neuLaden} />)}
            {stand && !aktiv && (
                <p className="rounded-lg border border-slate-200 bg-slate-50 p-3 text-sm text-slate-700">
                    {stand.hinweis ?? 'Die KI-Hilfe für Signaturen ist ausgeschaltet.'}{' '}
                    <Link to="/einstellungen#ki/funktionen" className="font-medium text-rose-700 underline underline-offset-2 hover:text-rose-800">Zu den KI-Funktionen</Link>
                </p>
            )}
            {aktiv && <KiVerlauf ki={ki} gesperrt={gesperrt} bilderGrund={stand.bilderMoeglich ? null : stand.hinweis ?? 'Der eingestellte KI-Anbieter kann keine Bilder lesen.'} />}
        </Abschnitt>
    );
}

interface KiVerlaufProps {
    ki: ReturnType<typeof useKiGestalten>;
    /** Das HTML wird gerade geladen oder gespeichert. */
    gesperrt: boolean;
    bilderGrund: string | null;
}

function KiVerlauf({ ki, gesperrt, bilderGrund }: KiVerlaufProps) {
    const id = useId();
    const confirm = useConfirm();
    const [wunsch, setWunsch] = useState('');
    const zu = gesperrt || ki.laedt;
    const muster = useMusterbilder();
    const mitBildern = muster.bilder.length > 0;
    const bilderGehen = !bilderGrund;
    const letzteAntwort = useRef<HTMLLIElement>(null);
    const anzahl = ki.schritte.length;
    // Beim ersten Schritt klappt weiter oben das eigene HTML auf: die Antwort trotzdem im Blick behalten.
    useEffect(() => {
        if (anzahl > 0) letzteAntwort.current?.scrollIntoView?.({ block: 'nearest' });
    }, [anzahl]);
    const zuKurz = wunsch.trim().length < MIN_WUNSCH;

    const senden = async (event?: FormEvent) => {
        event?.preventDefault();
        if (zuKurz || zu || muster.laedt) return;
        if (await ki.gestalte(wunsch.trim(), muster.bilder.map(({ name, dataUri }) => ({ name, dataUri })))) setWunsch('');
    };

    const nimmBilder = async (dateien: File[]) => {
        if (await muster.hinzufuegen(dateien)) setWunsch((w) => (w.trim() ? w : WUNSCH_WIE_BILD));
    };
    const entferneBild = (bildId: number) => {
        if (muster.bilder.length === 1) setWunsch((w) => (w === WUNSCH_WIE_BILD ? '' : w));
        muster.entfernen(bildId);
    };
    const { drueber } = useDateiAblage({ aktiv: bilderGehen, gesperrt: zu || muster.laedt, nimmt: (typ) => typ.startsWith('image/'), onDatei: (_, alle) => void nimmBilder(alle) });

    /** Screenshot mit Strg+V. Aus Word oder Excel kommt Text samt Bild: dann ist der Text gemeint. */
    const fuegeEin = (event: ClipboardEvent) => {
        const bilder = Array.from(event.clipboardData.files).filter((d) => d.type.startsWith('image/'));
        if (bilder.length === 0 || !bilderGehen || zu || event.clipboardData.getData('text/plain')) return;
        event.preventDefault();
        void nimmBilder(bilder);
    };

    const rueckgaengig = async (schrittId: number) => {
        if (ki.vonHandGeaendert && !await confirm({
            title: 'Auch deine Änderungen am HTML verwerfen?', message: 'Du hast das HTML nach dem letzten KI-Schritt selbst geändert. Beim Rückgängigmachen geht das verloren.',
            confirmLabel: 'Verwerfen', cancelLabel: 'Abbrechen', variant: 'warning', standardFokus: 'abbrechen',
        })) return;
        ki.rueckgaengig(schrittId);
    };

    return (
        <div className="space-y-3">
            {ki.schritte.length > 0 && (
                <ol aria-label="Bisherige Schritte" className="space-y-3">
                    {ki.schritte.map((s, index) => (
                        <li key={s.id} ref={index === anzahl - 1 ? letzteAntwort : undefined} className="scroll-mb-64 space-y-1.5">
                            <p className="ml-auto w-fit max-w-[85%] rounded-lg bg-rose-50 px-3 py-2 text-sm text-slate-900 [overflow-wrap:anywhere]">{s.wunsch}</p>
                            <div className="flex w-fit max-w-[85%] items-start gap-2 rounded-lg bg-slate-100 px-3 py-2">
                                <p className="min-w-0 text-sm text-slate-800 [overflow-wrap:anywhere]">{s.antwort}</p>
                                <Button type="button" variant="ghost" size="sm" className="-my-1 shrink-0 px-2 py-1 text-xs" disabled={zu}
                                    aria-label={`Rückgängig: ${s.wunsch}`} title={index < ki.schritte.length - 1 ? 'Macht auch die Schritte danach rückgängig.' : undefined}
                                    onClick={() => void rueckgaengig(s.id)}>
                                    <Undo2 aria-hidden="true" className="h-4 w-4" /> Rückgängig
                                </Button>
                            </div>
                        </li>
                    ))}
                </ol>
            )}
            {ki.laedt && <KiSchritteLive schritte={[]} onAbbrechen={ki.abbrechen} />}
            <form onSubmit={(e) => void senden(e)} onPaste={fuegeEin} className="space-y-2">
                <Label htmlFor={id}>Wie soll die Signatur aussehen?</Label>
                <textarea id={id} value={wunsch} rows={2} maxLength={MAX_WUNSCH} disabled={zu} onChange={(e) => setWunsch(e.target.value)}
                    onKeyDown={(e) => {
                        if (e.key !== 'Enter' || e.shiftKey || e.nativeEvent.isComposing) return;
                        e.preventDefault();
                        void senden();
                    }}
                    className="w-full resize-y rounded border border-slate-200 bg-white px-3 py-2 text-sm text-slate-900 focus:outline-none focus:ring-2 focus:ring-rose-500 disabled:opacity-60" />
                <MusterbilderFeld muster={muster} grund={bilderGrund} gesperrt={zu} drueber={drueber} onDateien={(d) => void nimmBilder(d)} onEntfernen={entferneBild} />
                <div className="flex items-end gap-3">
                    <div className="flex min-w-0 flex-1 flex-wrap gap-1.5">
                    {(mitBildern ? ['So wie auf dem Bild', ...BEISPIELE] : BEISPIELE).map((b, i) => (
                        <button key={b} type="button" disabled={zu} onClick={() => setWunsch(mitBildern && i === 0 ? WUNSCH_WIE_BILD : b)}
                            className="rounded-full border border-slate-200 bg-white px-3 py-1 text-xs font-medium text-slate-700 transition-colors hover:border-rose-300 hover:text-rose-700 focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500 disabled:opacity-50">
                            {b}
                        </button>
                    ))}
                    </div>
                    <Button type="submit" variant="outline" size="sm" className="shrink-0" disabled={zuKurz || zu || muster.laedt} title={zuKurz ? 'Schreib zuerst, was sich ändern soll.' : undefined}>
                        <Gem aria-hidden="true" className="h-4 w-4" /> Entwurf ändern
                    </Button>
                </div>
            </form>
        </div>
    );
}
