package com.example.devpilot.services;

import com.example.devpilot.Entity.User;

import java.util.Map;
import java.util.UUID;

public interface UserService {

    public User requiredById(UUID id);
    public String decryptAccessToken(User user);
    public Long toLong(Object string);
    User upsertFromGithub(Map<String, Object> attributes, String accessToken, String scopes);
}
