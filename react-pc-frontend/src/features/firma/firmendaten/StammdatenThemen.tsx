import { Link } from 'react-router-dom';
import { BundeslandAuswahl } from '../../../components/firma/BundeslandAuswahl';
import { FirmaKarte } from './FirmaKarte';
import { FirmaTextFeld } from './FirmaTextFeld';
import { KleinunternehmerSchalter } from './KleinunternehmerSchalter';
import type { FirmaEntwurfSteuerung } from './firmaEntwurfSteuerung';

// Die kurzen Formular-Themen im Reiter „Firmendaten“: Anschrift, Kontakt, Steuer, Bank.

const RASTER = 'grid items-start gap-x-6 gap-y-5 md:grid-cols-2';

interface Props {
    entwurf: FirmaEntwurfSteuerung;
}

export function AnschriftThema({ entwurf }: Props) {
    const { firma, aendern } = entwurf;
    return (
        <FirmaKarte titel="Name und Anschrift" entwurf={entwurf}>
            <div className={RASTER}>
                <FirmaTextFeld label="Firmenname *" feld="firmenname" firma={firma} aendern={aendern} />
                <FirmaTextFeld label="Geschäftsführer / Inhaber" feld="geschaeftsfuehrer" firma={firma} aendern={aendern} />
                <FirmaTextFeld label="Straße" feld="strasse" firma={firma} aendern={aendern} />
                <div className="grid grid-cols-[7rem_minmax(0,1fr)] gap-3">
                    <FirmaTextFeld label="PLZ" feld="plz" firma={firma} aendern={aendern} />
                    <FirmaTextFeld label="Ort" feld="ort" firma={firma} aendern={aendern} />
                </div>
                <div className="md:col-span-2">
                    <BundeslandAuswahl value={firma.bundesland} plz={firma.plz} onChange={bundesland => aendern({ bundesland })} />
                </div>
            </div>
        </FirmaKarte>
    );
}

export function KontaktThema({ entwurf }: Props) {
    const { firma, aendern } = entwurf;
    return (
        <FirmaKarte titel="Kontakt" entwurf={entwurf}>
            <div className={RASTER}>
                <FirmaTextFeld label="Telefon" feld="telefon" firma={firma} aendern={aendern} />
                <FirmaTextFeld label="Fax" feld="fax" firma={firma} aendern={aendern} />
                <FirmaTextFeld label="E-Mail" feld="email" type="email" firma={firma} aendern={aendern}>
                    Deine Postfächer und Absender richtest du unter{' '}
                    <Link
                        to="/einstellungen#email"
                        className="rounded font-medium text-rose-700 underline-offset-2 hover:underline focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500"
                    >
                        Einstellungen → E-Mail
                    </Link>{' '}
                    ein.
                </FirmaTextFeld>
                <FirmaTextFeld label="Website" feld="website" firma={firma} aendern={aendern} />
                <FirmaTextFeld
                    label="Bewertungs-Link (Google)" feld="googleBewertungsLink" type="url" className="md:col-span-2"
                    firma={firma} aendern={aendern} placeholder="https://www.google.com/search?q=..."
                >
                    Der Platzhalter <code className="rounded bg-slate-100 px-1">{'{{REVIEW_LINK}}'}</code> wird in E-Mails zum Link „Jetzt Bewertung abgeben“.
                </FirmaTextFeld>
            </div>
        </FirmaKarte>
    );
}

export function SteuerThema({ entwurf }: Props) {
    const { firma, aendern } = entwurf;
    return (
        <FirmaKarte titel="Steuer" entwurf={entwurf}>
            <div className={RASTER}>
                <FirmaTextFeld label="Steuernummer" feld="steuernummer" firma={firma} aendern={aendern} />
                <FirmaTextFeld label="USt-IdNr." feld="ustIdNr" firma={firma} aendern={aendern} />
                <FirmaTextFeld label="Handelsregister" feld="handelsregister" firma={firma} aendern={aendern} placeholder="z. B. Amtsgericht Würzburg" />
                <FirmaTextFeld label="Handelsregister-Nr." feld="handelsregisterNummer" firma={firma} aendern={aendern} placeholder="z. B. HRB 12345" />
                <div className="border-t border-slate-100 pt-4 md:col-span-2">
                    <KleinunternehmerSchalter an={firma.kleinunternehmer === true} onChange={kleinunternehmer => aendern({ kleinunternehmer })} />
                </div>
            </div>
        </FirmaKarte>
    );
}

export function BankThema({ entwurf }: Props) {
    const { firma, aendern } = entwurf;
    return (
        <FirmaKarte titel="Bankverbindung" satz="Von diesem Konto gehen auch deine Sammelüberweisungen ab." entwurf={entwurf}>
            <div className={RASTER}>
                <FirmaTextFeld label="IBAN" feld="iban" className="md:col-span-2" firma={firma} aendern={aendern} />
                <FirmaTextFeld label="Bank" feld="bankName" firma={firma} aendern={aendern} />
                <FirmaTextFeld label="BIC" feld="bic" firma={firma} aendern={aendern} />
            </div>
        </FirmaKarte>
    );
}
