import { useMemo, type MouseEvent } from 'react';
import { filtereEntwuerfe, type DraftItem, type EmailItem, type FolderType } from './emailCenterModel';
import { EmailEntwurfZeile } from './EmailEntwurfZeile';
import { EmailListenKopf } from './EmailListenKopf';
import { EmailListenZeile } from './EmailListenZeile';
import { EmailListeLaedt, EmailListeLeer, EmailListenEnde, EmailSuchFehler, type LeerArt } from './EmailListenZustand';
import { dreissigTageHinweis, type ListenAnsicht, type Sortierung } from './listenAnsicht';
import { listenFussText } from './listenFuss';
import type { EmailSuche } from './useEmailSuche';
import { useNachladenAmEnde } from './useNachladenAmEnde';

export interface EmailListenSpalteProps {
    ordner: FolderType;
    breite: number;
    suche: EmailSuche;
    ansicht: ListenAnsicht;
    /** Die Ordnerliste, wie die Seite sie geladen hat; `mails` sind bei aktiver Suche die Treffer. */
    stand: {
        mails: EmailItem[];
        entwuerfe: DraftItem[];
        ungelesen: number;
        /** Gesamtzahl des Ordners; `null`, wenn ein Filter gilt und sie in die Irre führen würde. */
        gesamt: number | null;
        laedt: boolean;
        laedtMehr: boolean;
        hatMehr: boolean;
        nachladen: () => void;
    };
    /** Was die Seite über eine einzelne Zeile weiß. */
    zeilen: {
        ausgewaehlt: ReadonlySet<number>;
        name: (email: EmailItem) => string;
        ungelesen: (email: EmailItem) => boolean;
        imPapierkorb: (email: EmailItem) => boolean;
        eigenerName: string | null;
    };
    aktionen: {
        oeffnen: (ereignis: MouseEvent, email: EmailItem) => void;
        stern: (email: EmailItem) => void;
        loeschen: (email: EmailItem) => void;
        entwurfOeffnen: (entwurf: DraftItem) => void;
        entwurfLoeschen: (entwurfId: number, ereignis: MouseEvent) => void;
        alleGelesen: () => void;
        nachAbruf: () => void;
    };
}

const zeitpunkt = (entwurf: DraftItem) => entwurf.updatedAt ? new Date(entwurf.updatedAt).getTime() : 0;

function sichtbareEntwuerfe(entwuerfe: DraftItem[], begriff: string, sortierung: Sortierung): DraftItem[] {
    return [...filtereEntwuerfe(entwuerfe, begriff)]
        .sort((a, b) => sortierung === 'desc' ? zeitpunkt(b) - zeitpunkt(a) : zeitpunkt(a) - zeitpunkt(b));
}

