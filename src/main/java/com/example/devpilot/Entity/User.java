package com.example.devpilot.Entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.tool.schema.internal.ColumnDefinitions;
import org.springframework.data.annotation.CreatedDate;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "users")
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class User {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, unique = true, name = "github_id")
    private Long githubId;

    @Column(name = "github_username",  nullable = false, unique = true, length = 500)
    private String githubUserName;

    @Column(name = "display_name",  nullable = false, length = 500)
    private String displayName;

    @Column(nullable = false, unique = true, length = 500, name = "avatar_url")
    private String avatarUrl;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String accessToken;

    @Column(name = "token_scope", length = 500)
    private String tokenScope;

    @CreatedDate
    @Column(name = "created_at", length = 500, nullable = false,  updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    public void prePersist() {
        if(this.createdAt == null) {
            this.createdAt = LocalDateTime.now();
        }
    }

}
