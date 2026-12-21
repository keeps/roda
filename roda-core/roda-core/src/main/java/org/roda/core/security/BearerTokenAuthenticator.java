/**
 * The contents of this file are subject to the license and copyright
 * detailed in the LICENSE file at the root of the source
 * tree and available online at
 *
 * https://github.com/keeps/roda
 */
package org.roda.core.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import org.roda.core.RodaCoreFactory;
import org.roda.core.common.AccessKeyUtils;
import org.roda.core.common.CryptographyUtils;
import org.roda.core.common.JwtUtils;
import org.roda.core.data.exceptions.AuthenticationDeniedException;
import org.roda.core.data.exceptions.AuthorizationDeniedException;
import org.roda.core.data.exceptions.GenericException;
import org.roda.core.data.exceptions.NotFoundException;
import org.roda.core.data.exceptions.RequestNotValidException;
import org.roda.core.data.v2.accessKey.AccessKey;
import org.roda.core.data.v2.user.User;
import org.roda.core.model.utils.UserUtility;

import io.jsonwebtoken.Claims;

/**
 * Authenticates a bearer credential. Access tokens are accepted on every
 * request; the long-lived access key itself is only accepted where it is
 * exchanged for an access token. Besides the JWT signature and expiration, the
 * access key must still exist, belong to the token subject and be usable (not
 * revoked, inactive or expired), an access token must have been issued for the
 * access key as currently stored, and the user must be active.
 */
public final class BearerTokenAuthenticator {

  private BearerTokenAuthenticator() {
    // do nothing
  }

  /**
   * Authenticates an access token, the only bearer credential accepted on
   * regular requests.
   */
  public static User authenticateAccessToken(String token) throws AuthenticationDeniedException, GenericException {
    return authenticate(token, false);
  }

  /**
   * Authenticates a bearer credential on the access key exchange endpoint, where
   * the access key itself is also accepted.
   */
  public static User authenticateForAccessKeyExchange(String token)
    throws AuthenticationDeniedException, GenericException {
    return authenticate(token, true);
  }

  private static User authenticate(String token, boolean acceptAccessKey)
    throws AuthenticationDeniedException, GenericException {
    Claims claims = JwtUtils.getClaimsFromToken(token);
    String username = claims.getSubject();
    String type = claims.get(JwtUtils.CLAIM_TYPE, String.class);
    String accessKeyId = claims.get(JwtUtils.CLAIM_ACCESS_KEY_ID, String.class);

    boolean isAccessKey = JwtUtils.TYPE_ACCESS_KEY.equals(type);
    boolean isAccessToken = JwtUtils.TYPE_ACCESS_TOKEN.equals(type);
    if (username == null || accessKeyId == null || !(isAccessToken || (acceptAccessKey && isAccessKey))) {
      throw new AuthenticationDeniedException("Unsupported bearer token");
    }

    AccessKey accessKey = retrieveAccessKey(accessKeyId);
    if (!username.equals(accessKey.getUserName()) || !AccessKeyUtils.isUsable(accessKey)) {
      throw new AuthenticationDeniedException("Access key is not active");
    }
    if (isAccessKey && !CryptographyUtils.hashTokenSHA256(token).equals(accessKey.getKey())) {
      throw new AuthenticationDeniedException("Access key is not active");
    }
    if (!isAccessKey && !isIssuedForCurrentAccessKey(claims, accessKey)) {
      throw new AuthenticationDeniedException("Access key is not active");
    }

    User user = UserUtility.getLdapUtility().getUser(username);
    if (user == null || user.getId() == null || !user.isActive()) {
      throw new AuthenticationDeniedException("User is not active");
    }
    return user;
  }

  /**
   * An access token is only valid for the access key it was issued for: once
   * the access key is regenerated, its fingerprint changes and tokens issued
   * before are no longer accepted.
   */
  private static boolean isIssuedForCurrentAccessKey(Claims claims, AccessKey accessKey) throws GenericException {
    String fingerprint = claims.get(JwtUtils.CLAIM_ACCESS_KEY_FINGERPRINT, String.class);
    if (fingerprint == null || accessKey.getKey() == null) {
      return false;
    }
    return MessageDigest.isEqual(fingerprint.getBytes(StandardCharsets.UTF_8),
      JwtUtils.accessKeyFingerprint(accessKey).getBytes(StandardCharsets.UTF_8));
  }

  private static AccessKey retrieveAccessKey(String accessKeyId)
    throws AuthenticationDeniedException, GenericException {
    try {
      return RodaCoreFactory.getModelService().retrieveAccessKey(accessKeyId);
    } catch (NotFoundException | RequestNotValidException | AuthorizationDeniedException e) {
      throw new AuthenticationDeniedException("Access key not found");
    }
  }
}
