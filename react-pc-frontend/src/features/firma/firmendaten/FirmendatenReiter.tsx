import type { FirmaThemen } from '../firmaThemen';
import type { useFirmenLogo } from '../useFirmenLogo';
import { LogoThema } from './LogoThema';
import { MahnverfahrenThema } from './MahnverfahrenThema';
import { AnschriftThema, BankThema, KontaktThema, SteuerThema } from './StammdatenThemen';
import type { FirmaEntwurfSteuerung } from './firmaEntwurfSteuerung';

interface Props {
    thema: FirmaThemen['firma'];
    entwurf: FirmaEntwurfSteuerung;
    logo: ReturnType<typeof useFirmenLogo>;
}

/** Reiter „Firmendaten“: zeigt das offene Thema. */
export function FirmendatenReiter({ thema, entwurf, logo }: Props) {
    switch (thema) {
        case 'anschrift': return <AnschriftThema entwurf={entwurf} />;
        case 'kontakt': return <KontaktThema entwurf={entwurf} />;
        case 'logo': return <LogoThema entwurf={entwurf} logo={logo} />;
        case 'steuer': return <SteuerThema entwurf={entwurf} />;
        case 'bank': return <BankThema entwurf={entwurf} />;
        case 'mahnverfahren': return <MahnverfahrenThema entwurf={entwurf} />;
    }
}
