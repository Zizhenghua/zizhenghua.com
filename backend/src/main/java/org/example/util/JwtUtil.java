package org.example.util;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;

@Component
public class JwtUtil {

    @Value("${jwt.secret}")
    private String secret;

    @Value("${jwt.access-expiration:3600000}")
    private long accessExpiration;

    @Value("${jwt.refresh-expiration:2592000000}")
    private long refreshExpiration;

    private SecretKeySpec signingKey;

    @PostConstruct
    public void init() {
        if (secret == null || secret.length() < 32) {
            throw new IllegalStateException("jwt.secret 必须至少 32 个字符");
        }
        this.signingKey = new SecretKeySpec(
                secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    /**
     * 生成 Access Token
     * @param subject 手机号
     * @param tokenVersion 当前用户的 token 版本（改密码时 +1）
     */
    public String generateAccessToken(String subject, int tokenVersion) {
        Map<String, Object> claims = new HashMap<>();
        claims.put("tv", tokenVersion);
        return Jwts.builder()
                .setClaims(claims)
                .setSubject(subject)
                .setIssuedAt(new Date())
                .setExpiration(new Date(System.currentTimeMillis() + accessExpiration))
                .signWith(signingKey)
                .compact();
    }

    /**
     * 生成 Refresh Token
     */
    public String generateRefreshToken(String subject, int tokenVersion) {
        Map<String, Object> claims = new HashMap<>();
        claims.put("type", "refresh");
        claims.put("tv", tokenVersion);
        return Jwts.builder()
                .setClaims(claims)
                .setSubject(subject)
                .setIssuedAt(new Date())
                .setExpiration(new Date(System.currentTimeMillis() + refreshExpiration))
                .signWith(signingKey)
                .compact();
    }

    // ===== 兼容旧调用（无 tokenVersion，默认 0，仅用于测试）=====
    public String generateAccessToken(String subject) {
        return generateAccessToken(subject, 0);
    }

    public String generateRefreshToken(String subject) {
        return generateRefreshToken(subject, 0);
    }

    public String extractSubject(String token) {
        return extractAllClaims(token).getSubject();
    }

    public Date extractExpiration(String token) {
        return extractAllClaims(token).getExpiration();
    }

    public String extractType(String token) {
        return (String) extractAllClaims(token).get("type");
    }

    /**
     * 🆕 提取 token 版本号（用于 JWT 吊销）
     */
    public Integer extractTokenVersion(String token) {
        Object v = extractAllClaims(token).get("tv");
        if (v == null) return 0;
        return ((Number) v).intValue();
    }

    public Boolean isTokenExpired(String token) {
        return extractExpiration(token).before(new Date());
    }

    public Boolean validateToken(String token) {
        try {
            return !isTokenExpired(token);
        } catch (Exception e) {
            return false;
        }
    }

    public Boolean validateRefreshToken(String token) {
        try {
            return !isTokenExpired(token) && "refresh".equals(extractType(token));
        } catch (Exception e) {
            return false;
        }
    }

    private Claims extractAllClaims(String token) {
        return Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}