/**
 * The contents of this file are subject to the license and copyright
 * detailed in the LICENSE file at the root of the source
 * tree and available online at
 *
 * https://github.com/keeps/roda
 */
package org.roda.core.common;

import static org.mockito.Mockito.mockStatic;
import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertNotEquals;
import static org.testng.Assert.assertNull;
import static org.testng.Assert.assertThrows;
import static org.testng.Assert.assertTrue;

import java.util.Date;
import java.util.HashMap;
import java.util.Map;

import org.mockito.MockedStatic;
import org.roda.core.RodaCoreFactory;
import org.roda.core.data.common.RodaConstants;
import org.roda.core.data.v2.accessKey.AccessKey;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import io.jsonwebtoken.Claims;

@Test(groups = {RodaConstants.TEST_GROUP_ALL, RodaConstants.TEST_GROUP_DEV, RodaConstants.TEST_GROUP_TRAVIS})
public class JwtUtilsTest {
  private MockedStatic<RodaCoreFactory> rodaCoreFactory;

  @BeforeMethod
  public void setUp() {
    rodaCoreFactory = mockStatic(RodaCoreFactory.class);
    rodaCoreFactory.when(RodaCoreFactory::getApiSecretKey).thenReturn("0123456789abcdef0123456789abcdef");
  }

  @AfterMethod(alwaysRun = true)
  public void tearDown() {
    rodaCoreFactory.close();
  }

  @Test
  public void storedClaimsCannotOverrideRegisteredOrAccessKeyClaims() throws Exception {
    AccessKey accessKey = new AccessKey();
    accessKey.setId("key-1");
    accessKey.setKey(CryptographyUtils.hashTokenSHA256("stored-key"));
    // seconds precision, as in the token
    Date expiration = new Date((System.currentTimeMillis() / 1000 + 3600) * 1000);

    Map<String, Object> storedClaims = new HashMap<>();
    storedClaims.put(Claims.SUBJECT, "admin");
    storedClaims.put(Claims.EXPIRATION, expiration.getTime() / 1000 + 365L * 24 * 3600);
    storedClaims.put(Claims.ID, "fixed-id");
    storedClaims.put(JwtUtils.CLAIM_TYPE, JwtUtils.TYPE_ACCESS_KEY);
    storedClaims.put(JwtUtils.CLAIM_ACCESS_KEY_ID, "other-key");
    storedClaims.put(JwtUtils.CLAIM_ACCESS_KEY_FINGERPRINT, "forged");

    Claims claims = JwtUtils
      .getClaimsFromToken(JwtUtils.generateAccessToken("alice", expiration, accessKey, storedClaims));

    assertEquals(claims.getSubject(), "alice");
    assertEquals(claims.getExpiration(), expiration);
    assertNotEquals(claims.getId(), "fixed-id");
    assertEquals(claims.get(JwtUtils.CLAIM_TYPE), JwtUtils.TYPE_ACCESS_TOKEN);
    assertEquals(claims.get(JwtUtils.CLAIM_ACCESS_KEY_ID), "key-1");
    assertEquals(claims.get(JwtUtils.CLAIM_ACCESS_KEY_FINGERPRINT), JwtUtils.accessKeyFingerprint(accessKey));
  }

  @Test
  public void secretMustHaveAtLeast32Bytes() {
    assertFalse(JwtUtils.isStrongSecret(null));
    assertFalse(JwtUtils.isStrongSecret("0123456789abcdef0123456789abcde"));
    assertTrue(JwtUtils.isStrongSecret("0123456789abcdef0123456789abcdef"));
    // the length is counted in bytes: 16 two-byte characters
    assertTrue(JwtUtils.isStrongSecret("éééééééééééééééé"));
  }

  @Test
  public void configuredSecretTooShortIsRejected() {
    assertThrows(IllegalStateException.class, () -> JwtUtils.validateConfiguredSecret("tooshort"));
    assertThrows(IllegalStateException.class,
      () -> JwtUtils.validateConfiguredSecret("0123456789abcdef0123456789abcde"));
  }

  @Test
  public void configuredSecretLongEnoughIsUsed() {
    assertEquals(JwtUtils.validateConfiguredSecret("0123456789abcdef0123456789abcdef"),
      "0123456789abcdef0123456789abcdef");
  }

  @Test
  public void missingOrDefaultConfiguredSecretIsGenerated() {
    assertNull(JwtUtils.validateConfiguredSecret(null));
    assertNull(JwtUtils.validateConfiguredSecret(""));
    assertNull(JwtUtils.validateConfiguredSecret("   "));
    assertNull(JwtUtils.validateConfiguredSecret(RodaConstants.DEFAULT_API_SECRET_KEY));
  }
}
