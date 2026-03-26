package com.example.mail.repository;

import com.example.mail.entity.ContactGroup;
import com.example.mail.entity.UserAccount;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ContactGroupRepository extends JpaRepository<ContactGroup, Long> {

    @EntityGraph(attributePaths = "members")
    List<ContactGroup> findByOwnerUserOrderByNameAsc(UserAccount ownerUser);

    @EntityGraph(attributePaths = "members")
    Optional<ContactGroup> findByIdAndOwnerUser(Long id, UserAccount ownerUser);
}
