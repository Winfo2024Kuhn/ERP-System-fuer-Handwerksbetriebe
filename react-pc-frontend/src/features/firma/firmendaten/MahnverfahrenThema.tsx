import { useId } from 'react';
import { BellRing, CalendarClock, Info, Mail, MailWarning } from 'lucide-react';
import { DecimalInput } from '../../../components/ui/decimal-input';
import { HintergrundInfo } from '../../../components/ui/info-button';
import { Label } from '../../../components/ui/label';
import { Schalter } from '../../../components/ui/schalter';
import { FirmaKarte } from './FirmaKarte';
import { ZeitstrahlAbstand, ZeitstrahlStation } from './Zeitstrahl';
import type { FirmaEntwurfSteuerung } from './firmaEntwurfSteuerung';

/** Thema „Mahnverfahren“: An/Aus, Zeitstrahl mit den Abständen und das neue Zahlungsziel. */
export function MahnverfahrenThema({ entwurf }: { entwurf: FirmaEntwurfSteuerung }) {
    const { firma, aendern } = entwurf;
    const id = useId();
    return (
        <FirmaKarte
            titel="Mahnverfahren"
            info={(
                <HintergrundInfo
                    titel="Automatisches Mahnverfahren"
                    hintergrund="Das Programm verschickt Zahlungserinnerung sowie 1. und 2. Mahnung von selbst per E-Mail an den Kunden. Hat der Kunde keine E-Mail-Adresse, legt es den Brief unter Offene Posten zum Drucken an. Jeder Schritt geht erst raus, wenn seit dem vorherigen Schritt die eingestellten Tage vergangen sind, bei Briefen ab dem Druckdatum."
                    wirkung="Ausgeschaltet geht keine Mahnung von selbst raus und es wird kein Brief angelegt. Die Tage bleiben eingetragen."
                />
            )}
            satz="Erinnert deine Kunden an überfällige Rechnungen: per E-Mail oder, wenn keine Adresse da ist, per Brief zum Drucken."
            aktion={<Schalter an={firma.mahnverfahrenAktiv || false} onChange={mahnverfahrenAktiv => aendern({ mahnverfahrenAktiv })} beschriftung="Automatisch mahnen" />}
            entwurf={entwurf}
        >
            <div className="space-y-6">
                {/* Rechnung fällig -> Zahlungserinnerung -> 1. Mahnung -> 2. Mahnung */}
                <div className="flex flex-col xl:flex-row xl:items-start">
                    <ZeitstrahlStation icon={CalendarClock} label="Rechnung fällig" />
                    <ZeitstrahlAbstand value={firma.tageBisZahlungserinnerung} onChange={tageBisZahlungserinnerung => aendern({ tageBisZahlungserinnerung })} beschriftung="Tage nach Fälligkeit" />
                    <ZeitstrahlStation icon={BellRing} label="Zahlungserinnerung" />
                    <ZeitstrahlAbstand value={firma.tageBisErsteMahnung} onChange={tageBisErsteMahnung => aendern({ tageBisErsteMahnung })} beschriftung="Tage nach der Zahlungserinnerung" />
                    <ZeitstrahlStation icon={Mail} label="1. Mahnung" />
                    <ZeitstrahlAbstand value={firma.tageBisZweiteMahnung} onChange={tageBisZweiteMahnung => aendern({ tageBisZweiteMahnung })} beschriftung="Tage nach der 1. Mahnung" />
                    <ZeitstrahlStation icon={MailWarning} label="2. Mahnung" />
                </div>

                <div className="grid items-start gap-x-6 gap-y-5 xl:grid-cols-2">
                    <div>
                        <Label htmlFor={`${id}-ziel`}>Neues Zahlungsziel auf der Mahnung (Tage)</Label>
                        <DecimalInput
                            id={`${id}-ziel`}
                            aria-label="Neues Zahlungsziel auf der Mahnung (Tage)"
                            aria-describedby={`${id}-ziel-hinweis`}
                            required integer
                            min={1}
                            value={firma.mahnverfahrenNeuesZahlungszielTage}
                            onChange={mahnverfahrenNeuesZahlungszielTage => aendern({ mahnverfahrenNeuesZahlungszielTage })}
                            className="w-24"
                        />
                        <p id={`${id}-ziel-hinweis`} className="mt-1 text-xs text-slate-600">
                            So viele Tage hat der Kunde nach jeder Mahnung Zeit, den Betrag zu überweisen.
                        </p>
                    </div>
                    <div className="flex items-start gap-2 rounded-lg border border-slate-200 bg-slate-50 p-3">
                        <Info aria-hidden="true" className="mt-0.5 h-4 w-4 shrink-0 text-slate-500" />
                        <p className="text-sm text-slate-700">
                            Schon überfällige Rechnungen starten mit der Zahlungserinnerung. Danach gelten die eingestellten Abstände.
                            Automatisch gemahnt werden nur Rechnungen, die mit dem Programm geschrieben wurden.
                        </p>
                    </div>
                </div>
            </div>
        </FirmaKarte>
    );
}
