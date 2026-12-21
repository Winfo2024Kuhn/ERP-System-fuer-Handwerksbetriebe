import { useCallback, useEffect, useState } from 'react';
import { useToast } from '../../components/ui/toast';
import { useConfirm } from '../../components/ui/confirm-dialog';
import { NUR_ADMINS_HINWEIS, type DokumentTypOption, type EmailTemplate, type PlaceholderDef } from './typen';

const BASIS = '/api/email-textvorlagen';
const META_FEHLER = 'Dokumenttypen und Platzhalter konnten nicht geladen werden. Prüfe die Verbindung und lade die Seite neu.';

/** Lädt, speichert und löscht die Mailtexte; hält Auswahl und offenes Formular. */
export function useEmailVorlagen() {
  const toast = useToast();
  const confirmDialog = useConfirm();
  const [templates, setTemplates] = useState<EmailTemplate[]>([]);
  const [selectedId, setSelectedId] = useState<number | string | null>(null);
  const [editing, setEditing] = useState<EmailTemplate | null>(null);
  const [dokumenttypOptions, setDokumenttypOptions] = useState<DokumentTypOption[]>([]);
  const [placeholders, setPlaceholders] = useState<PlaceholderDef[]>([]);

  const [ladeFehler, setLadeFehler] = useState(false);

  // Scheitert das Laden, bleibt die bisher angezeigte Liste stehen: Eine leere
  // Liste sähe aus wie „keine Mailtexte“ und verleitet zum doppelten Anlegen.
  const fetchTemplates = useCallback(async () => {
    try {
      const response = await fetch(BASIS);
      if (!response.ok) throw new Error(`HTTP ${response.status}`);
      const data = await response.json();
      const mapped: EmailTemplate[] = Array.isArray(data) ? data : [];
      setTemplates(mapped);
      setLadeFehler(false);
      setSelectedId((current) => {
        if (current && mapped.some((tpl) => String(tpl.id) === String(current))) return current;
        return mapped[0]?.id ?? null;
      });
    } catch {
      setLadeFehler(true);
      toast.error('Die Mailtexte konnten nicht geladen werden. Prüfe die Verbindung und lade neu.');
    }
  }, [toast]);

  const fetchMeta = useCallback(async () => {
    try {
      const [doktypRes, plRes] = await Promise.all([
        fetch(`${BASIS}/dokumenttypen`),
        fetch(`${BASIS}/placeholders`)
      ]);
      if (doktypRes.ok) {
        const data = await doktypRes.json();
        if (Array.isArray(data)) setDokumenttypOptions(data);
      }
      if (plRes.ok) {
        const data = await plRes.json();
        if (Array.isArray(data)) setPlaceholders(data);
      }
      if (!doktypRes.ok || !plRes.ok) toast.error(META_FEHLER);
    } catch {
      toast.error(META_FEHLER);
    }
  }, [toast]);

  useEffect(() => {
    // eslint-disable-next-line react-hooks/set-state-in-effect
    fetchTemplates();
    fetchMeta();
  }, [fetchTemplates, fetchMeta]);

  const saveTemplate = async (template: EmailTemplate) => {
    if (!template.name.trim()) {
      toast.warning('Bitte einen Anzeigenamen eingeben.');
      return;
    }
    if (!template.dokumentTyp) {
      toast.warning('Bitte einen Dokumenttyp wählen.');
      return;
    }
    if (!template.subjectTemplate.trim()) {
      toast.warning('Bitte einen Betreff angeben.');
      return;
    }

    const payload = {
      dokumentTyp: template.dokumentTyp,
      // Kategorie folgt im UI automatisch dem Dokumenttyp (siehe
      // VorlageFormular) — wir muessen sie mit-senden, damit das Backend
      // nicht auf seinen eigenen Fallback zurueckfaellt und der UI-Zustand
      // verbindlich persistiert wird.
      kategorie: template.kategorie,
      name: template.name.trim(),
      subjectTemplate: template.subjectTemplate,
      htmlBody: template.htmlBody,
      aktiv: template.aktiv !== false
    };

    const isUpdate = Boolean(template.id);
    const url = isUpdate ? `${BASIS}/${template.id}` : BASIS;
    const method = isUpdate ? 'PUT' : 'POST';

    try {
      const response = await fetch(url, {
        method,
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload)
      });
      if (!response.ok) {
        if (response.status === 403) {
          toast.error(NUR_ADMINS_HINWEIS);
        } else if (response.status === 409 || response.status === 500) {
          toast.error(
            'Speichern fehlgeschlagen. Möglicherweise existiert bereits eine Vorlage für diesen Dokumenttyp.'
          );
        } else {
          toast.error('Die Vorlage konnte nicht gespeichert werden.');
        }
        return;
      }
      const saved = await response.json().catch(() => null);
      setEditing(null);
      await fetchTemplates();
      if (saved?.id) setSelectedId(saved.id);
      toast.success('Vorlage gespeichert.');
    } catch {
      toast.error('Speichern fehlgeschlagen.');
    }
  };

  const deleteTemplate = async (template: EmailTemplate) => {
    if (!template.id) return;
    const bestaetigt = await confirmDialog({
      title: 'Mailtext löschen',
      message: `Mailtext „${template.name}“ wirklich löschen? Danach startet die E-Mail für diesen Dokumenttyp ohne vorbereiteten Text.`,
      variant: 'danger',
      confirmLabel: 'Löschen'
    });
    if (!bestaetigt) return;
    try {
      const response = await fetch(`${BASIS}/${encodeURIComponent(String(template.id))}`, { method: 'DELETE' });
      if (!response.ok) {
        toast.error(response.status === 403 ? NUR_ADMINS_HINWEIS : 'Die Vorlage konnte nicht gelöscht werden.');
        return;
      }
      // Erst lokal entfernen: scheitert das Nachladen, steht die gelöschte Vorlage sonst noch da.
      setTemplates((prev) => prev.filter((t) => String(t.id) !== String(template.id)));
      if (selectedId === template.id) setSelectedId(null);
      await fetchTemplates();
      toast.success('Vorlage gelöscht.');
    } catch {
      toast.error('Die Vorlage konnte nicht gelöscht werden.');
    }
  };

  return {
    templates,
    ladeFehler,
    neuLaden: fetchTemplates,
    selectedId,
    setSelectedId,
    editing,
    setEditing,
    dokumenttypOptions,
    placeholders,
    saveTemplate,
    deleteTemplate
  };
}
