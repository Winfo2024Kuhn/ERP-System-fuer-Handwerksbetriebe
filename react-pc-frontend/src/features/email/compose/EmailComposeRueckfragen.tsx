import { useId, useLayoutEffect, useRef, type MouseEvent, type ReactNode } from 'react';
import { flushSync } from 'react-dom';
import { AlertTriangle, Link2, Loader2, Mail, Pencil, Save, Send, X, type LucideIcon } from 'lucide-react';
import { Button } from '../../../components/ui/button';
import { Dialog, DialogContent, DialogHeader, DialogTitle } from '../../../components/ui/dialog';
import type { EmailZuordnung } from '../../../components/EmailZuordnungSearchModal';
import type { AdresseSpeichern, AdressZiel } from './useAdresseSpeichern';
import type { EmailVersand } from './useEmailVersand';

interface VersandWarnungProps {
    titel: string;
    children: ReactNode;
    /** Hauptweg (rosa) und der Weg, trotzdem zu senden. */
    haupt: { icon: LucideIcon; text: string; onClick: () => void };
    onTrotzdemSenden: () => void;
    onAbbrechen: () => void;
}

/** Fenster einer Rückfrage vor dem Senden: Hauptweg, „Trotzdem senden“ oder abbrechen (auch Escape, X, Klick daneben). */
function VersandWarnung({ titel, children, haupt: { icon: Icon, text, onClick }, onTrotzdemSenden, onAbbrechen }: VersandWarnungProps) {
    const titelId = useId();
    const hauptRef = useRef<HTMLButtonElement>(null);
    // Folgt eine zweite Frage im selben Fenster, gehört der Fokus wieder auf ihren Hauptknopf.
    useLayoutEffect(() => { hauptRef.current?.focus(); }, [titel]);
    // Der zweite Klick eines Doppelklicks darf die nächste Frage nicht ungelesen bestätigen.
    const trotzdemSenden = (event: MouseEvent) => { if (event.detail < 2) onTrotzdemSenden(); };
    return (
        <Dialog open onOpenChange={onAbbrechen} aussenklickSchliesst aria-labelledby={titelId} className="w-full max-w-md">
            <DialogContent>
                <DialogHeader className="flex-row items-center gap-3 space-y-0 pr-10">
                    <div className="flex h-10 w-10 flex-shrink-0 items-center justify-center rounded-full bg-amber-100">
                        <AlertTriangle aria-hidden="true" className="h-5 w-5 text-amber-600" />
                    </div>
                    <DialogTitle id={titelId} className="leading-snug text-slate-900">{titel}</DialogTitle>
                </DialogHeader>
                <div className="text-sm text-slate-600">{children}</div>
                <div className="flex flex-col gap-2">
                    <Button ref={hauptRef} onClick={onClick} className="w-full justify-start bg-rose-600 text-white hover:bg-rose-700" size="sm">
                        <Icon className="mr-2 h-4 w-4" />
                        {text}
                    </Button>
                    <Button variant="outline" onClick={trotzdemSenden} className="w-full justify-start border-slate-300 text-slate-700" size="sm">
                        <Send className="mr-2 h-4 w-4" />
                        Trotzdem senden
                    </Button>
                    <Button variant="ghost" onClick={onAbbrechen} className="w-full justify-start text-slate-500" size="sm">
                        <X className="mr-2 h-4 w-4" />
                        Abbrechen
                    </Button>
                </div>
            </DialogContent>
        </Dialog>
    );
}

interface VersandRueckfrageDialogProps {
    versand: EmailVersand;
    onZuordnungSuchen: () => void;
    /** Zurück ins Textfeld, möglichst direkt auf die erste Lücke. */
    onLueckeAusfuellen: () => void;
}

