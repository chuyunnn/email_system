package com.example.mail.service;

import com.example.mail.dto.GroupForm;
import com.example.mail.entity.ContactGroup;
import com.example.mail.entity.ContactGroupMember;
import com.example.mail.entity.UserAccount;
import com.example.mail.repository.ContactGroupRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

@Service
public class GroupService {

    private static final Pattern SPLIT_PATTERN = Pattern.compile("[,;\\s]+");

    private final ContactGroupRepository contactGroupRepository;

    public GroupService(ContactGroupRepository contactGroupRepository) {
        this.contactGroupRepository = contactGroupRepository;
    }

    public List<ContactGroup> list(UserAccount user) {
        return contactGroupRepository.findByOwnerUserOrderByNameAsc(user);
    }

    public List<String> resolveMembers(UserAccount user, List<Long> groupIds) {
        if (groupIds == null || groupIds.isEmpty()) {
            return List.of();
        }
        Set<String> emails = new LinkedHashSet<>();
        for (Long groupId : groupIds) {
            ContactGroup group = contactGroupRepository.findByIdAndOwnerUser(groupId, user)
                .orElseThrow(() -> new MailValidationException("联系人群组不存在。"));
            group.getMembers().forEach(member -> emails.add(member.getEmail()));
        }
        return List.copyOf(emails);
    }

    @Transactional
    public void create(UserAccount user, GroupForm form) {
        ContactGroup group = new ContactGroup();
        group.setOwnerUser(user);
        group.setName(form.getName().trim());
        parseEmails(form.getMembers()).forEach(email -> {
            ContactGroupMember member = new ContactGroupMember();
            member.setEmail(email);
            group.addMember(member);
        });
        contactGroupRepository.save(group);
    }

    private List<String> parseEmails(String raw) {
        Set<String> emails = new LinkedHashSet<>();
        Arrays.stream(SPLIT_PATTERN.split(raw.trim()))
            .map(String::trim)
            .filter(value -> !value.isBlank())
            .map(value -> value.toLowerCase(Locale.ROOT))
            .forEach(emails::add);
        if (emails.isEmpty()) {
            throw new MailValidationException("群组成员不能为空。");
        }
        return List.copyOf(emails);
    }
}
