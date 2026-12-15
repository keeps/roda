/**
 * The contents of this file are subject to the license and copyright
 * detailed in the LICENSE file at the root of the source
 * tree and available online at
 *
 * https://github.com/keeps/roda
 */
package org.roda.core.common;

import java.util.Date;

import org.roda.core.RodaCoreFactory;
import org.roda.core.data.exceptions.RequestNotValidException;
import org.roda.core.data.v2.accessKey.AccessKey;
import org.roda.core.data.v2.accessKey.AccessKeyStatus;

public final class AccessKeyUtils {

  private AccessKeyUtils() {
    // do nothing
  }

  public static boolean isUsable(AccessKey accessKey) {
    return (AccessKeyStatus.CREATED.equals(accessKey.getStatus())
      || AccessKeyStatus.ACTIVE.equals(accessKey.getStatus())) && !isExpired(accessKey);
  }

  /**
   * Whether the stored expiration date of the access key has passed. Checked
   * on every use, so an access key, and every access token issued for it, stops
   * being accepted as soon as it expires.
   */
  public static boolean isExpired(AccessKey accessKey) {
    Date expirationDate = accessKey.getExpirationDate();
    return expirationDate != null && !expirationDate.after(new Date());
  }

  /**
   * Expiration date for an access token issued now for the access key: the
   * access token validity, but never beyond the expiration of the access key.
   */
  public static Date accessTokenExpirationDate(AccessKey accessKey, long accessTokenValidity) {
    Date expirationDate = new Date(System.currentTimeMillis() + accessTokenValidity);
    Date accessKeyExpirationDate = accessKey.getExpirationDate();
    if (accessKeyExpirationDate != null && accessKeyExpirationDate.before(expirationDate)) {
      return accessKeyExpirationDate;
    }
    return expirationDate;
  }

  public static Date resolveExpirationDate(Date expirationDate) throws RequestNotValidException {
    return resolveExpirationDate(expirationDate, RodaCoreFactory.getAccessKeyValidity());
  }

  public static Date resolveExpirationDate(Date expirationDate, long maxValidity) throws RequestNotValidException {
    Date now = new Date();
    Date maxExpirationDate = new Date(now.getTime() + maxValidity);
    if (expirationDate == null) {
      return maxExpirationDate;
    }
    if (!expirationDate.after(now)) {
      throw new RequestNotValidException("Expiration date must be after current date");
    }
    if (expirationDate.after(maxExpirationDate)) {
      throw new RequestNotValidException("Expiration date must not be after " + maxExpirationDate.toInstant());
    }
    return expirationDate;
  }
}