/** Mittlere Spalte des E-Mail-Centers: Kopf, Mail-Liste (oder Entwürfe, Suchtreffer) und Fußzeile. */
export function EmailListenSpalte({ ordner, breite, suche, ansicht, stand, zeilen, aktionen }: EmailListenSpalteProps) {
    const { aktiv: sucht, begriff, modus, setModus } = suche;
    const alleOrdner = sucht && modus === 'alle';
    const sucheUeberall = () => setModus('alle');
    const zeigtEntwuerfe = ordner === 'drafts' && !sucht;

    const entwuerfe = useMemo(() => sichtbareEntwuerfe(stand.entwuerfe, begriff, ansicht.sortierung), [stand.entwuerfe, begriff, ansicht.sortierung]);
    // Zu welcher Mail es einen offenen Antwort-Entwurf gibt.
    const entwurfZuMail = useMemo(
        () => new Map(stand.entwuerfe.flatMap(entwurf => entwurf.replyEmailId ? [[entwurf.replyEmailId, entwurf] as const] : [])),
        [stand.entwuerfe]);

    const anzahl = zeigtEntwuerfe ? entwuerfe.length : stand.mails.length;
    const hatMehr = sucht ? suche.hatMehr : stand.hatMehr;
    const nachladen = sucht ? suche.mehrLaden : stand.nachladen;
    // Nach einem gescheiterten Nachladen der Suche nur noch per Knopf, sonst liefe es in einer Schleife.
    const ende = useNachladenAmEnde(nachladen, !(sucht && suche.nachladeFehler), `${sucht}|${hatMehr}|${anzahl}`);

    const hinweis = sucht || ansicht.verdacht.aktiv ? null : dreissigTageHinweis(ordner, ansicht.leseFilter);
    const leerArt: LeerArt = sucht ? 'suche'
        : zeigtEntwuerfe ? 'entwuerfe'
            : ansicht.verdacht.aktiv ? 'verdacht' : ansicht.leseFilter === 'unread' && ordner !== 'sent' ? 'ungelesen' : 'ordner';

    return (
        <div style={{ width: breite }} className="flex min-w-[280px] shrink-0 flex-col border-r border-slate-200 bg-white">
            <EmailListenKopf ordner={ordner} suche={suche} ansicht={ansicht} ungelesen={stand.ungelesen}
                hatMehr={!zeigtEntwuerfe && stand.hatMehr}
                onAlleGelesen={aktionen.alleGelesen} onAbgerufen={aktionen.nachAbruf} />

            <div className="flex-1 overflow-y-auto">
                {(sucht ? suche.laedt : stand.laedt) ? (
                    <EmailListeLaedt />
                ) : sucht && suche.fehler ? (
                    <EmailSuchFehler onErneut={suche.neuLaden} />
                ) : anzahl === 0 ? (
                    <EmailListeLeer art={leerArt} begriff={begriff} modus={modus} onAlleOrdner={sucheUeberall} hinweis={hinweis} />
                ) : (
                    <div className="divide-y divide-slate-100">
                        {zeigtEntwuerfe ? entwuerfe.map(entwurf => (
                            <EmailEntwurfZeile key={entwurf.id} entwurf={entwurf} eigenerName={zeilen.eigenerName}
                                onOeffnen={aktionen.entwurfOeffnen} onLoeschen={aktionen.entwurfLoeschen} />
                        )) : stand.mails.map(email => (
                            <EmailListenZeile key={email.id} email={email} name={zeilen.name(email)}
                                ausgewaehlt={zeilen.ausgewaehlt.has(email.id)} ungelesen={zeilen.ungelesen(email)}
                                zeigeOrdner={alleOrdner} imPapierkorb={zeilen.imPapierkorb(email)}
                                ziehbar={ordner !== 'sent'} entwurf={entwurfZuMail.get(email.id)}
                                onOeffnen={aktionen.oeffnen} onStern={aktionen.stern}
                                onLoeschen={aktionen.loeschen} onEntwurf={aktionen.entwurfOeffnen} />
                        ))}
                        {!zeigtEntwuerfe && (
                            <EmailListenEnde ref={ende} laedtMehr={sucht ? suche.laedtMehr : stand.laedtMehr}
                                hatMehr={hatMehr} onMehr={nachladen} hinweis={hinweis}
                                onAlleOrdner={sucht && !alleOrdner ? sucheUeberall : undefined} />
                        )}
                    </div>
                )}
            </div>

            <div className="flex items-center justify-between gap-2 border-t border-slate-200 px-4 py-2.5 text-xs text-slate-500">
                <span>{listenFussText({
                    sichtbar: anzahl,
                    gesamt: sucht ? null : stand.gesamt,
                    art: sucht ? 'treffer' : zeigtEntwuerfe ? 'entwuerfe' : 'mails',
                })}</span>
                {!zeigtEntwuerfe && zeilen.ausgewaehlt.size > 0 && (
                    <span className="font-medium text-rose-600">{zeilen.ausgewaehlt.size} ausgewählt</span>
                )}
            </div>
        </div>
    );
}
