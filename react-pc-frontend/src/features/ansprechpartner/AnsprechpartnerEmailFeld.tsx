import { useState } from 'react';
import { Input } from '../../components/ui/input';
import { Select } from '../../components/ui/select-custom';
import { cn } from '../../lib/utils';
import { adresseAus, praefixAus, praefixEingabe, praefixFuerDomain, startWahl, type EmailWahl } from './ansprechpartnerEmail';

interface Props {
    /** id des Eingabefelds, auf die das Label zeigt. */
    id: string;
    /** Volle Adresse, wie sie gespeichert wird. */
    email: string;
    /** Bekannte Endungen der Firma, Haupt-Endung zuerst; leer = nur freies Feld. */
    domains: readonly string[];
    /** Hinweis unter dem freien Feld, solange es keine Endung gibt. */
    hinweis: string | null;
    maxLaenge: number;
    fehler: string | null;
    onAendern: (email: string) => void;
    onVerlassen: () => void;
}

const LINK_KNOPF = 'block rounded text-sm text-rose-700 hover:underline focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500';

/**
 * E-Mail-Feld im Ansprechpartner-Dialog. Mit Endung tippt man nur den Teil vor dem @:
 * Bei einer Endung steht „@musterstahl.example“ fest rechts im Feld, bei mehreren wählt
 * man sie rechts aus. „Andere Adresse eingeben“ schaltet auf ein freies Feld, etwa für
 * eine private Adresse oder eine neue Endung.
 */
export function AnsprechpartnerEmailFeld({ id, email, domains, hinweis, maxLaenge, fehler, onAendern, onVerlassen }: Props) {
    const [wahl, setWahl] = useState<EmailWahl>(() => startWahl(email, domains));
    // Nach einem Wechsel bekommt das neue Feld den Fokus, beim ersten Öffnen nicht.
    const [gewechselt, setGewechselt] = useState(false);
    const fehlerId = `${id}-fehler`;
    const endungId = `${id}-endung`;
    const { domain } = wahl;

    const wechsle = (neu: EmailWahl) => {
        setWahl(neu);
        setGewechselt(true);
    };

    const fehlerText = fehler && <p id={fehlerId} className="text-sm text-red-600">{fehler}</p>;

    if (wahl.modus === 'praefix' && domain) {
        const endung = `@${domain}`;
        const mehrere = domains.length > 1;
        const praefix = praefixAus(email, domain) ?? '';
        const eingabe = (
            <input
                key="praefix"
                id={id}
                type="text"
                inputMode="email"
                autoComplete="off"
                autoFocus={gewechselt}
                value={praefix}
                maxLength={Math.max(1, maxLaenge - endung.length)}
                placeholder="max.mustermann"
                onChange={e => {
                    const ergebnis = praefixEingabe(e.target.value, domain, domains);
                    if (ergebnis.modus === 'frei') {
                        onAendern(ergebnis.email);
                        wechsle({ modus: 'frei', domain });
                        return;
                    }
                    if (ergebnis.domain !== domain) setWahl({ modus: 'praefix', domain: ergebnis.domain });
                    onAendern(adresseAus(ergebnis.praefix, ergebnis.domain));
                }}
                onBlur={onVerlassen}
                aria-invalid={fehler ? true : undefined}
                aria-describedby={mehrere ? (fehler ? fehlerId : undefined) : fehler ? `${endungId} ${fehlerId}` : endungId}
                className={cn(
                    'min-w-0 flex-1 bg-transparent px-3 py-2 text-sm text-slate-900 focus:outline-none',
                    mehrere ? 'h-10 rounded-l border border-r-0 border-slate-200 focus:ring-2 focus:ring-rose-500' : 'rounded-l',
                    mehrere && fehler && 'border-red-500 focus:ring-red-500',
                )}
            />
        );
        return (
            <>
                {mehrere ? (
                    <div className="flex w-full min-w-0 items-stretch">
                        {eingabe}
                        <Select
                            aria-label="E-Mail-Endung"
                            value={domain}
                            options={domains.map(d => ({ value: d, label: `@${d}` }))}
                            onChange={neu => {
                                setWahl({ modus: 'praefix', domain: neu });
                                onAendern(adresseAus(praefix, neu));
                            }}
                            className="w-auto max-w-[60%] shrink-0"
                            buttonClassName="rounded-l-none bg-slate-50 text-slate-700"
                        />
                    </div>
                ) : (
                    <div
                        className={cn(
                            'flex w-full min-w-0 items-stretch rounded border border-slate-200 bg-white focus-within:ring-2 focus-within:ring-rose-500',
                            fehler && 'border-red-500 focus-within:ring-red-500',
                        )}
                    >
                        {eingabe}
                        <span
                            id={endungId}
                            title={endung}
                            className="flex max-w-[60%] items-center truncate rounded-r border-l border-slate-200 bg-slate-50 px-3 text-sm text-slate-600 select-none"
                        >
                            {endung}
                        </span>
                    </div>
                )}
                {fehlerText}
                <button type="button" className={LINK_KNOPF} onClick={() => wechsle({ modus: 'frei', domain })}>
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
                        wechsle({ modus: 'praefix', domain });
                    }}
                >
                    {domains.length > 1 ? 'Bekannte Endung verwenden' : `Adresse von ${domain} verwenden`}
                </button>
            ) : hinweis && (
                <p className="text-xs text-slate-500">{hinweis}</p>
            )}
        </>
    );
}
