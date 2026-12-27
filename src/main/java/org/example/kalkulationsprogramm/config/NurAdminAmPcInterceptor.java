package org.example.kalkulationsprogramm.config;

import org.example.kalkulationsprogramm.service.PostfachSichtbarkeitService;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.HandlerInterceptor;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** Die eine Prüfstelle zu {@link NurAdminAmPc}. Nicht angemeldete Anfragen behandelt Spring Security vorher. */
@Component
public class NurAdminAmPcInterceptor implements HandlerInterceptor {

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        NurAdminAmPc regel = handler instanceof HandlerMethod methode ? regelFuer(methode) : null;
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (regel == null || authentication == null || authentication.getPrincipal() instanceof MobilePrincipal
                || PostfachSichtbarkeitService.istAdmin(authentication)) {
            return true;
        }
        throw new ResponseStatusException(HttpStatus.FORBIDDEN, regel.value());
    }

    private static NurAdminAmPc regelFuer(HandlerMethod methode) {
        if (methode.hasMethodAnnotation(AuchOhneAdminAmPc.class)) {
            return null;
        }
        NurAdminAmPc anMethode = methode.getMethodAnnotation(NurAdminAmPc.class);
        return anMethode != null ? anMethode : AnnotatedElementUtils.findMergedAnnotation(methode.getBeanType(), NurAdminAmPc.class);
    }
}
