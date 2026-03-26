package com.example.mail.controller;

import com.example.mail.dto.GroupForm;
import com.example.mail.service.CurrentUserService;
import com.example.mail.service.GroupService;
import com.example.mail.service.MailValidationException;
import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class GroupController {

    private final GroupService groupService;
    private final CurrentUserService currentUserService;

    public GroupController(GroupService groupService, CurrentUserService currentUserService) {
        this.groupService = groupService;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/groups")
    public String groups(Model model) {
        if (!model.containsAttribute("form")) {
            model.addAttribute("form", new GroupForm());
        }
        model.addAttribute("groups", groupService.list(currentUserService.requireCurrentUser()));
        return "groups";
    }

    @PostMapping("/groups")
    public String createGroup(@Valid @ModelAttribute("form") GroupForm form,
                              BindingResult bindingResult,
                              RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            redirectAttributes.addFlashAttribute("org.springframework.validation.BindingResult.form", bindingResult);
            redirectAttributes.addFlashAttribute("form", form);
            redirectAttributes.addFlashAttribute("error", "群组信息不完整。");
            return "redirect:/groups";
        }
        try {
            groupService.create(currentUserService.requireCurrentUser(), form);
            redirectAttributes.addFlashAttribute("success", "群组已创建。");
        } catch (MailValidationException exception) {
            redirectAttributes.addFlashAttribute("error", exception.getMessage());
        }
        return "redirect:/groups";
    }
}
