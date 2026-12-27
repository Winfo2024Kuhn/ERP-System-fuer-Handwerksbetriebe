package org.example.kalkulationsprogramm.config;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Bewusste Ausnahme von {@link NurAdminAmPc} am Controller: Diesen einen Endpunkt brauchen auch
 * Nicht-Admins. Die übrigen Sperren (Anmeldung, Recht „Zeiterfassung“) gelten weiter. Neue Ausnahmen
 * auch in {@code NurAdminZeiterfassungAbdeckungTest} eintragen.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface AuchOhneAdminAmPc {

    /** Warum: Wer braucht den Endpunkt? */
    String value();
}
