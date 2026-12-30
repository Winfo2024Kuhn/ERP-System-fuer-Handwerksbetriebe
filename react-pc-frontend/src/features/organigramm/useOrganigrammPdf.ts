import { useCallback, useEffect, useRef, useState } from 'react';
import { useToast } from '../../components/ui/toast';
import { fehlerText } from '../../lib/apiFehler';
import { istPdfBlob } from '../../lib/pdfDrucken';
import { ladeOrganigrammPdf } from './organigrammApi';

const ERSATZ = 'Das PDF konnte nicht erstellt werden.';

/** Holt ein Organigramm-PDF und hält es für die Vorschau bereit; die Adresse wird beim Schließen freigegeben. */
export function useOrganigrammPdf() {
  const toast = useToast();
  const [laedt, setLaedt] = useState(false);
  const [vorschau, setVorschau] = useState<{ url: string; title: string } | null>(null);
  const adresse = useRef<string | null>(null);

  const gibFrei = useCallback(() => {
    if (adresse.current) URL.revokeObjectURL(adresse.current);
    adresse.current = null;
  }, []);
  useEffect(() => gibFrei, [gibFrei]);

  const zeige = async (quelle: Parameters<typeof ladeOrganigrammPdf>[0], titel: string) => {
    if (laedt) return;
    setLaedt(true);
    try {
      const blob = await ladeOrganigrammPdf(quelle);
      if (!await istPdfBlob(blob)) throw new Error(ERSATZ);
      gibFrei();
      adresse.current = URL.createObjectURL(blob);
      setVorschau({ url: adresse.current, title: titel });
    } catch (err) {
      toast.error(fehlerText(err, ERSATZ));
    } finally {
      setLaedt(false);
    }
  };

  return { laedt, vorschau, zeige, schliesse: () => { setVorschau(null); gibFrei(); } };
}
