package com.example.mail.service;

import com.example.mail.config.MailProperties;
import com.example.mail.dto.RegisterForm;
import com.example.mail.entity.UserAccount;
import com.example.mail.repository.UserAccountRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

    private final UserAccountRepository userAccountRepository;
    private final PasswordEncoder passwordEncoder;
    private final MailProperties mailProperties;

    public UserService(UserAccountRepository userAccountRepository,
                       PasswordEncoder passwordEncoder,
                       MailProperties mailProperties) {
        this.userAccountRepository = userAccountRepository;
        this.passwordEncoder = passwordEncoder;
        this.mailProperties = mailProperties;
    }

    @Transactional
    public UserAccount register(RegisterForm form) {
        if (!form.getPassword().equals(form.getConfirmPassword())) {
            throw new MailValidationException("两次输入的密码不一致。");
        }
        if (userAccountRepository.existsByUsername(form.getUsername())) {
            throw new MailValidationException("用户名已存在。");
        }
        UserAccount user = new UserAccount();
        user.setUsername(form.getUsername().trim());
        user.setEmail(form.getUsername().trim() + "@" + mailProperties.getDomain());
        user.setPasswordHash(passwordEncoder.encode(form.getPassword()));
        return userAccountRepository.save(user);
    }
}
