/**
 * The contents of this file are subject to the license and copyright
 * detailed in the LICENSE file at the root of the source
 * tree and available online at
 *
 * https://github.com/keeps/roda
 */
package org.roda.core.security;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;
import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertThrows;

import java.util.Date;
import java.util.HashMap;
import java.util.Map;

import org.mockito.MockedStatic;
import org.roda.core.RodaCoreFactory;
import org.roda.core.common.CryptographyUtils;
import org.roda.core.common.JwtUtils;
import org.roda.core.data.common.RodaConstants;
import org.roda.core.data.exceptions.AuthenticationDeniedException;
import org.roda.core.data.exceptions.NotFoundException;
import org.roda.core.data.v2.accessKey.AccessKey;
import org.roda.core.data.v2.accessKey.AccessKeyStatus;
import org.roda.core.data.v2.user.User;
import org.roda.core.model.ModelService;
import org.roda.core.model.utils.LdapUtility;
import org.roda.core.model.utils.UserUtility;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

@Test(groups = {RodaConstants.TEST_GROUP_ALL, RodaConstants.TEST_GROUP_DEV, RodaConstants.TEST_GROUP_TRAVIS})
public class BearerTokenAuthenticatorTest {
  private static final String OWNER = "alice";
  private static final String ACCESS_KEY_ID = "key-1";

  private ModelService modelService;
  private LdapUtility ldapUtility;
  private MockedStatic<RodaCoreFactory> rodaCoreFactory;
  private MockedStatic<UserUtility> userUtility;
  private String keyToken;
  private String accessToken;

  @BeforeMethod
  public void setUp() throws Exception {
    modelService = mock(ModelService.class);
    ldapUtility = mock(LdapUtility.class);
    rodaCoreFactory = mockStatic(RodaCoreFactory.class);
    rodaCoreFactory.when(RodaCoreFactory::getModelService).thenReturn(modelService);
    rodaCoreFactory.when(RodaCoreFactory::getApiSecretKey)
      .thenReturn("0123456789abcdef0123456789abcdef0123456789abcdef");
    userUtility = mockStatic(UserUtility.class);
    userUtility.when(UserUtility::getLdapUtility).thenReturn(ldapUtility);

    Date tomorrow = new Date(System.currentTimeMillis() + 24 * 60 * 60 * 1000L);
    keyToken = JwtUtils.generateAccessKeyToken(OWNER, tomorrow, ACCESS_KEY_ID);
    AccessKey storedAccessKey = storeAccessKey(AccessKeyStatus.ACTIVE, keyToken);
    accessToken = JwtUtils.generateAccessToken(OWNER, tomorrow, storedAccessKey, null);
    userIsActive(true);
  }

  @AfterMethod(alwaysRun = true)
  public void tearDown() {
    rodaCoreFactory.close();
    userUtility.close();
  }

  private AccessKey storeAccessKey(AccessKeyStatus status, String token) throws Exception {
    AccessKey accessKey = new AccessKey();
    accessKey.setId(ACCESS_KEY_ID);
    accessKey.setUserName(OWNER);
    accessKey.setStatus(status);
    accessKey.setKey(CryptographyUtils.hashTokenSHA256(token));
    when(modelService.retrieveAccessKey(ACCESS_KEY_ID)).thenReturn(accessKey);
    return accessKey;
  }

  private void userIsActive(boolean active) throws Exception {
    User user = new User(OWNER, OWNER, false);
    user.setActive(active);
    when(ldapUtility.getUser(OWNER)).thenReturn(user);
  }

  /** Denied on regular requests and on the access key exchange alike. */
  private void assertDenied(String token) {
    assertThrows(AuthenticationDeniedException.class, () -> BearerTokenAuthenticator.authenticateAccessToken(token));
    assertThrows(AuthenticationDeniedException.class,
      () -> BearerTokenAuthenticator.authenticateForAccessKeyExchange(token));
  }

  @Test
  public void activeAccessKeyIsAccepted() throws Exception {
    assertEquals(BearerTokenAuthenticator.authenticateForAccessKeyExchange(keyToken).getId(), OWNER);
  }

  @Test
  public void accessKeyIsDeniedOutsideAccessKeyExchange() {
    assertThrows(AuthenticationDeniedException.class,
      () -> BearerTokenAuthenticator.authenticateAccessToken(keyToken));
  }

  @Test
  public void accessTokenOfActiveAccessKeyIsAccepted() throws Exception {
    assertEquals(BearerTokenAuthenticator.authenticateAccessToken(accessToken).getId(), OWNER);
    assertEquals(BearerTokenAuthenticator.authenticateForAccessKeyExchange(accessToken).getId(), OWNER);
  }

  @Test
  public void revokedAccessKeyIsDenied() throws Exception {
    storeAccessKey(AccessKeyStatus.REVOKED, keyToken);
    assertDenied(keyToken);
  }

  @Test
  public void previousTokenOfRegeneratedAccessKeyIsDenied() throws Exception {
    storeAccessKey(AccessKeyStatus.ACTIVE, "regenerated-token");
    assertDenied(keyToken);
  }

  @Test
  public void deletedAccessKeyIsDenied() throws Exception {
    when(modelService.retrieveAccessKey(ACCESS_KEY_ID)).thenThrow(new NotFoundException("deleted"));
    assertDenied(keyToken);
  }

  @Test
  public void accessKeyOfInactiveUserIsDenied() throws Exception {
    userIsActive(false);
    assertDenied(keyToken);
  }

  @Test
  public void accessTokenOfRevokedAccessKeyIsDenied() throws Exception {
    storeAccessKey(AccessKeyStatus.REVOKED, keyToken);
    assertDenied(accessToken);
  }

  @Test
  public void expiredAccessKeyIsDenied() throws Exception {
    storeAccessKey(AccessKeyStatus.ACTIVE, keyToken).setExpirationDate(new Date(System.currentTimeMillis() - 1000));
    assertDenied(keyToken);
  }

  @Test
  public void accessTokenOfExpiredAccessKeyIsDenied() throws Exception {
    storeAccessKey(AccessKeyStatus.ACTIVE, keyToken).setExpirationDate(new Date(System.currentTimeMillis() - 1000));
    assertDenied(accessToken);
  }

  @Test
  public void accessTokenOfRegeneratedAccessKeyIsDenied() throws Exception {
    storeAccessKey(AccessKeyStatus.ACTIVE, "regenerated-token");
    assertDenied(accessToken);
  }

  @Test
  public void accessTokenWithoutAccessKeyFingerprintIsDenied() throws Exception {
    Date tomorrow = new Date(System.currentTimeMillis() + 24 * 60 * 60 * 1000L);
    Map<String, Object> claims = new HashMap<>();
    claims.put(JwtUtils.CLAIM_TYPE, JwtUtils.TYPE_ACCESS_TOKEN);
    claims.put(JwtUtils.CLAIM_ACCESS_KEY_ID, ACCESS_KEY_ID);
    assertDenied(JwtUtils.generateToken(OWNER, tomorrow, claims));
  }
}
