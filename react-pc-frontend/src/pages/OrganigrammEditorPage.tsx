import { Network } from 'lucide-react';
import { useAuth } from '../auth/AuthContext';
import { LinkKnopf } from '../components/ui/button';
import { LadenOderFehler } from '../components/ui/laden-oder-fehler';
import { useToast } from '../components/ui/toast';
import { firmaPfad } from '../features/firma/firmaThemen';
import { OrganigrammAnsicht } from '../features/organigramm/OrganigrammAnsicht';
import { ladeMitBausteinen, ladeOrganigramm } from '../features/organigramm/organigrammApi';
import { OrganigrammEditor } from '../features/organigramm/OrganigrammEditor';
import { useGeladeneDaten } from '../hooks/useGeladeneDaten';

/** Eigener Tab für das Organigramm: Admins bearbeiten, alle anderen sehen es an und drucken es. */
export default function OrganigrammEditorPage() {
  const { isAdmin } = useAuth();
  const toast = useToast();
  const zurueck = isAdmin ? firmaPfad('organigramm', 'uebersicht') : '/mitarbeiter';
  const { daten, fehler, neuLaden } = useGeladeneDaten(isAdmin ? 'admin' : 'ansicht', async (signal) => (
    isAdmin ? ladeMitBausteinen(signal) : { organigramm: await ladeOrganigramm(signal), bausteine: null }
  ), toast.error);

  if (!daten) {
    return <div className="mx-auto max-w-3xl p-8"><LadenOderFehler text="Organigramm wird geladen …" fehler={fehler} onErneut={neuLaden} /></div>;
  }
  const { organigramm, bausteine } = daten;
  if (bausteine) return <OrganigrammEditor organigramm={organigramm} bausteine={bausteine} zurueck={zurueck} />;
  if (organigramm.inhalt) return <OrganigrammAnsicht inhalt={organigramm.inhalt} firma={organigramm.firma} zurueck={zurueck} />;
  return (
    <div className="grid h-dvh place-items-center bg-slate-50 p-8 text-center">
      <div>
        <Network className="mx-auto h-10 w-10 text-slate-300" aria-hidden="true" />
        <h1 className="mt-4 text-lg font-semibold text-slate-900">Noch kein Organigramm</h1>
        <p className="mt-1 text-sm text-slate-600">Ein Admin kann es unter Firma anlegen.</p>
        <LinkKnopf to={zurueck} variant="secondary" className="mt-6">Zurück zu den Mitarbeitern</LinkKnopf>
      </div>
    </div>
  );
}
