package com.jobcard.management.security;

import com.jobcard.management.enums.Role;
import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

@Component
public class JwtTokenProvider {

    private final SecretKey secretKey;
    private final long accessTokenExpiration;
    private final long refreshTokenExpiration;

    public JwtTokenProvider(
            @Value("${app.jwt.secret}") String jwtSecret,
            @Value("${app.jwt.access-token-expiration}") long accessTokenExpiration,
            @Value("${app.jwt.refresh-token-expiration}") long refreshTokenExpiration) {
        this.secretKey = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
        this.accessTokenExpiration = accessTokenExpiration;
        this.refreshTokenExpiration = refreshTokenExpiration;
    }

    public String generateAccessToken(UserPrincipal principal) {
        return accessToken(principal, false);
    }

    public String accessToken(UserPrincipal principal, boolean demo) {
        Date now = new Date();
        Date expiryDate = new Date(now.getTime() + accessTokenExpiration);

        return Jwts.builder()
                .subject(principal.getId())
                .claim("tokenType", "access")
                .claim("demo", demo)
                .claim("email", principal.getEmail())
                .claim("name", principal.getName())
                .claim("role", principal.getRole().name())
                .issuedAt(now)
                .expiration(expiryDate)
                .signWith(secretKey)
                .compact();
    }

    public String generateRefreshToken(UserPrincipal principal) {
        Date now = new Date();
        Date expiryDate = new Date(now.getTime() + refreshTokenExpiration);

        return Jwts.builder()
                .subject(principal.getId())
                .claim("tokenType", "refresh")
                .claim("role", principal.getRole().name())
                .issuedAt(now)
                .expiration(expiryDate)
                .signWith(secretKey)
                .compact();
    }

    private Claims parse(String token, String type) {
        Claims claims = Jwts.parser().verifyWith(secretKey).build().parseSignedClaims(token).getPayload();
        if (!type.equals(claims.get("tokenType", String.class))) throw new JwtException("Incorrect token type");
        return claims;
    }

    public UserPrincipal getUserPrincipalFromToken(String token) {
        Claims claims = parse(token, "access");
        UserPrincipal principal = UserPrincipal.builder().id(claims.getSubject()).email(claims.get("email", String.class))
                .name(claims.get("name", String.class)).role(Role.valueOf(claims.get("role", String.class))).build();
        principal.setDemo(Boolean.TRUE.equals(claims.get("demo", Boolean.class)));
        return principal;
    }

    public boolean validateToken(String token) {
        try { parse(token, "access"); return true; }
        catch (JwtException | IllegalArgumentException e) { return false; }
    }

    public boolean validateRefreshToken(String token) {
        try { parse(token, "refresh"); return true; }
        catch (JwtException | IllegalArgumentException e) { return false; }
    }

    public String getUserIdFromRefreshToken(String token) {
        return parse(token, "refresh").getSubject();
    }

    public Role getRoleFromRefreshToken(String token) {
        return Role.valueOf(parse(token, "refresh").get("role", String.class));
    }
}
