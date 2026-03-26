package com.example.mail.controller;

import com.example.mail.dto.ComposeForm;
import com.example.mail.entity.MailboxType;
import com.example.mail.entity.Message;
import com.example.mail.entity.MessageAttachment;
import com.example.mail.service.CurrentUserService;
import com.example.mail.service.GroupService;
import com.example.mail.service.MailService;
import com.example.mail.service.MailValidationException;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

@Controller
public class MailController {

    private final MailService mailService;
    private final CurrentUserService currentUserService;
    private final GroupService groupService;

    public MailController(MailService mailService, CurrentUserService currentUserService, GroupService groupService) {
        this.mailService = mailService;
        this.currentUserService = currentUserService;
        this.groupService = groupService;
    }

    @GetMapping("/")
    public String home() {
        return "redirect:/inbox";
    }

    @GetMapping("/inbox")
    public String inbox(Model model) {
        populateMailbox(model, MailboxType.INBOX, "收件箱");
        return "mailbox";
    }

    @GetMapping("/sent")
    public String sent(Model model) {
        populateMailbox(model, MailboxType.SENT, "发件箱");
        return "mailbox";
    }

    @GetMapping("/drafts")
    public String drafts(Model model) {
        populateMailbox(model, MailboxType.DRAFT, "草稿箱");
        return "mailbox";
    }

    @GetMapping("/compose")
    public String compose(@RequestParam(value = "draftId", required = false) Long draftId,
                          @RequestParam(value = "replyId", required = false) Long replyId,
                          Model model) {
        if (!model.containsAttribute("form")) {
            ComposeForm form = new ComposeForm();
            if (draftId != null) {
                form = mailService.buildDraftForm(currentUserService.requireCurrentUser(), draftId);
            } else if (replyId != null) {
                form = mailService.buildReplyForm(currentUserService.requireCurrentUser(), replyId);
            }
            model.addAttribute("form", form);
        }
        model.addAttribute("groups", groupService.list(currentUserService.requireCurrentUser()));
        return "compose";
    }

    @PostMapping("/drafts/save")
    public String saveDraft(@ModelAttribute ComposeForm form,
                            @RequestParam(name = "attachments", required = false) List<MultipartFile> attachments,
                            RedirectAttributes redirectAttributes) {
        try {
            Message draft = mailService.saveDraft(currentUserService.requireCurrentUser(), form, attachments);
            redirectAttributes.addFlashAttribute("success", "草稿已保存。");
            return "redirect:/compose?draftId=" + draft.getId();
        } catch (MailValidationException exception) {
            redirectAttributes.addFlashAttribute("error", exception.getMessage());
            redirectAttributes.addFlashAttribute("form", form);
            return "redirect:/compose";
        }
    }

    @PostMapping("/mail/send")
    public String send(@ModelAttribute ComposeForm form,
                       @RequestParam(name = "attachments", required = false) List<MultipartFile> attachments,
                       RedirectAttributes redirectAttributes) {
        try {
            mailService.send(currentUserService.requireCurrentUser(), form, attachments);
            redirectAttributes.addFlashAttribute("success", "邮件已发送。");
            return "redirect:/sent";
        } catch (MailValidationException exception) {
            redirectAttributes.addFlashAttribute("error", exception.getMessage());
            redirectAttributes.addFlashAttribute("form", form);
            return "redirect:/compose";
        }
    }

    @GetMapping("/mail/{id}")
    public String mailDetail(@PathVariable Long id, Model model) {
        model.addAttribute("message", mailService.viewMessage(currentUserService.requireCurrentUser(), id));
        return "message";
    }

    @PostMapping("/mail/{id}/reply")
    public String reply(@PathVariable Long id) {
        return "redirect:/compose?replyId=" + id;
    }

    @PostMapping("/mail/{id}/recall")
    public String recall(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            mailService.recall(currentUserService.requireCurrentUser(), id);
            redirectAttributes.addFlashAttribute("success", "邮件已撤回。");
        } catch (MailValidationException exception) {
            redirectAttributes.addFlashAttribute("error", exception.getMessage());
        }
        return "redirect:/mail/" + id;
    }

    @GetMapping("/attachments/{id}")
    public ResponseEntity<ByteArrayResource> downloadAttachment(@PathVariable Long id) {
        MessageAttachment attachment = mailService.requireAttachment(currentUserService.requireCurrentUser(), id);
        ByteArrayResource resource = new ByteArrayResource(mailService.loadAttachment(attachment));
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + attachment.getOriginalFilename() + "\"")
            .contentType(MediaType.parseMediaType(attachment.getMimeType()))
            .contentLength(attachment.getSize())
            .body(resource);
    }

    private void populateMailbox(Model model, MailboxType boxType, String title) {
        model.addAttribute("boxType", boxType);
        model.addAttribute("boxTitle", title);
        model.addAttribute("messages", mailService.listMailbox(currentUserService.requireCurrentUser(), boxType));
    }
}
