import { useId, type ComponentType, type ReactNode } from 'react';
import { Cake, Edit2, Loader2, Mail, Phone, Smartphone, Star, StickyNote, Trash2 } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { ZurueckrufenKnopf } from '../telefon/ZurueckrufenKnopf';
import type { AnsprechpartnerVorgang } from './useAnsprechpartner';
import { anzeigeName, type Ansprechpartner } from './ansprechpartnerEntwurf';

/** „1. Mai“: Tag und Monat, ohne Jahr und ohne Alter. */
function geburtstagOhneJahr(iso: string): string {
    const [jahr, monat, tag] = iso.split('-').map(Number);
    return new Date(jahr, monat - 1, tag).toLocaleDateString('de-DE', { day: 'numeric', month: 'long' });
}

interface Props {
    ansprechpartner: Ansprechpartner;
    /** Was an dieser Person gerade gespeichert wird. */
    laeuft: AnsprechpartnerVorgang['art'] | null;
    gesperrt: boolean;
    onBearbeiten: () => void;
    onLoeschen: () => void;
    /** Nur beim Kunden: diese Person zur Hauptperson machen. */
    onAlsHaupt?: () => void;
}

/** Eine Person im Reiter „Ansprechpartner“: Name, Aufgabe, Nummern, E-Mail, Notiz, Stift und Mülleimer. */
export function AnsprechpartnerKarte({ ansprechpartner: ap, laeuft, gesperrt, onBearbeiten, onLoeschen, onAlsHaupt }: Props) {
    const nameId = useId();
    const loescht = laeuft === 'loeschen';
    const name = anzeigeName(ap);
    // Für Knopf-Namen ohne Anrede: „Max Mustermann bearbeiten“.
    const kurzName = anzeigeName({ ...ap, anrede: null });
    // Zwei Nummern: der Anrufen-Knopf sagt, welche er wählt.
    const wer = (art: string) => (ap.telefon && ap.mobiltelefon ? `${kurzName} (${art})` : kurzName);
    return (
        <li aria-labelledby={nameId} className="flex items-start gap-3 rounded-lg border border-slate-200 bg-white p-4 shadow-sm">
            <div className="min-w-0 flex-1">
                <div className="flex flex-wrap items-center gap-x-2 gap-y-1">
                    <p id={nameId} className="min-w-0 text-base font-semibold text-slate-900 break-words">{name}</p>
                    {ap.hauptansprechpartner && (
                        <span className="rounded-full border border-rose-200 bg-rose-50 px-2 py-0.5 text-xs font-medium text-rose-700">Hauptansprechpartner</span>
                    )}
                </div>
                {ap.aufgabe && <p className="text-sm text-slate-500 break-words">{ap.aufgabe}</p>}
                <div className="mt-2 space-y-1 text-sm text-slate-700">
                    {ap.telefon && <Nummer symbol={Phone} titel="Telefon" nummer={ap.telefon} wer={wer('Telefon')} />}
                    {ap.mobiltelefon && <Nummer symbol={Smartphone} titel="Handy" nummer={ap.mobiltelefon} wer={wer('Handy')} />}
                    {ap.email && (
                        <Zeile symbol={Mail} titel="E-Mail">
                            <a href={`mailto:${encodeURI(ap.email)}`} className="text-rose-700 hover:underline break-all">{ap.email}</a>
                        </Zeile>
                    )}
                    {ap.geburtstag && (
                        <Zeile symbol={Cake} titel="Geburtstag">
                            <span>{geburtstagOhneJahr(ap.geburtstag)}</span>
                        </Zeile>
                    )}
                    {ap.notiz && (
                        <Zeile symbol={StickyNote} titel="Notiz">
                            <span className="whitespace-pre-line break-words text-slate-600">{ap.notiz}</span>
                        </Zeile>
                    )}
                </div>
                {onAlsHaupt && !ap.hauptansprechpartner && (
                    <Button
                        variant="outline"
                        size="sm"
                        onClick={onAlsHaupt}
                        disabled={gesperrt}
                        aria-busy={laeuft === 'haupt'}
                        aria-label={`${kurzName} als Hauptansprechpartner festlegen`}
                        className="mt-3"
                    >
                        {laeuft === 'haupt'
                            ? <Loader2 aria-hidden="true" className="w-4 h-4 mr-2 motion-safe:animate-spin" />
                            : <Star aria-hidden="true" className="w-4 h-4 mr-2" />}
                        Als Hauptansprechpartner festlegen
                    </Button>
                )}
            </div>
            <div className="flex shrink-0 gap-1">
                <Button
                    variant="ghost"
                    size="sm"
                    onClick={onBearbeiten}
                    disabled={gesperrt}
                    aria-label={`${kurzName} bearbeiten`}
                    title="Ansprechpartner bearbeiten"
                    className="h-8 w-8 p-0"
                >
                    <Edit2 aria-hidden="true" className="w-4 h-4" />
                </Button>
                <Button
                    variant="ghost"
                    size="sm"
                    onClick={onLoeschen}
                    disabled={gesperrt}
                    aria-busy={loescht}
                    aria-label={`${kurzName} löschen`}
                    title="Ansprechpartner löschen"
                    className="h-8 w-8 p-0 text-red-600 hover:bg-red-50 hover:text-red-700"
                >
                    {loescht
                        ? <Loader2 aria-hidden="true" className="w-4 h-4 motion-safe:animate-spin" />
                        : <Trash2 aria-hidden="true" className="w-4 h-4" />}
                </Button>
            </div>
        </li>
    );
}

function Zeile({ symbol: Symbol, titel, children }: { symbol: ComponentType<{ className?: string }>; titel: string; children: ReactNode }) {
    return (
        <p className="flex min-w-0 items-start gap-2">
            <Symbol aria-hidden="true" className="mt-0.5 h-4 w-4 shrink-0 text-slate-400" />
            <span className="sr-only">{titel}: </span>
            <span className="min-w-0">{children}</span>
        </p>
    );
}

function Nummer({ symbol, titel, nummer, wer }: { symbol: ComponentType<{ className?: string }>; titel: string; nummer: string; wer: string }) {
    return (
        <div className="flex items-center gap-1">
            <Zeile symbol={symbol} titel={titel}>
                <a href={`tel:${nummer}`} className="tabular-nums hover:text-rose-700 hover:underline">{nummer}</a>
            </Zeile>
            <ZurueckrufenKnopf nummer={nummer} wer={wer} anrufen />
        </div>
    );
}
