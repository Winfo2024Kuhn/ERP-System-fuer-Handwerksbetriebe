import type { ReactNode } from 'react';
import { ColorInput } from '../../../components/ui/color-input';
import { Label } from '../../../components/ui/label';
import { Select } from '../../../components/ui/select-custom';
import { cn } from '../../../lib/utils';
import { AufbauBereich } from './AufbauBereich';
import { BildFeld } from './BildFeld';
import type { AufbauBeispiel } from './signaturApi';
import {
    bildGenutzt, fehlendePlatzhalter, MAX_ZUSATZ, nutztEigenesHtml, SCHRIFTARTEN, type Schriftart, type SignaturDaten, type SozialeNetzwerke,
} from './signaturDaten';
import { Abschnitt } from '../gemeinsam/FormularTeile';
import { TextFeld } from './SignaturFelder';

const FARBEN = [
    { name: 'Weinrot', farbe: '#500010' }, { name: 'Rot', farbe: '#b91c1c' }, { name: 'Dunkelblau', farbe: '#1e3a8a' }, { name: 'Petrol', farbe: '#0f766e' },
    { name: 'Tannengrün', farbe: '#166534' }, { name: 'Ocker', farbe: '#b45309' }, { name: 'Anthrazit', farbe: '#334155' }, { name: 'Schwarz', farbe: '#111111' },
];

const NETZWERKE: { feld: keyof SozialeNetzwerke; label: string; platzhalter: string }[] = [
    { feld: 'facebook', label: 'Facebook', platzhalter: 'z. B. mustermann.metallbau' },
    { feld: 'instagram', label: 'Instagram', platzhalter: 'z. B. @mustermann_metallbau' },
    { feld: 'linkedin', label: 'LinkedIn', platzhalter: 'Link zum Profil' },
    { feld: 'whatsapp', label: 'WhatsApp', platzhalter: 'z. B. 0171 1234567' },
];

interface SignaturFormularProps {
    daten: SignaturDaten;
    /** Zählt hoch, wenn der Entwurf ganz ersetzt wurde; leert die Schritte mit der KI. */
    fassung: number;
    beispiele: AufbauBeispiel[] | null;
    aendere: (teil: Partial<SignaturDaten>) => void;
    /** Ohne Firmennamen lässt sich nicht speichern (Firmenstandard). */
    firmaPflicht?: boolean;
    /** Es wird gerade gespeichert. */
    gesperrt: boolean;
    /** Grund, solange eine Datei geladen wird oder die KI arbeitet: Dann darf niemand speichern oder ersetzen. */
    onBeschaeftigt: (grund: string | null) => void;
    /** Zusätzlicher Abschnitt vor den Firmenangaben, z. B. Absenderzeile oder Nummern der Mitarbeiter. */
    children?: ReactNode;
}

