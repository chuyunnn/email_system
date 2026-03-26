package com.example.mail.controller;

import com.example.mail.config.MailProperties;
import com.example.mail.config.UiProperties;
import com.example.mail.service.CurrentUserService;
import com.example.mail.service.MailValidationException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@ControllerAdvice
public class GlobalModelAdvice {

    private final UiProperties uiProperties;
    private final MailProperties mailProperties;

    public GlobalModelAdvice(UiProperties uiProperties, MailProperties mailProperties) {
        this.uiProperties = uiProperties;
        this.mailProperties = mailProperties;
    }

    @ModelAttribute
    public void populateGlobal(Model model, Authentication authentication) {
        model.addAttribute("appTitle", uiProperties.getTitle());
        model.addAttribute("mailDomain", mailProperties.getDomain());
        model.addAttribute("peerDomain", mailProperties.getPeerDomain());
        boolean authenticated = authentication != null && authentication.isAuthenticated()
            && !(authentication instanceof AnonymousAuthenticationToken);
        model.addAttribute("loggedIn", authenticated);
        if (authenticated) {
            model.addAttribute("currentUserEmail", authentication.getName());
        }
    }
}
