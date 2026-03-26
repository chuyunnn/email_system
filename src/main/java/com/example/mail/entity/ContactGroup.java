package com.example.mail.entity;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "contact_groups")
public class ContactGroup {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_user_id", nullable = false)
    private UserAccount ownerUser;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    @OneToMany(mappedBy = "contactGroup", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ContactGroupMember> members = new ArrayList<>();

    public Long getId() {
        return id;
    }

    public UserAccount getOwnerUser() {
        return ownerUser;
    }

    public void setOwnerUser(UserAccount ownerUser) {
        this.ownerUser = ownerUser;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public List<ContactGroupMember> getMembers() {
        return members;
    }

    public void addMember(ContactGroupMember member) {
        member.setContactGroup(this);
        this.members.add(member);
    }
}