/** Gemeinsames Formular für Firmenstandard und automatische E-Mails. */
export function SignaturFormular({ daten, fassung, beispiele, aendere, firmaPflicht = false, gesperrt, onBeschaeftigt, children }: SignaturFormularProps) {
    const eigenes = nutztEigenesHtml(daten);
    const bildSatz = (bild: 'logo' | 'banner') =>
        (eigenes && !bildGenutzt(daten, bild) ? `Erscheint erst, wenn {{${bild.toUpperCase()}}} in deinem HTML steht.` : undefined);

    return (
        <fieldset disabled={gesperrt} className="min-w-0">
            <AufbauBereich daten={daten} fassung={fassung} beispiele={beispiele} aendere={aendere} gesperrt={gesperrt} onBeschaeftigt={onBeschaeftigt} />

            <Abschnitt titel="Farbe und Schrift" satz={eigenes ? `Die Schrift steht in deinem HTML.${daten.eigenesHtml.includes('{{FARBE}}') ? '' : ' Die Farbe wirkt erst, wenn {{FARBE}} darin vorkommt.'}` : undefined}>
                <div className="flex flex-wrap items-end gap-x-6 gap-y-4">
                    <div role="group" aria-label="Farbe" className="space-y-1">
                        <p className="text-sm font-medium text-slate-700">Farbe</p>
                        <div className="flex flex-wrap items-center gap-2">
                            {FARBEN.map(({ name, farbe }) => (
                                <button key={farbe} type="button" title={name} aria-label={name} aria-pressed={daten.akzentfarbe.toLowerCase() === farbe}
                                    onClick={() => aendere({ akzentfarbe: farbe })} style={{ backgroundColor: farbe }}
                                    className={cn('h-8 w-8 rounded-full border-2 border-white ring-1 ring-slate-300 focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500',
                                        daten.akzentfarbe.toLowerCase() === farbe && 'ring-2 ring-slate-900')} />
                            ))}
                            <ColorInput aria-label="Eigene Farbe" value={daten.akzentfarbe} onChange={(akzentfarbe) => aendere({ akzentfarbe })} className="w-32" />
                        </div>
                    </div>
                    {!eigenes && (
                        <div className="w-48 space-y-1">
                            <Label htmlFor="signatur-schrift">Schrift</Label>
                            <Select id="signatur-schrift" aria-label="Schrift" value={daten.schriftart} options={SCHRIFTARTEN.map((s) => ({ value: s, label: s }))}
                                onChange={(v) => aendere({ schriftart: v as Schriftart })} />
                        </div>
                    )}
                </div>
            </Abschnitt>

            <Abschnitt titel="Bilder">
                <div className="grid gap-3 xl:grid-cols-2">
                    {(eigenes || bildGenutzt(daten, 'logo')) && (
                        <BildFeld art="logo" label="Logo" hinweis={bildSatz('logo')} wert={daten.logoUrl} onChange={(logoUrl) => aendere({ logoUrl })} />
                    )}
                    {(eigenes || bildGenutzt(daten, 'banner')) && (
                        <div className="space-y-3">
                            <BildFeld art="banner" label="Banner" hinweis={bildSatz('banner')} wert={daten.bannerUrl} onChange={(bannerUrl) => aendere({ bannerUrl })} />
                            {!eigenes && <TextFeld label="Banner führt zu (Link)" typ="url" wert={daten.bannerLink} platzhalter="z. B. www.example.com/aktion" onChange={(bannerLink) => aendere({ bannerLink })} />}
                        </div>
                    )}
                </div>
            </Abschnitt>

            {children}

            <Abschnitt titel="Firmenangaben" satz={<Ungenutzt fehlt={fehlendePlatzhalter(daten, ['firma', 'telefon', 'fax', 'email', 'website', 'adresse'])} />}>
                <div className="grid gap-3 xl:grid-cols-2">
                    <TextFeld label="Firma" pflicht={firmaPflicht ? 'Trag den Firmennamen ein. Er steht in jeder Signatur.' : undefined} wert={daten.firma} platzhalter="z. B. Mustermann Metallbau GmbH" onChange={(firma) => aendere({ firma })} />
                    <TextFeld label="Adresse" wert={daten.adresse} platzhalter="z. B. Musterstraße 1, 12345 Musterstadt" onChange={(adresse) => aendere({ adresse })} />
                    <TextFeld label="Telefon der Firma" typ="tel" wert={daten.telefon} platzhalter="z. B. 0931 123456" onChange={(telefon) => aendere({ telefon })} />
                    <TextFeld label="Fax" typ="tel" wert={daten.fax} platzhalter="leer lassen, wenn keins" onChange={(fax) => aendere({ fax })} />
                    <TextFeld label="E-Mail der Firma" typ="email" wert={daten.email} platzhalter="z. B. info@example.com" onChange={(email) => aendere({ email })} />
                    <TextFeld label="Website" typ="url" wert={daten.website} platzhalter="z. B. www.example.com" onChange={(website) => aendere({ website })} />
                </div>
            </Abschnitt>

            <Abschnitt titel="Soziale Netzwerke" satz={eigenes ? 'Dafür gibt es keine Platzhalter. Setz die Links direkt in dein HTML.' : 'Leere Felder erscheinen nicht.'}>
                {!eigenes && (
                    <div className="grid gap-3 xl:grid-cols-2">
                        {NETZWERKE.map(({ feld, label, platzhalter }) => (
                            <TextFeld key={feld} label={label} wert={daten.social[feld]} platzhalter={platzhalter} onChange={(wert) => aendere({ social: { ...daten.social, [feld]: wert } })} />
                        ))}
                    </div>
                )}
            </Abschnitt>

            <Abschnitt titel="Slogan und Kleingedrucktes" satz={<Ungenutzt fehlt={fehlendePlatzhalter(daten, ['slogan', 'zusatz'])} />}>
                <div className="space-y-3">
                    <TextFeld label="Slogan" wert={daten.slogan} platzhalter="z. B. Ihr Partner für Metallbau seit 1980" onChange={(slogan) => aendere({ slogan })} />
                    <div className="space-y-1">
                        <Label htmlFor="signatur-zusatz">Kleingedrucktes</Label>
                        <textarea id="signatur-zusatz" rows={3} maxLength={MAX_ZUSATZ} value={daten.zusatz} onChange={(e) => aendere({ zusatz: e.target.value })}
                            placeholder={'z. B. Amtsgericht Musterstadt HRB 12345\nGeschäftsführer: Max Mustermann'}
                            className="w-full resize-y rounded border border-slate-200 px-3 py-2 text-sm text-slate-900 focus:outline-none focus:ring-2 focus:ring-rose-500" />
                    </div>
                </div>
            </Abschnitt>
        </fieldset>
    );
}

function Ungenutzt({ fehlt }: { fehlt: string[] }) {
    return fehlt.length > 0 ? <>Dein HTML nutzt {fehlt.join(', ')} nicht. Diese Angaben erscheinen deshalb nicht.</> : null;
}
