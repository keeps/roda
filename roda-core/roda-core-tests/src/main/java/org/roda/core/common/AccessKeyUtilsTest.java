/**
 * The contents of this file are subject to the license and copyright
 * detailed in the LICENSE file at the root of the source
 * tree and available online at
 *
 * https://github.com/keeps/roda
 */
package org.roda.core.common;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertThrows;
import static org.testng.Assert.assertTrue;

import java.util.Date;

import org.roda.core.data.common.RodaConstants;
import org.roda.core.data.exceptions.RequestNotValidException;
import org.roda.core.data.v2.accessKey.AccessKey;
import org.roda.core.data.v2.accessKey.AccessKeyStatus;
import org.testng.annotations.Test;

@Test(groups = {RodaConstants.TEST_GROUP_ALL, RodaConstants.TEST_GROUP_DEV, RodaConstants.TEST_GROUP_TRAVIS})
public class AccessKeyUtilsTest {
  private static final long DAY = 24 * 60 * 60 * 1000L;
  private static final long MAX_VALIDITY = 30 * DAY;

  @Test
  public void missingExpirationDateGetsMaxValidity() throws RequestNotValidException {
    long before = System.currentTimeMillis();
    Date resolved = AccessKeyUtils.resolveExpirationDate(null, MAX_VALIDITY);
    long after = System.currentTimeMillis();

    assertTrue(resolved.getTime() >= before + MAX_VALIDITY && resolved.getTime() <= after + MAX_VALIDITY);
  }

  @Test
  public void expirationDateWithinMaxValidityIsKept() throws RequestNotValidException {
    Date requested = new Date(System.currentTimeMillis() + DAY);

    assertEquals(AccessKeyUtils.resolveExpirationDate(requested, MAX_VALIDITY), requested);
  }

  @Test
  public void expirationDateBeyondMaxValidityIsRejected() {
    Date requested = new Date(System.currentTimeMillis() + MAX_VALIDITY + DAY);

    assertThrows(RequestNotValidException.class, () -> AccessKeyUtils.resolveExpirationDate(requested, MAX_VALIDITY));
  }

  @Test
  public void expirationDateInThePastIsRejected() {
    Date requested = new Date(System.currentTimeMillis() - DAY);

    assertThrows(RequestNotValidException.class, () -> AccessKeyUtils.resolveExpirationDate(requested, MAX_VALIDITY));
  }

  private static AccessKey activeKeyExpiringAt(Date expirationDate) {
    AccessKey accessKey = new AccessKey();
    accessKey.setStatus(AccessKeyStatus.ACTIVE);
    accessKey.setExpirationDate(expirationDate);
    return accessKey;
  }

  @Test
  public void activeAccessKeyNotYetExpiredIsUsable() {
    assertTrue(AccessKeyUtils.isUsable(activeKeyExpiringAt(new Date(System.currentTimeMillis() + DAY))));
  }

  @Test
  public void activeAccessKeyPastExpirationDateIsNotUsable() {
    assertFalse(AccessKeyUtils.isUsable(activeKeyExpiringAt(new Date(System.currentTimeMillis() - 1000))));
  }

  @Test
  public void accessTokenDoesNotOutliveAccessKey() {
    Date keyExpiration = new Date(System.currentTimeMillis() + 60 * 1000L);
    long twoHours = 2 * 60 * 60 * 1000L;

    assertEquals(AccessKeyUtils.accessTokenExpirationDate(activeKeyExpiringAt(keyExpiration), twoHours),
      keyExpiration);
  }

  @Test
  public void accessTokenGetsFullValidityWhenAccessKeyExpiresLater() {
    long twoHours = 2 * 60 * 60 * 1000L;
    long before = System.currentTimeMillis();
    Date expiration = AccessKeyUtils
      .accessTokenExpirationDate(activeKeyExpiringAt(new Date(System.currentTimeMillis() + DAY)), twoHours);
    long after = System.currentTimeMillis();

    assertTrue(expiration.getTime() >= before + twoHours && expiration.getTime() <= after + twoHours);
  }
}
