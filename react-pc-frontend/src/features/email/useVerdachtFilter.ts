import { useCallback } from 'react';
import { useSearchParams } from 'react-router-dom';
import type { FolderType } from './emailCenterModel';
import { VERDACHT_PARAM, verdachtFilterAktiv } from './spamVerdacht';

/**
 * Filter „Vielleicht Spam“ im Posteingang. Er steht in der Adresse (`/emails/inbox?verdacht=true`), damit die Glocke
 * dorthin verlinken kann und Zurück im Browser funktioniert. Eine geöffnete Mail bleibt beim Umschalten in der Adresse.
 */
export function useVerdachtFilter(ordner: FolderType) {
    const [params, setParams] = useSearchParams();
    const aktiv = verdachtFilterAktiv(ordner, params);
    const setzen = useCallback((an: boolean) => {
        setParams(vorher => {
            const neu = new URLSearchParams(vorher);
            if (an) neu.set(VERDACHT_PARAM, 'true');
            else neu.delete(VERDACHT_PARAM);
            return neu;
        });
    }, [setParams]);
    return { aktiv, setzen };
}
