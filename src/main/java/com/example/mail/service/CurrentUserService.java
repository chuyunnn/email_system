package com.example.mail.service;

import com.example.mail.entity.UserAccount;
import com.example.mail.repository.UserAccountRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

@Service
public class CurrentUserService {

    private final UserAccountRepository userAccountRepository;

    public CurrentUserService(UserAccountRepository userAccountRepository) {
        this.userAccountRepository = userAccountRepository;
    }

    public UserAccount requireCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || authentication.getName() == null) {
            throw new MailValidationException("未登录用户无法访问此资源。");
        }
        return userAccountRepository.findByEmail(authentication.getName())
            .orElseThrow(() -> new MailValidationException("当前用户不存在。"));
    }
}
