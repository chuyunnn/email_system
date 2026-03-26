package com.example.mail.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "contact_group_members")
public class ContactGroupMember {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "contact_group_id", nullable = false)
    private ContactGroup contactGroup;

    @Column(nullable = false, length = 255)
    private String email;

    public Long getId() {
        return id;
    }

    public ContactGroup getContactGroup() {
        return contactGroup;
    }

    public void setContactGroup(ContactGroup contactGroup) {
        this.contactGroup = contactGroup;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }
}
