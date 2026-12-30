import { useEffect, useState } from 'react';

export interface BlattLogo {
  url: string;
  breite: number;
  hoehe: number;
}

const LOGO_URL = '/api/firma/logo';

/** Lädt das Firmenlogo einmal, um seine Proportionen zu kennen; ohne Logo bleibt der Kopf ohne Bild. */
export function useBlattLogo(vorhanden: boolean): BlattLogo | null {
  const [logo, setLogo] = useState<BlattLogo | null>(null);
  useEffect(() => {
    if (!vorhanden) return;
    const bild = new Image();
    bild.onload = () => {
      if (bild.naturalWidth && bild.naturalHeight) setLogo({ url: LOGO_URL, breite: bild.naturalWidth, hoehe: bild.naturalHeight });
    };
    bild.src = LOGO_URL;
    return () => { bild.onload = null; };
  }, [vorhanden]);
  return vorhanden ? logo : null;
}
