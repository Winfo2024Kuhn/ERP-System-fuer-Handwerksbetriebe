import { useRef } from 'react';
import { SegmentAuswahl } from '../../components/ui/segment-auswahl';
import { AeltesteZuerstLeiste, VerdachtFilterLeiste } from './AbweichungsLeisten';
import { EmailAbrufKnopf } from './EmailAbrufKnopf';
import { EmailListenMenue } from './EmailListenMenue';
import { EmailOrdnerInfo } from './EmailOrdnerInfo';
import { EmailSuchfeld, EmailSuchOrt, type KopfSuche } from './EmailSuchfeld';
import type { FolderType, ReadFilter } from './emailCenterModel';
import { ordnerName } from './emailOrdner';
import { hatLeseStatus, type ListenAnsicht } from './listenAnsicht';
import { useFokusImKopf } from './useFokusImKopf';

export interface EmailListenKopfProps {
    ordner: FolderType;
    suche: KopfSuche;
    ansicht: ListenAnsicht;
    /** Ungelesene E-Mails im Ordner. */
    ungelesen: number;
    /** Die Ordnerliste ist noch nicht ganz geladen. */
    hatMehr: boolean;
    onAlleGelesen: () => void;
    onAbgerufen: () => void;
}

/** Darüber ist die genaue Zahl egal, und die schmale Spalte hat keinen Platz dafür. */
const HOECHSTE_ZAHL = 999;
const zahlText = (anzahl: number) => anzahl > HOECHSTE_ZAHL ? `${HOECHSTE_ZAHL}+` : anzahl > 0 ? String(anzahl) : undefined;

/**
 * Kopf über der Mail-Liste, immer zwei Zeilen: oben Suche und „E-Mails abrufen“, darunter Lesefilter, (i) und „Mehr“.
 * Beim Suchen nimmt die Ortswahl den Platz der zweiten Zeile ein, gleich hoch, damit die Liste nicht springt.
 */
export function EmailListenKopf({ ordner, suche, ansicht, ungelesen, hatMehr, onAlleGelesen, onAbgerufen }: EmailListenKopfProps) {
    const kopf = useRef<HTMLDivElement>(null);
    const fokus = useFokusImKopf(kopf);
    const beimSuchen = fokus.drin || suche.begriff !== '' || suche.modus === 'alle';
    const { verdacht, leseFilter, setLeseFilter, sortierung, setSortierung } = ansicht;

    return (
        <>
            <div ref={kopf} data-testid="email-listen-kopf" className="space-y-1.5 border-b border-slate-200 px-3 py-2">
                <div className="flex items-center gap-2">
                    <EmailSuchfeld ordner={ordner} suche={suche} onBetreten={fokus.betreten} onVerlassen={fokus.verlassen} />
                    <EmailAbrufKnopf onAbgerufen={onAbgerufen} />
                </div>
                <div className="flex h-7 items-center gap-1">
                    {beimSuchen ? <EmailSuchOrt ordner={ordner} suche={suche} /> : (
                        <>
                            {hatLeseStatus(ordner) && !verdacht.aktiv ? (
                                <SegmentAuswahl kompakt beschriftung="Lesestatus" wert={leseFilter} onChange={wert => setLeseFilter(wert as ReadFilter)}
                                    className="min-w-0 flex-1" optionen={[
                                        { wert: 'all', text: 'Alle' },
                                        { wert: 'unread', text: 'Ungelesen', anzahl: zahlText(ungelesen), kuerzbar: true },
                                        { wert: 'read', text: 'Gelesen' },
                                    ]} />
                            ) : <h2 className="min-w-0 flex-1 truncate text-sm font-semibold text-slate-700">{ordnerName(ordner)}</h2>}
                            <EmailOrdnerInfo ordner={ordner} />
                            <EmailListenMenue sortierung={sortierung} onSortierung={setSortierung}
                                onAlleGelesen={ungelesen > 0 && ordner !== 'sent' ? onAlleGelesen : undefined}
                                onNurVerdacht={ordner === 'inbox' && !verdacht.aktiv
                                    ? () => { setLeseFilter('all'); verdacht.setzen(true); } : undefined} />
                        </>
                    )}
                </div>
            </div>
            {/* Beides wirkt nicht auf Suchtreffer. */}
            {!suche.aktiv && verdacht.aktiv && <VerdachtFilterLeiste onAus={() => verdacht.setzen(false)} />}
            {!suche.aktiv && sortierung === 'asc' && <AeltesteZuerstLeiste nurGeladene={hatMehr} onNeueste={() => setSortierung('desc')} />}
        </>
    );
}
