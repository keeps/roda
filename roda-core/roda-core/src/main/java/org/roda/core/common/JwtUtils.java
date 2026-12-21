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
import java.util.UUID;

import javax.crypto.SecretKey;

import org.apache.commons.lang3.StringUtils;
import org.roda.core.RodaCoreFactory;
import org.roda.core.data.common.RodaConstants;
import org.roda.core.data.exceptions.AuthenticationDeniedException;
import org.roda.core.data.exceptions.GenericException;
import org.roda.core.data.v2.accessKey.AccessKey;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

/**
 * @author Gabriel Barros <gbarros@keep.pt>
 */
public class JwtUtils {
  public static final String CLAIM_TYPE = "type";
  public static final String CLAIM_ACCESS_KEY_ID = "access_key_id";
  public static final String CLAIM_ACCESS_KEY_FINGERPRINT = "access_key_fp";
  public static final String TYPE_ACCESS_KEY = "access_key";
  public static final String TYPE_ACCESS_TOKEN = "access_token";
  /** HS256 requires a key of at least 256 bits. */
  private static final int SECRET_MIN_BYTES = 32;

  private JwtUtils() {
    // empty constructor
  }

  public static String generateToken(String subject, Date expirationDate) {
    return generateToken(subject, expirationDate, new HashMap<>());
  }

  public static String generateAccessKeyToken(String subject, Date expirationDate, String accessKeyId) {
    return generateToken(subject, expirationDate, typedClaims(null, TYPE_ACCESS_KEY, accessKeyId));
  }

  /**
   * Generates an access token for an access key. The token carries the
   * fingerprint of the access key as currently stored, so it stops being
   * accepted as soon as the access key is regenerated.
   */
  public static String generateAccessToken(String subject, Date expirationDate, AccessKey accessKey,
    Map<String, Object> claims) throws GenericException {
    Map<String, Object> typed = typedClaims(claims, TYPE_ACCESS_TOKEN, accessKey.getId());
    typed.put(CLAIM_ACCESS_KEY_FINGERPRINT, accessKeyFingerprint(accessKey));
    return generateToken(subject, expirationDate, typed);
  }

  /**
   * Fingerprint of an access key as currently stored, derived from its stored
   * hash so the stored value itself is never placed in a token.
   */
  public static String accessKeyFingerprint(AccessKey accessKey) throws GenericException {
    if (accessKey.getKey() == null) {
      throw new GenericException("Access key has no stored hash");
    }
    return CryptographyUtils.hashTokenSHA256(accessKey.getKey());
  }

  private static Map<String, Object> typedClaims(Map<String, Object> claims, String type, String accessKeyId) {
    Map<String, Object> typed = claims != null ? new HashMap<>(claims) : new HashMap<>();
    typed.put(CLAIM_TYPE, type);
    typed.put(CLAIM_ACCESS_KEY_ID, accessKeyId);
    return typed;
  }

  public static String generateToken(String subject, Date expirationDate, Map<String, Object> claims) {
    SecretKey secretKey = Keys.hmacShaKeyFor(RodaCoreFactory.getApiSecretKey().getBytes(StandardCharsets.UTF_8));
    // the given claims go first so that they can never override the registered ones set after them
    return Jwts.builder().claims(claims).issuedAt(new Date(System.currentTimeMillis()))
      .id(UUID.randomUUID().toString()).subject(subject).expiration(expirationDate)
      .signWith(secretKey, Jwts.SIG.HS256).compact();
  }

  /**
   * Whether a secret is long enough to sign tokens with HS256, which requires a
   * key of at least 256 bits.
   */
  public static boolean isStrongSecret(String secret) {
    return secret != null && secret.getBytes(StandardCharsets.UTF_8).length >= SECRET_MIN_BYTES;
  }

  /**
   * Validates the API secret as configured.
   *
   * @return the configured secret, or null if none is configured (blank or the
   *         previous built-in default, which is public), so that one is
   *         generated.
   * @throws IllegalStateException
   *           if the configured secret is too short to sign tokens: it must be
   *           fixed, never ignored.
   */
  public static String validateConfiguredSecret(String configuredSecret) {
    if (StringUtils.isBlank(configuredSecret) || RodaConstants.DEFAULT_API_SECRET_KEY.equals(configuredSecret)) {
      return null;
    }
    if (!isStrongSecret(configuredSecret)) {
      throw new IllegalStateException("The configured API secret (" + RodaConstants.API_SECRET_KEY_PROPERTY
        + " / RODA_DISTRIBUTED_API_SECRET) is shorter than " + SECRET_MIN_BYTES
        + " bytes. Configure a random secret of at least " + SECRET_MIN_BYTES
        + " bytes (e.g. the output of 'openssl rand -base64 32'), or remove it to have one generated.");
    }
    return configuredSecret;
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
