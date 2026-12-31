import { Navigate, useSearchParams } from 'react-router-dom';

/** Alte Adresse „Belege & Kasse“ (Lesezeichen, alte Links). „Belege“ schickt Bar-Belege selbst weiter in die Kasse. */
export function BelegeKasseWeiterleitung() {
    const [params] = useSearchParams();
    const id = params.get('belegId') ?? '';
    return <Navigate to={/^\d+$/.test(id) ? `/belege?belegId=${id}` : '/belege'} replace />;
}
