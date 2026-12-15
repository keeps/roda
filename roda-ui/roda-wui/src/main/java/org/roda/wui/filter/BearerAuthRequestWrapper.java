/**
 * The contents of this file are subject to the license and copyright
 * detailed in the LICENSE file at the root of the source
 * tree and available online at
 *
 * https://github.com/keeps/roda
 */
package org.roda.wui.filter;

import org.roda.core.data.common.RodaConstants;
import org.roda.core.data.exceptions.AuthenticationDeniedException;
import org.roda.core.data.exceptions.GenericException;
import org.roda.core.data.v2.user.User;
import org.roda.core.security.BearerTokenAuthenticator;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;

/**
 * A {@link HttpServletRequestWrapper} that provides a method to access token
 * from Bearer auth information.
 *
 * @author Gabriel Barros <gbarros@keep.pt>
 */
public class BearerAuthRequestWrapper extends HttpServletRequestWrapper {
  public BearerAuthRequestWrapper(HttpServletRequest request) {
    super(request);
  }

  public String getBearerToken() {
    String token = null;
    final String authorization = getHeader("Authorization");
    if (authorization != null && authorization.startsWith("Bearer")) {
      token = authorization.replaceFirst("[B|b]earer ", "");
    }
    return token;
  }

  /**
   * Whether this is a request to exchange an access key for an access token, the
   * only request where the access key itself is accepted as a bearer credential.
   * The path must match exactly.
   */
  public boolean isAccessKeyExchange() {
    return "POST".equals(getMethod()) && (getContextPath() + RodaConstants.API_SEP + RodaConstants.API_REST_V2_MEMBERS
      + RodaConstants.API_PATH_PARAM_AUTH_TOKEN).equals(getRequestURI());
  }

  /**
   * Authenticates the bearer credential of this request: an access token, or
   * also the access key on the access key exchange request.
   */
  public User authenticateBearer() throws AuthenticationDeniedException, GenericException {
    String token = getBearerToken();
    if (token == null) {
      return null;
    }
    return isAccessKeyExchange() ? BearerTokenAuthenticator.authenticateForAccessKeyExchange(token)
      : BearerTokenAuthenticator.authenticateAccessToken(token);
  }
}
