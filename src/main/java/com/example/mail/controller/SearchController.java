package com.example.mail.controller;

import com.example.mail.entity.MailboxType;
import com.example.mail.service.CurrentUserService;
import com.example.mail.service.MailService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class SearchController {

    private final MailService mailService;
    private final CurrentUserService currentUserService;

    public SearchController(MailService mailService, CurrentUserService currentUserService) {
        this.mailService = mailService;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/search")
    public String search(@RequestParam(value = "q", required = false) String query,
                         @RequestParam(value = "box", defaultValue = "INBOX") MailboxType box,
                         Model model) {
        model.addAttribute("query", query == null ? "" : query);
        model.addAttribute("box", box);
        model.addAttribute("results", mailService.search(currentUserService.requireCurrentUser(), box, query));
        return "search";
    }
}