/** Rückfrage vor dem Senden, falls eine offen ist: Lücke im Text oder kein Vorgang verknüpft. */
export function VersandRueckfrageDialog({ versand, onZuordnungSuchen, onLueckeAusfuellen }: VersandRueckfrageDialogProps) {
    const { rueckfrage, rueckfrageSchliessen } = versand;
    if (!rueckfrage) return null;
    // Erst das Fenster abbauen: Es gibt den Fokus an „Senden“ zurück, danach setzt der Hauptweg ihn neu.
    const mitSchliessen = (weiter: () => void) => () => {
        flushSync(rueckfrageSchliessen);
        queueMicrotask(weiter);
    };
    if (rueckfrage.art === 'luecken') {
        return (
            <VersandWarnung
                titel="Da fehlt noch etwas"
                haupt={{ icon: Pencil, text: 'Lücke ausfüllen', onClick: mitSchliessen(onLueckeAusfuellen) }}
                onTrotzdemSenden={() => void versand.trotzLueckenSenden()}
                onAbbrechen={rueckfrageSchliessen}
            >
                <p>In deiner Nachricht steht noch:</p>
                <ul className="my-1 list-disc pl-5 font-medium text-slate-900">
                    {rueckfrage.luecken.map(luecke => <li key={luecke} className="break-words">{luecke}</li>)}
                </ul>
                <p>Der Empfänger würde das genau so lesen.</p>
            </VersandWarnung>
        );
    }
    return (
        <VersandWarnung
            titel="Kein Projekt und keine Anfrage verknüpft"
            haupt={{ icon: Link2, text: 'Projekt oder Anfrage auswählen', onClick: mitSchliessen(onZuordnungSuchen) }}
            onTrotzdemSenden={() => void versand.ohneZuordnungSenden()}
            onAbbrechen={rueckfrageSchliessen}
        >
            Diese E-Mail gehört bisher zu keinem Vorgang. Ohne Verknüpfung taucht sie später
            weder beim Projekt noch bei der Anfrage auf. Soll sie trotzdem raus?
        </VersandWarnung>
    );
}

interface AdresseSpeichernDialogProps {
    stand: AdresseSpeichern;
    kundeId?: number;
    zuordnung: EmailZuordnung | null;
}

function SpeichernKnopf({ stand, ziel, text, autoFocus }: { stand: AdresseSpeichern; ziel: AdressZiel; text: string; autoFocus?: boolean }) {
    return (
        <Button autoFocus={autoFocus} onClick={() => stand.speichern(ziel)} disabled={stand.speichert}
            className="w-full bg-rose-600 hover:bg-rose-700 text-white justify-start" size="sm">
            {stand.speichert ? <Loader2 className="w-4 h-4 animate-spin mr-2" /> : <Mail className="w-4 h-4 mr-2" />}
            {text}
        </Button>
    );
}

/**
 * Nach dem Senden an eine neue Adresse: beim Kunden, Projekt oder der Anfrage speichern?
 * Escape und X heißen „Nicht speichern“; solange gespeichert wird, bleibt das Fenster offen.
 */
export function AdresseSpeichernDialog({ stand, kundeId, zuordnung }: AdresseSpeichernDialogProps) {
    const titelId = useId();
    return (
        <Dialog open onOpenChange={() => { if (!stand.speichert) stand.ueberspringen(); }} aria-labelledby={titelId} className="w-full max-w-md">
            <DialogContent>
                <DialogHeader className="flex-row items-center gap-3 space-y-0 pr-10">
                    <div className="flex h-10 w-10 flex-shrink-0 items-center justify-center rounded-full bg-rose-100">
                        <Save aria-hidden="true" className="h-5 w-5 text-rose-600" />
                    </div>
                    <div className="min-w-0">
                        <DialogTitle id={titelId} className="leading-snug text-slate-900">E-Mail-Adresse speichern?</DialogTitle>
                        <p className="break-words text-sm text-slate-500">
                            <span className="font-medium text-slate-700">{stand.adresse}</span> ist noch nicht gespeichert.
                        </p>
                    </div>
                </DialogHeader>
                <p className="text-sm text-slate-600">Willst du diese E-Mail-Adresse für später speichern?</p>
                <div className="flex flex-col gap-2">
                    {kundeId && <SpeichernKnopf autoFocus stand={stand} ziel="kunde" text="Beim Kunden speichern" />}
                    {zuordnung?.typ === 'PROJEKT' && <SpeichernKnopf autoFocus={!kundeId} stand={stand} ziel="projekt" text="Als Projekt-E-Mail speichern" />}
                    {zuordnung?.typ === 'ANFRAGE' && <SpeichernKnopf autoFocus={!kundeId} stand={stand} ziel="anfrage" text="Als Anfrage-E-Mail speichern" />}
                    <Button variant="outline" onClick={stand.ueberspringen} disabled={stand.speichert}
                        className="w-full border-slate-300 text-slate-700 justify-start" size="sm">
                        <X className="w-4 h-4 mr-2" />
                        Nicht speichern
                    </Button>
                </div>
            </DialogContent>
        </Dialog>
    );
}
