import { useCallback, useEffect, useState } from 'react';
import { useToast } from '../../components/ui/toast';
import { useConfirm } from '../../components/ui/confirm-dialog';
import { NUR_ADMINS_HINWEIS, type DokumentTypOption, type EmailTemplate, type PlaceholderDef } from './typen';

const BASIS = '/api/email-textvorlagen';

/** Lädt, speichert und löscht die Mailtexte; hält Auswahl und offenes Formular. */
export function useEmailVorlagen() {
  const toast = useToast();
  const confirmDialog = useConfirm();
  const [templates, setTemplates] = useState<EmailTemplate[]>([]);
  const [selectedId, setSelectedId] = useState<number | string | null>(null);
  const [editing, setEditing] = useState<EmailTemplate | null>(null);
  const [dokumenttypOptions, setDokumenttypOptions] = useState<DokumentTypOption[]>([]);
  const [placeholders, setPlaceholders] = useState<PlaceholderDef[]>([]);

  const fetchTemplates = useCallback(async () => {
    try {
      const response = await fetch(BASIS);
      const data = response.ok ? await response.json() : [];
      const mapped: EmailTemplate[] = Array.isArray(data) ? data : [];
      setTemplates(mapped);
      setSelectedId((current) => {
        if (current && mapped.some((tpl) => String(tpl.id) === String(current))) return current;
        return mapped[0]?.id ?? null;
      });
    } catch (error) {
      console.warn('E-Mail-Vorlagen konnten nicht geladen werden', error);
    }
  }, []);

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
    } catch (error) {
      console.warn('Metadaten konnten nicht geladen werden', error);
    }
  }, []);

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
    } catch (error) {
      console.warn('Speichern fehlgeschlagen', error);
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
      if (selectedId === template.id) setSelectedId(null);
      await fetchTemplates();
      toast.success('Vorlage gelöscht.');
    } catch {
      toast.error('Die Vorlage konnte nicht gelöscht werden.');
    }
  };

  return {
    templates,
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
