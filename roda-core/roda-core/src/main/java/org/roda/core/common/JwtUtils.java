/**
 * The contents of this file are subject to the license and copyright
 * detailed in the LICENSE file at the root of the source
 * tree and available online at
 *
 * https://github.com/keeps/roda
 */
package org.roda.core.common;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;

import javax.crypto.SecretKey;

import org.roda.core.RodaCoreFactory;
import org.roda.core.data.exceptions.AuthenticationDeniedException;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

/**
 * @author Gabriel Barros <gbarros@keep.pt>
 */
public class JwtUtils {
  public static final String CLAIM_TYPE = "type";
  public static final String CLAIM_ACCESS_KEY_ID = "access_key_id";
  public static final String TYPE_ACCESS_KEY = "access_key";
  public static final String TYPE_ACCESS_TOKEN = "access_token";

  private JwtUtils() {
    // empty constructor
  }

  public static String generateToken(String subject, Date expirationDate) {
    return generateToken(subject, expirationDate, new HashMap<>());
  }

  public static String generateAccessKeyToken(String subject, Date expirationDate, String accessKeyId) {
    return generateToken(subject, expirationDate, typedClaims(null, TYPE_ACCESS_KEY, accessKeyId));
  }

  public static String generateAccessToken(String subject, Date expirationDate, String accessKeyId,
    Map<String, Object> claims) {
    return generateToken(subject, expirationDate, typedClaims(claims, TYPE_ACCESS_TOKEN, accessKeyId));
  }

  private static Map<String, Object> typedClaims(Map<String, Object> claims, String type, String accessKeyId) {
    Map<String, Object> typed = claims != null ? new HashMap<>(claims) : new HashMap<>();
    typed.put(CLAIM_TYPE, type);
    typed.put(CLAIM_ACCESS_KEY_ID, accessKeyId);
    return typed;
  }

  public static String generateToken(String subject, Date expirationDate, Map<String, Object> claims) {
    SecretKey secretKey = Keys.hmacShaKeyFor(RodaCoreFactory.getApiSecretKey().getBytes(StandardCharsets.UTF_8));
    return Jwts.builder().signWith(secretKey, Jwts.SIG.HS256).issuedAt(new Date(System.currentTimeMillis()))
      .subject(subject).expiration(expirationDate).claims(claims).compact();
  }

  public static String regenerateToken(String token) throws AuthenticationDeniedException {
    Claims claims = getClaimsFromToken(token);
    String subject = getSubjectFromToken(token);
    Date expiredDate = getExpiredDateFromToken(token);

    return generateToken(subject, expiredDate, claims);
  }

  public static Claims getClaimsFromToken(String token) throws AuthenticationDeniedException {
    try {
      SecretKey secretKey = Keys.hmacShaKeyFor(RodaCoreFactory.getApiSecretKey().getBytes(StandardCharsets.UTF_8));
      return Jwts.parser().verifyWith(secretKey).build().parseSignedClaims(token).getPayload();
    } catch (Exception e) {
      throw new AuthenticationDeniedException("invalid token");
    }
  }

  public static String getSubjectFromToken(String token) throws AuthenticationDeniedException {
    Claims claims = getClaimsFromToken(token);
    return claims.getSubject();
  }

  private static Date getExpiredDateFromToken(String token) throws AuthenticationDeniedException {
    Claims claims = getClaimsFromToken(token);
    return claims.getExpiration();
  }

  public static boolean isTokenExpired(String token) throws AuthenticationDeniedException {
    Date expiredDate = getExpiredDateFromToken(token);
    return expiredDate.before(new Date());
  }

  public static boolean validateToken(String token) {
    try {
      getSubjectFromToken(token);
      return true;
    } catch (AuthenticationDeniedException e) {
      return false;
    }
  }

}
