import { useState } from 'react';
import { AlertCircle, Inbox, MailCheck } from 'lucide-react';
import { fehlerText } from '../../../../lib/apiFehler';
import { cn } from '../../../../lib/utils';
import {
    immerFuerAlleSichtbar,
    parseSichtbarkeitsAbteilungen,
    parseSichtbarkeitsBenutzer,
    sichtbarkeitAusPostfach,
    sichtbarkeitGeaendert,
    type PostfachDto,
    type SichtbarkeitsAuswahl,
} from '../../../../features/email/postfach';
import { KartenFuss } from '../../../themen/KartenFuss';
import { HintergrundInfo } from '../../../ui/info-button';
import { useToast } from '../../../ui/toast';
import { EinstellungsKarte } from '../../EinstellungsKarte';
import type { Einstellung } from '../../useEinstellung';
import { speichereSichtbarkeit } from './postfachRechte';
import { PostfachSichtbarkeit } from './PostfachSichtbarkeit';
import { useNachladeListe } from './useNachladeListe';

/** Kopie ohne den Eintrag `id`. */
function ohne<T>(eintraege: Record<number, T>, id: number): Record<number, T> {
    const rest = { ...eintraege };
    delete rest[id];
    return rest;
}

/**
 * Einstellungen → Abteilungen & Rechte: Wer sieht welches E-Mail-Postfach?
 *
 * <p>Je Postfach „Alle im Betrieb“ oder „Nur bestimmte“. „Speichern“ sichert
 * alle geänderten Postfächer nacheinander, denn jedes hat seinen eigenen
 * Endpunkt. Lehnt der Server eines ab, steht der Grund an der Zeile und nur
 * diese Änderung bleibt offen. Die Häkchen-Listen für Abteilungen und Benutzer
 * werden einmal geladen, und erst, wenn ein Postfach auf „Nur bestimmte“ steht.</p>
 */
export function PostfachSichtbarkeitKarte({ einstellung }: { einstellung: Einstellung<PostfachDto[]> }) {
    const toast = useToast();
    const [entwuerfe, setEntwuerfe] = useState<Record<number, SichtbarkeitsAuswahl>>({});
    const [zeilenFehler, setZeilenFehler] = useState<Record<number, string>>({});
    const [speichert, setSpeichert] = useState(false);
    const postfaecher = einstellung.wert ?? [];

    const auswahl = (postfach: PostfachDto) => entwuerfe[postfach.id] ?? sichtbarkeitAusPostfach(postfach);
    const geaenderte = postfaecher.filter((p) => !immerFuerAlleSichtbar(p) && sichtbarkeitGeaendert(p, auswahl(p)));
    const brauchtListen = postfaecher.some((p) => !immerFuerAlleSichtbar(p) && !auswahl(p).sichtbarFuerAlle);

    const abteilungen = useNachladeListe('/api/abteilungen/berechtigungen', brauchtListen,
        parseSichtbarkeitsAbteilungen, 'Abteilungen konnten nicht geladen werden.');
    const benutzer = useNachladeListe('/api/frontend-users', brauchtListen,
        parseSichtbarkeitsBenutzer, 'Benutzer konnten nicht geladen werden.');

    const aendere = (postfach: PostfachDto, wert: SichtbarkeitsAuswahl) => {
        setEntwuerfe((vorher) => ({ ...vorher, [postfach.id]: wert }));
        setZeilenFehler((vorher) => ohne(vorher, postfach.id));
    };

    const speichern = async () => {
        setSpeichert(true);
        let nachladen = false;
        for (const postfach of geaenderte) {
            try {
                const neu = await speichereSichtbarkeit(postfach.id, auswahl(postfach));
                toast.success(`Sichtbarkeit für ${postfach.emailAdresse} gespeichert.`);
                // Gespeichert, aber die Antwort ist unbrauchbar: frischen Stand vom Server holen.
                if (!neu) nachladen = true;
                else einstellung.setWert((bisher) => bisher.map((p) => (p.id === postfach.id ? { ...p, ...neu } : p)));
                setEntwuerfe((vorher) => ohne(vorher, postfach.id));
            } catch (err) {
                const text = fehlerText(err, 'Sichtbarkeit konnte nicht gespeichert werden.');
                setZeilenFehler((vorher) => ({ ...vorher, [postfach.id]: text }));
                toast.error(text);
            }
        }
        if (nachladen) einstellung.neuLaden();
        setSpeichert(false);
    };

    return (
        <EinstellungsKarte
            icon={<MailCheck className="h-5 w-5 text-rose-600" aria-hidden="true" />}
            titel="Wer sieht welches E-Mail-Postfach?"
            info={<SichtbarkeitInfo />}
            satz="Hier legst du fest, wer im E-Mail-Center die Mails eines Postfachs sieht. Der Inhaber eines Postfachs und Admins sehen es immer."
            // Beim Neuladen nach dem Speichern bleibt die Liste stehen.
            stand={{ ...einstellung, laedt: einstellung.laedt && !einstellung.wert }}
            speichert={speichert}
            fuss={postfaecher.some((p) => !immerFuerAlleSichtbar(p)) && (
                <KartenFuss geaendert={geaenderte.length > 0} speichert={speichert} onSpeichern={() => void speichern()} was="der Sichtbarkeit der Postfächer" />
            )}
        >
            {postfaecher.length === 0 ? (
                <div className="flex flex-col items-center gap-2 rounded-xl border border-dashed border-slate-300 px-6 py-8 text-center">
                    <Inbox className="h-8 w-8 text-slate-400" aria-hidden="true" />
                    <p className="font-medium text-slate-700">Noch kein Postfach eingerichtet.</p>
                    <p className="max-w-md text-sm text-slate-500">
                        Postfächer richtest du unter{' '}
                        <a href="#email" className="rounded font-medium text-rose-700 underline-offset-2 hover:underline focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500">Einstellungen → E-Mail</a>{' '}
                        ein. Danach stellst du hier ein, wer sie sehen darf.
                    </p>
                </div>
            ) : (
                <ul className="divide-y divide-slate-200 rounded-lg border border-slate-200" aria-label="Sichtbarkeit der Postfächer">
                    {postfaecher.map((postfach) => (
                        <li key={postfach.id} className={cn('p-4', !postfach.aktiv && 'bg-slate-50/70')}>
                            <PostfachKopf postfach={postfach} />
                            {immerFuerAlleSichtbar(postfach) ? (
                                <p className="mt-1 text-sm text-slate-600">
                                    {postfach.hauptpostfach ? 'Das Hauptpostfach sieht jeder im Betrieb.' : 'Das Postfach für Rechnungen & Mahnungen sieht jeder im Betrieb.'}
                                </p>
                            ) : (
                                <div className="mt-3">
                                    <PostfachSichtbarkeit
                                        postfachName={postfach.emailAdresse}
                                        wert={auswahl(postfach)}
                                        onChange={(neu) => aendere(postfach, neu)}
                                        abteilungen={abteilungen}
                                        benutzer={benutzer}
                                        bekannteAbteilungen={postfach.sichtbarFuerAbteilungen}
                                        bekannteBenutzer={postfach.sichtbarFuerBenutzer}
                                        disabled={speichert}
                                    />
                                    {zeilenFehler[postfach.id] && (
                                        <div role="alert" className="mt-3 flex items-start gap-2 rounded-lg border border-rose-200 bg-rose-50 p-3 text-sm text-rose-800">
                                            <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
                                            {zeilenFehler[postfach.id]}
                                        </div>
                                    )}
                                </div>
                            )}
                        </li>
                    ))}
                </ul>
            )}
        </EinstellungsKarte>
    );
}

