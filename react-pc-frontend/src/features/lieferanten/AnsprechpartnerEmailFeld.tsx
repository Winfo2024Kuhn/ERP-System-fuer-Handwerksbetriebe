import { useState } from 'react';
import { Input } from '../../components/ui/input';
import { cn } from '../../lib/utils';
import { adresseAus, praefixAus, praefixEingabe, praefixFuerDomain, startModus, type EmailModus } from './ansprechpartnerEmail';

interface Props {
    /** id des Eingabefelds, auf die das Label zeigt. */
    id: string;
    /** Volle Adresse, wie sie gespeichert wird. */
    email: string;
    /** Endung aus der Haupt-E-Mail des Lieferanten; leer = nur freies Feld. */
    domain: string;
    maxLaenge: number;
    fehler: string | null;
    onAendern: (email: string) => void;
    onVerlassen: () => void;
}

const LINK_KNOPF = 'block rounded text-sm text-rose-700 hover:underline focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500';

/**
 * E-Mail-Feld im Ansprechpartner-Dialog. Mit Endung tippt man nur den Teil vor dem @,
 * „@musterstahl.example“ steht fest rechts im Feld. „Andere Adresse eingeben“ schaltet
 * auf ein freies Feld, etwa für eine private Adresse.
 */
export function AnsprechpartnerEmailFeld({ id, email, domain, maxLaenge, fehler, onAendern, onVerlassen }: Props) {
    const [modus, setModus] = useState<EmailModus>(() => startModus(email, domain));
    // Nach einem Wechsel bekommt das neue Feld den Fokus, beim ersten Öffnen nicht.
    const [gewechselt, setGewechselt] = useState(false);
    const fehlerId = `${id}-fehler`;
    const endungId = `${id}-endung`;

    const wechsle = (neu: EmailModus) => {
        setModus(neu);
        setGewechselt(true);
    };

    const fehlerText = fehler && <p id={fehlerId} className="text-sm text-red-600">{fehler}</p>;

    if (modus === 'praefix' && domain) {
        const endung = `@${domain}`;
        return (
            <>
                <div
                    className={cn(
                        'flex w-full min-w-0 items-stretch rounded border border-slate-200 bg-white focus-within:ring-2 focus-within:ring-rose-500',
                        fehler && 'border-red-500 focus-within:ring-red-500',
                    )}
                >
                    <input
                        key="praefix"
                        id={id}
                        type="text"
                        inputMode="email"
                        autoComplete="off"
                        autoFocus={gewechselt}
                        value={praefixAus(email, domain) ?? ''}
                        maxLength={Math.max(1, maxLaenge - endung.length)}
                        placeholder="max.mustermann"
                        onChange={e => {
                            const ergebnis = praefixEingabe(e.target.value, domain);
                            if (ergebnis.modus === 'frei') {
                                onAendern(ergebnis.email);
                                wechsle('frei');
                            } else {
                                onAendern(adresseAus(ergebnis.praefix, domain));
                            }
                        }}
                        onBlur={onVerlassen}
                        aria-invalid={fehler ? true : undefined}
                        aria-describedby={fehler ? `${endungId} ${fehlerId}` : endungId}
                        className="min-w-0 flex-1 rounded-l bg-transparent px-3 py-2 text-sm text-slate-900 focus:outline-none"
                    />
                    <span
                        id={endungId}
                        title={endung}
                        className="flex max-w-[60%] items-center truncate rounded-r border-l border-slate-200 bg-slate-50 px-3 text-sm text-slate-600 select-none"
                    >
                        {endung}
                    </span>
                </div>
                {fehlerText}
                <button type="button" className={LINK_KNOPF} onClick={() => wechsle('frei')}>
                    Andere Adresse eingeben
                </button>
            </>
        );
    }

    return (
        <>
            <Input
                key="frei"
                id={id}
                type="email"
                autoFocus={gewechselt}
                value={email}
                maxLength={maxLaenge}
                placeholder="name@firma.de"
                onChange={e => onAendern(e.target.value)}
                onBlur={onVerlassen}
                aria-invalid={fehler ? true : undefined}
                aria-describedby={fehler ? fehlerId : undefined}
                className={cn(fehler && 'border-red-500 focus:ring-red-500')}
            />
            {fehlerText}
            {domain ? (
                <button
                    type="button"
                    className={LINK_KNOPF}
                    onClick={() => {
                        onAendern(adresseAus(praefixFuerDomain(email), domain));
                        wechsle('praefix');
                    }}
                >
                    Adresse von {domain} verwenden
                </button>
            ) : (
                <p className="text-xs text-slate-500">Trag beim Lieferanten eine Haupt-E-Mail ein, dann reicht hier der Teil vor dem @.</p>
            )}
        </>
    );
}
