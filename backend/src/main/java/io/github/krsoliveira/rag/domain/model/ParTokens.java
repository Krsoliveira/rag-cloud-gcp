package io.github.krsoliveira.rag.domain.model;

public record ParTokens(String accessToken, String refreshToken, long expiresInSeconds) {}