function SichtbarkeitInfo() {
    return (
        <HintergrundInfo
            titel="Wer sieht welches E-Mail-Postfach?"
            hintergrund="Die Auswahl gilt für das E-Mail-Center. Das Hauptpostfach und das Postfach für Rechnungen & Mahnungen sieht jeder im Betrieb."
            wirkung="Mails, die einem Projekt, einer Anfrage oder einem Lieferanten zugeordnet sind, sieht jeder in diesen Reitern."
        />
    );
}

/** Adresse des Postfachs mit seinen Schildern. */
function PostfachKopf({ postfach }: { postfach: PostfachDto }) {
    return (
        <div className="flex flex-wrap items-center gap-2">
            <span className="break-all font-semibold text-slate-900">{postfach.emailAdresse}</span>
            {postfach.anzeigename && <span className="text-sm text-slate-500">{postfach.anzeigename}</span>}
            {postfach.hauptpostfach && (
                <span className="rounded-full border border-rose-200 bg-rose-50 px-2 py-0.5 text-xs font-medium text-rose-700">
                    Hauptpostfach
                </span>
            )}
            {postfach.fuerGeschaeftsdokumente && (
                <span className="rounded-full border border-slate-200 bg-slate-100 px-2 py-0.5 text-xs font-medium text-slate-700">
                    Rechnungen &amp; Mahnungen
                </span>
            )}
            {postfach.laeuftAus && (
                <span className="rounded-full border border-slate-200 bg-slate-50 px-2 py-0.5 text-xs font-medium text-slate-600"
                    title="Läuft aus: Mails kommen weiter an, Antworten gehen über das Hauptpostfach raus, für neue Mails nicht mehr wählbar.">
                    läuft aus
                </span>
            )}
            {!postfach.aktiv && (
                <span className="rounded-full border border-slate-200 bg-slate-100 px-2 py-0.5 text-xs font-medium text-slate-600"
                    title={immerFuerAlleSichtbar(postfach)
                        ? 'Solange es ausgeschaltet ist, sehen nur Admins seine Mails.'
                        : 'Solange es ausgeschaltet ist, sehen nur Admins seine Mails. Die Auswahl gilt wieder, sobald es eingeschaltet ist.'}>
                    ausgeschaltet
                </span>
            )}
        </div>
    );
}
