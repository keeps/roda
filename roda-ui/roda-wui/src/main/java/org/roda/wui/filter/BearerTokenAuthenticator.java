/**
 * The contents of this file are subject to the license and copyright
 * detailed in the LICENSE file at the root of the source
 * tree and available online at
 *
 * https://github.com/keeps/roda
 */
package org.roda.wui.filter;

import org.roda.core.RodaCoreFactory;
import org.roda.core.common.CryptographyUtils;
import org.roda.core.common.JwtUtils;
import org.roda.core.data.exceptions.AuthenticationDeniedException;
import org.roda.core.data.exceptions.AuthorizationDeniedException;
import org.roda.core.data.exceptions.GenericException;
import org.roda.core.data.exceptions.NotFoundException;
import org.roda.core.data.exceptions.RequestNotValidException;
import org.roda.core.data.v2.accessKey.AccessKey;
import org.roda.core.data.v2.accessKey.AccessKeyStatus;
import org.roda.core.data.v2.user.User;
import org.roda.core.model.utils.UserUtility;

import io.jsonwebtoken.Claims;

/**
 * Authenticates a bearer credential: an access key or an access token issued
 * for one. Besides the JWT signature and expiration, the access key must still
 * exist, belong to the token subject and be usable, and the user must be
 * active.
 */
public final class BearerTokenAuthenticator {

  private BearerTokenAuthenticator() {
    // do nothing
  }

  public static User authenticate(String token) throws AuthenticationDeniedException, GenericException {
    Claims claims = JwtUtils.getClaimsFromToken(token);
    String username = claims.getSubject();
    String type = claims.get(JwtUtils.CLAIM_TYPE, String.class);
    String accessKeyId = claims.get(JwtUtils.CLAIM_ACCESS_KEY_ID, String.class);

    boolean isAccessKey = JwtUtils.TYPE_ACCESS_KEY.equals(type);
    if (username == null || accessKeyId == null || !(isAccessKey || JwtUtils.TYPE_ACCESS_TOKEN.equals(type))) {
      throw new AuthenticationDeniedException("Unsupported bearer token");
    }

    AccessKey accessKey = retrieveAccessKey(accessKeyId);
    if (!username.equals(accessKey.getUserName()) || !isUsable(accessKey)) {
      throw new AuthenticationDeniedException("Access key is not active");
    }
    if (isAccessKey && !CryptographyUtils.hashTokenSHA256(token).equals(accessKey.getKey())) {
      throw new AuthenticationDeniedException("Access key is not active");
    }

    User user = UserUtility.getLdapUtility().getUser(username);
    if (user == null || user.getId() == null || !user.isActive()) {
      throw new AuthenticationDeniedException("User is not active");
    }
    return user;
  }

  private static AccessKey retrieveAccessKey(String accessKeyId)
    throws AuthenticationDeniedException, GenericException {
    try {
      return RodaCoreFactory.getModelService().retrieveAccessKey(accessKeyId);
    } catch (NotFoundException | RequestNotValidException | AuthorizationDeniedException e) {
      throw new AuthenticationDeniedException("Access key not found");
    }
  }

  private static boolean isUsable(AccessKey accessKey) {
    return AccessKeyStatus.CREATED.equals(accessKey.getStatus())
      || AccessKeyStatus.ACTIVE.equals(accessKey.getStatus());
  }
}
