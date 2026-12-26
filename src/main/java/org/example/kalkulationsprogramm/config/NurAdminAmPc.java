package org.example.kalkulationsprogramm.config;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Diesen Endpunkt dürfen am PC nur Admins aufrufen, geprüft im {@link NurAdminAmPcInterceptor}. Die Handy-App
 * ({@link MobilePrincipal}) ist nicht gemeint: Was sie darf, regelt {@link MobileApiPolicy}.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface NurAdminAmPc {

    /** Meldung für alle anderen (403). */
    String value();
}
