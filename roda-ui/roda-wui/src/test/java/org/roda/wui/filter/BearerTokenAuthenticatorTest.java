/**
 * The contents of this file are subject to the license and copyright
 * detailed in the LICENSE file at the root of the source
 * tree and available online at
 *
 * https://github.com/keeps/roda
 */
package org.roda.wui.filter;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;
import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertThrows;

import java.util.Date;

import org.mockito.MockedStatic;
import org.roda.core.RodaCoreFactory;
import org.roda.core.common.CryptographyUtils;
import org.roda.core.common.JwtUtils;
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
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

@Test(groups = "travis")
public class BearerTokenAuthenticatorTest {
  private static final String OWNER = "alice";
  private static final String ACCESS_KEY_ID = "key-1";
  private static final Date TOMORROW = new Date(System.currentTimeMillis() + 24 * 60 * 60 * 1000L);

  private ModelService modelService;
  private LdapUtility ldapUtility;
  private MockedStatic<RodaCoreFactory> rodaCoreFactory;
  private MockedStatic<UserUtility> userUtility;
  private String keyToken;
  private String accessToken;

  private interface Scenario {
    String token(BearerTokenAuthenticatorTest test) throws Exception;
  }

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
    userIs(true);
    keyToken = JwtUtils.generateAccessKeyToken(OWNER, TOMORROW, ACCESS_KEY_ID);
    accessToken = JwtUtils.generateAccessToken(OWNER, TOMORROW, ACCESS_KEY_ID, null);
  }

  @AfterMethod(alwaysRun = true)
  public void tearDown() {
    rodaCoreFactory.close();
    userUtility.close();
  }

  private void userIs(boolean active) throws Exception {
    User user = new User(OWNER, OWNER, false);
    user.setActive(active);
    when(ldapUtility.getUser(OWNER)).thenReturn(user);
  }

  private String store(String owner, AccessKeyStatus status, String storedToken, String sentToken) throws Exception {
    AccessKey accessKey = new AccessKey();
    accessKey.setId(ACCESS_KEY_ID);
    accessKey.setUserName(owner);
    accessKey.setStatus(status);
    accessKey.setKey(CryptographyUtils.hashTokenSHA256(storedToken));
    when(modelService.retrieveAccessKey(ACCESS_KEY_ID)).thenReturn(accessKey);
    return sentToken;
  }

  private String active(String sentToken) throws Exception {
    return store(OWNER, AccessKeyStatus.ACTIVE, keyToken, sentToken);
  }

  private String deleted(String sentToken) throws Exception {
    when(modelService.retrieveAccessKey(ACCESS_KEY_ID)).thenThrow(new NotFoundException("deleted"));
    return sentToken;
  }

  private String inactiveUser(String sentToken) throws Exception {
    userIs(false);
    return active(sentToken);
  }

  private String missingUser(String sentToken) throws Exception {
    when(ldapUtility.getUser(OWNER)).thenReturn(new User());
    return active(sentToken);
  }

  @DataProvider(name = "accepted")
  public Object[][] accepted() {
    return new Object[][] {
      {"created key", (Scenario) t -> t.store(OWNER, AccessKeyStatus.CREATED, t.keyToken, t.keyToken)},
      {"active key", (Scenario) t -> t.active(t.keyToken)},
      {"token of active key", (Scenario) t -> t.active(t.accessToken)}};
  }

  @DataProvider(name = "denied")
  public Object[][] denied() {
    return new Object[][] {
      {"revoked key", (Scenario) t -> t.store(OWNER, AccessKeyStatus.REVOKED, t.keyToken, t.keyToken)},
      {"inactive key", (Scenario) t -> t.store(OWNER, AccessKeyStatus.INACTIVE, t.keyToken, t.keyToken)},
      {"deleted key", (Scenario) t -> t.deleted(t.keyToken)},
      {"regenerated key", (Scenario) t -> t.store(OWNER, AccessKeyStatus.ACTIVE, "new-token", t.keyToken)},
      {"key of another user", (Scenario) t -> t.store("bob", AccessKeyStatus.ACTIVE, t.keyToken, t.keyToken)},
      {"key of inactive user", (Scenario) t -> t.inactiveUser(t.keyToken)},
      {"key of missing user", (Scenario) t -> t.missingUser(t.keyToken)},
      {"token of revoked key", (Scenario) t -> t.store(OWNER, AccessKeyStatus.REVOKED, t.keyToken, t.accessToken)},
      {"token of deleted key", (Scenario) t -> t.deleted(t.accessToken)},
      {"token of inactive user", (Scenario) t -> t.inactiveUser(t.accessToken)},
      {"token without type", (Scenario) t -> t.active(JwtUtils.generateToken(OWNER, TOMORROW))}};
  }

  @Test(dataProvider = "accepted")
  public void isAccepted(String name, Scenario scenario) throws Exception {
    assertEquals(BearerTokenAuthenticator.authenticate(scenario.token(this)).getId(), OWNER, name);
  }

  @Test(dataProvider = "denied")
  public void isDenied(String name, Scenario scenario) throws Exception {
    String token = scenario.token(this);
    assertThrows(AuthenticationDeniedException.class, () -> BearerTokenAuthenticator.authenticate(token));
  }
}
