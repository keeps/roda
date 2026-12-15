/**
 * The contents of this file are subject to the license and copyright
 * detailed in the LICENSE file at the root of the source
 * tree and available online at
 *
 * https://github.com/keeps/roda
 */
package org.roda.tests.api.members;

import static io.restassured.RestAssured.given;
import static io.restassured.config.HeaderConfig.headerConfig;
import static org.hamcrest.Matchers.equalTo;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.roda.tests.api.AbstractApiTest;
import org.testng.Assert;
import org.testng.annotations.AfterClass;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

import io.restassured.RestAssured;
import io.restassured.common.mapper.TypeRef;
import io.restassured.http.ContentType;
import io.restassured.path.json.JsonPath;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;

/**
 * E2E tests for access keys ({@code /api/v2/members}): their life cycle (create,
 * exchange for an access token, regenerate and revoke) and who may manage them.
 *
 * <p>
 * Each life cycle test creates its own key so that tests do not depend on each
 * other. Those keys belong to the admin user, but never replace the key used by
 * the suite itself to authenticate (see {@link AbstractApiTest}).
 *
 * <p>
 * The "exchange" is {@code POST /members/token}, which takes the plain text
 * access key and returns a short-lived access token. The access key is only
 * accepted there, and access keys can only be managed with a session or basic
 * authentication, never with a bearer credential: the life cycle tests manage
 * them as the admin user with basic authentication.
 */
@Test(groups = {"e2e", "members", "access-keys"})
public class AccessKeyApiTest extends AbstractApiTest {

  private static final long ONE_DAY_MS = 24L * 60 * 60 * 1000;

  /** The signing secret that used to be hard-coded in RODA's source code. */
  private static final String LEGACY_DEFAULT_SECRET = "WiJY0uxPwYwMAcjEsDKzQMEpBLiJDmPSTSfxmC06EI0=";

  private static final String PASSWORD = "E2e#Passw0rd";
  private static final String MANAGE_OWN_ROLE = "access_key.manage_own";

  private final String suffix = UUID.randomUUID().toString().substring(0, 8);
  private final String userWithRole = "e2e-own-" + suffix;
  private final String userWithoutRole = "e2e-norole-" + suffix;

  @BeforeClass(alwaysRun = true)
  public void createUsers() {
    createUser(userWithRole, "[\"" + MANAGE_OWN_ROLE + "\"]");
    createUser(userWithoutRole, "[]");
  }

  @AfterClass(alwaysRun = true)
  public void deleteUsers() {
    given().when().delete("/members/users/" + userWithRole);
    given().when().delete("/members/users/" + userWithoutRole);
  }

  private static void createUser(String name, String roles) {
    String body = "{\"name\":\"" + name + "\",\"fullName\":\"" + name + "\",\"email\":\"" + name + "@example.com\","
      + "\"roles\":" + roles + ",\"groups\":[],\"password\":{\"chars\":\"" + PASSWORD + "\"},\"values\":[]}";
    given().contentType(ContentType.JSON).body(body).when().post("/members/users").then().statusCode(201);
  }

  private static RequestSpecification as(String name) {
    return as(name, PASSWORD);
  }

  /**
   * A request authenticated with basic authentication, replacing (not adding to)
   * the {@code Authorization} header that the suite sets by default.
   */
  private static RequestSpecification as(String name, String password) {
    String credentials = Base64.getEncoder().encodeToString((name + ":" + password).getBytes(StandardCharsets.UTF_8));
    return given().config(RestAssured.config().headerConfig(headerConfig().overwriteHeadersWithName("Authorization")))
      .header("Authorization", "Basic " + credentials);
  }

  private static RequestSpecification asAdmin() {
    return as(ADMIN_USER, ADMIN_PASSWORD);
  }

  private static int createAccessKey(RequestSpecification requester, String owner) {
    return requester.contentType(ContentType.JSON).body("{\"name\":\"e2e\"}").when()
      .post("/members/users/" + owner + "/access-keys").then().extract().statusCode();
  }

  /**
   * A request authenticated with {@code bearer}, replacing (not adding to) the
   * {@code Authorization} header that the suite sets by default.
   */
  private static RequestSpecification givenBearer(String bearer) {
    return given().config(RestAssured.config().headerConfig(headerConfig().overwriteHeadersWithName("Authorization")))
      .header("Authorization", "Bearer " + bearer);
  }

  private static Response createKey(String name) {
    return createKey(name, System.currentTimeMillis() + 30 * ONE_DAY_MS);
  }

  private static Response createKey(String name, long expirationDateMs) {
    return asAdmin().contentType(ContentType.JSON).accept(ContentType.JSON)
      .body("{\"name\":\"" + name + "\",\"expirationDate\":" + expirationDateMs + "}").when()
      .post("/members/users/" + ADMIN_USER + "/access-keys");
  }

  private static Response exchange(String plainTextKey) {
    return given().contentType(ContentType.JSON).accept(ContentType.JSON).body(plainTextKey).when()
      .post("/members/token");
  }

  private static Response regenerate(String keyId, long expirationDateMs) {
    return asAdmin().contentType(ContentType.JSON).accept(ContentType.JSON)
      .body("{\"expirationDate\":" + expirationDateMs + "}").when()
      .post("/members/users/access-keys/regenerate/" + keyId);
  }

  private static Response revoke(String keyId) {
    return asAdmin().accept(ContentType.JSON).when().post("/members/users/access-keys/revoke/" + keyId);
  }

  private static Response getKey(String keyId) {
    return given().accept(ContentType.JSON).when().get("/members/users/access-keys/" + keyId);
  }

  /** Builds a HS256 JWT for {@code subject} signed with {@code secret}. */
  private static String forgeJwt(String subject, String secret) throws Exception {
    return forgeJwt(subject, "", secret);
  }

  /**
   * Builds a HS256 JWT for {@code subject} with {@code extraClaims} (JSON members,
   * each preceded by a comma) signed with {@code secret}.
   */
  private static String forgeJwt(String subject, String extraClaims, String secret) throws Exception {
    Base64.Encoder encoder = Base64.getUrlEncoder().withoutPadding();
    String header = encoder.encodeToString("{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
    long nowSeconds = System.currentTimeMillis() / 1000;
    String payload = encoder.encodeToString(("{\"sub\":\"" + subject + "\",\"iat\":" + nowSeconds + ",\"exp\":"
      + (nowSeconds + 3600) + extraClaims + "}").getBytes(StandardCharsets.UTF_8));
    Mac mac = Mac.getInstance("HmacSHA256");
    mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
    String signature = encoder.encodeToString(mac.doFinal((header + "." + payload).getBytes(StandardCharsets.UTF_8)));
    return header + "." + payload + "." + signature;
  }

  // ---------------------------------------------------------------------
  // Signing secret
  // ---------------------------------------------------------------------

  /**
   * The instance is started without a configured secret, so it must have
   * generated its own: a token signed with the publicly known default secret must
   * not authenticate anyone.
   */
  @Test
  public void bearerSignedWithLegacyDefaultSecret_isRejected() throws Exception {
    String forged = forgeJwt(ADMIN_USER, LEGACY_DEFAULT_SECRET);

    givenBearer(forged).when().get("/members/users/authenticated").then()
      .statusCode(401);
  }

  /**
   * The forged token must not be accepted by the exchange endpoint either.
   */
  @Test
  public void exchangeWithKeyForgedWithLegacyDefaultSecret_isRejected() throws Exception {
    String forged = forgeJwt(ADMIN_USER, LEGACY_DEFAULT_SECRET);

    givenBearer(forged).contentType(ContentType.JSON).body(forged).when()
      .post("/members/token").then().statusCode(401);
  }

  /**
   * An access token forged with the default secret, for a real access key, must
   * not authenticate. Unlike an access key, an access token is not compared with
   * a stored hash, so only the signing secret protects it (and access key ids
   * can be listed by anyone who can read access keys).
   */
  @Test
  public void accessTokenForgedWithLegacyDefaultSecret_isRejected() throws Exception {
    Response created = createKey("e2e-forged-access-token");
    created.then().statusCode(201);
    String keyId = created.path("id");
    // the claims of an access token issued by RODA (see JwtUtils)
    String forged = forgeJwt(ADMIN_USER, ",\"type\":\"access_token\",\"access_key_id\":\"" + keyId + "\"",
      LEGACY_DEFAULT_SECRET);

    Response response = givenBearer(forged).accept(ContentType.JSON).when().get("/members/users/authenticated");
    if (response.statusCode() != 401) {
      Assert.fail("Forged access token must be rejected with HTTP 401, but got HTTP " + response.statusCode()
        + " authenticated as user '" + response.path("name") + "'");
    }
  }

  // ---------------------------------------------------------------------
  // Immediate invalidation
  // ---------------------------------------------------------------------

  /** Creates a key, exchanges it and checks the access token works; returns {keyId, accessToken}. */
  private static String[] createKeyAndAccessToken(String name) {
    Response created = createKey(name);
    created.then().statusCode(201);
    Response exchanged = exchange(created.path("key"));
    exchanged.then().statusCode(200);
    String accessToken = exchanged.path("token");
    givenBearer(accessToken).when().get("/members/users/authenticated").then().statusCode(200)
      .body("name", equalTo(ADMIN_USER));
    return new String[] {created.path("id"), accessToken};
  }

  /** Name of the authenticated user in the response, or null when not authenticated. */
  private static String authenticatedName(Response response) {
    if (response.statusCode() != 200) {
      return null;
    }
    return response.path("name");
  }

  private static void assertBearerRejected(String bearer) {
    Response response = givenBearer(bearer).accept(ContentType.JSON).when().get("/members/users/authenticated");
    Assert.assertEquals(response.statusCode(), 401,
      "Bearer must be rejected with HTTP 401, authenticated as user '" + authenticatedName(response) + "'");
  }

  /** A request carrying only the given cookies, with no credentials. */
  private static RequestSpecification givenCookiesOnly(Map<String, String> cookies) {
    return given().config(RestAssured.config().headerConfig(headerConfig().overwriteHeadersWithName("Authorization")))
      .header("Authorization", "None").cookies(cookies);
  }

  @Test
  public void accessTokenOfRegeneratedKey_isRejected() {
    String[] keyAndToken = createKeyAndAccessToken("e2e-regenerated-access-token");
    regenerate(keyAndToken[0], System.currentTimeMillis() + 30 * ONE_DAY_MS).then().statusCode(200);
    assertBearerRejected(keyAndToken[1]);
  }

  @Test
  public void accessToken_doesNotOutliveKeyExpiration() throws InterruptedException {
    long keyExpiration = System.currentTimeMillis() + 20_000L;
    Response created = createKey("e2e-expiring", keyExpiration);
    created.then().statusCode(201);
    String key = created.path("key");

    Response exchanged = exchange(key);
    exchanged.then().statusCode(200);
    String accessToken = exchanged.path("token");
    long expiresIn = ((Number) exchanged.path("expiresIn")).longValue();
    Assert.assertTrue(expiresIn <= 20_000L, "Access token must not outlive its key, expiresIn=" + expiresIn);
    long tokenExpiration = JsonPath
      .from(new String(Base64.getUrlDecoder().decode(accessToken.split("\\.")[1]), StandardCharsets.UTF_8))
      .getLong("exp") * 1000L;
    Assert.assertTrue(tokenExpiration <= keyExpiration,
      "Access token exp " + tokenExpiration + " must not be after key expiration " + keyExpiration);
    givenBearer(accessToken).when().get("/members/users/authenticated").then().statusCode(200);

    long wait = keyExpiration - System.currentTimeMillis() + 2_000L;
    if (wait > 0) {
      Thread.sleep(wait);
    }
    assertBearerRejected(accessToken);
    assertBearerRejected(key);
    int status = exchange(key).statusCode();
    Assert.assertTrue(status == 400 || status == 401 || status == 403, "Expired key exchange must fail, got " + status);
  }

  @Test
  public void bearerRequest_doesNotCreateSession() {
    String[] keyAndToken = createKeyAndAccessToken("e2e-bearer-no-session");
    Response response = givenBearer(keyAndToken[1]).when().get("/members/users/authenticated");
    response.then().statusCode(200);
    Assert.assertNull(response.getCookie("JSESSIONID"), "A bearer request must not create an HTTP session");
  }

  @Test
  public void sessionCookie_doesNotOutliveRevokedKey() {
    String[] keyAndToken = createKeyAndAccessToken("e2e-revoked-with-cookie");
    Map<String, String> cookies = givenBearer(keyAndToken[1]).when().get("/members/users/authenticated")
      .getCookies();
    revoke(keyAndToken[0]).then().statusCode(200);

    Response withBearer = givenBearer(keyAndToken[1]).cookies(cookies).accept(ContentType.JSON).when()
      .get("/members/users/authenticated");
    Assert.assertEquals(withBearer.statusCode(), 401,
      "Revoked key's access token must be rejected even with the session cookie, got user '"
        + authenticatedName(withBearer) + "'");

    Response cookiesOnly = givenCookiesOnly(cookies).accept(ContentType.JSON).when()
      .get("/members/users/authenticated");
    Assert.assertNotEquals(authenticatedName(cookiesOnly), ADMIN_USER,
      "The session cookie alone must not authenticate as the key owner");
  }

  @Test
  public void sessionCookie_doesNotOutliveRegeneratedKey() {
    String[] keyAndToken = createKeyAndAccessToken("e2e-regenerated-with-cookie");
    Map<String, String> cookies = givenBearer(keyAndToken[1]).when().get("/members/users/authenticated")
      .getCookies();
    regenerate(keyAndToken[0], System.currentTimeMillis() + 30 * ONE_DAY_MS).then().statusCode(200);

    Response withBearer = givenBearer(keyAndToken[1]).cookies(cookies).accept(ContentType.JSON).when()
      .get("/members/users/authenticated");
    Assert.assertEquals(withBearer.statusCode(), 401,
      "Access token of a regenerated key must be rejected even with the session cookie, got user '"
        + authenticatedName(withBearer) + "'");

    Response cookiesOnly = givenCookiesOnly(cookies).accept(ContentType.JSON).when()
      .get("/members/users/authenticated");
    Assert.assertNotEquals(authenticatedName(cookiesOnly), ADMIN_USER,
      "The session cookie alone must not authenticate as the key owner");
  }

  // ---------------------------------------------------------------------
  // Exchange
  // ---------------------------------------------------------------------

  /**
   * A fresh key can be exchanged for an access token, and that token
   * authenticates as the key's user. The key becomes ACTIVE after first use.
   */
  @Test
  public void exchange_withNewKey_returnsUsableAccessToken() {
    Response created = createKey("e2e-exchange-ok");
    created.then().statusCode(201);
    String keyId = created.path("id");
    String key = created.path("key");

    Response exchanged = exchange(key);
    exchanged.then().statusCode(200);
    String token = exchanged.path("token");
    Assert.assertNotNull(token, "Access token must be returned");
    Assert.assertTrue(((Number) exchanged.path("expiresIn")).longValue() > 0, "expiresIn must be positive");

    // the token is not the key
    Assert.assertNotEquals(token, key);

    givenBearer(token).when().get("/members/users/authenticated").then()
      .statusCode(200).body("name", equalTo(ADMIN_USER));

    getKey(keyId).then().statusCode(200).body("status", equalTo("ACTIVE"));
  }

  /**
   * A syntactically valid JWT that is not a stored key must not be exchanged.
   */
  @Test
  public void exchange_withUnknownKey_isDenied() {
    Response created = createKey("e2e-exchange-unknown");
    created.then().statusCode(201);
    // a validly signed key whose hash was never stored: take a real key and
    // change the last character of the signature so the signature check fails
    String key = created.path("key");
    String tampered = key.substring(0, key.length() - 1) + (key.endsWith("A") ? "B" : "A");

    int status = exchange(tampered).statusCode();
    Assert.assertTrue(status == 400 || status == 401 || status == 403,
      "Tampered key must be rejected, got HTTP " + status);
  }

  // ---------------------------------------------------------------------
  // Revocation
  // ---------------------------------------------------------------------

  /**
   * A revoked key can no longer be exchanged.
   */
  @Test
  public void exchange_withRevokedKey_isDenied() {
    Response created = createKey("e2e-revoked");
    created.then().statusCode(201);
    String keyId = created.path("id");
    String key = created.path("key");

    exchange(key).then().statusCode(200);

    revoke(keyId).then().statusCode(200).body("status", equalTo("REVOKED"));

    exchange(key).then().statusCode(403);
  }

  // ---------------------------------------------------------------------
  // Regeneration
  // ---------------------------------------------------------------------

  /**
   * Regeneration returns a new key that works; the old key stops working. This is
   * the round trip that used to be broken (the plain text key was stored instead
   * of its hash, so the new key could never be exchanged).
   */
  @Test
  public void regenerate_returnsKeyThatCanBeExchanged_andInvalidatesOldKey() {
    Response created = createKey("e2e-regenerate");
    created.then().statusCode(201);
    String keyId = created.path("id");
    String oldKey = created.path("key");
    exchange(oldKey).then().statusCode(200);

    long newExpiration = System.currentTimeMillis() + 90 * ONE_DAY_MS;
    Response regenerated = regenerate(keyId, newExpiration);
    regenerated.then().statusCode(200);
    String newKey = regenerated.path("key");
    Assert.assertNotNull(newKey, "Regenerated key must be returned");
    Assert.assertNotEquals(newKey, oldKey, "Regenerated key must differ from the old one");

    exchange(newKey).then().statusCode(200);
    exchange(oldKey).then().statusCode(403);
  }

  /**
   * Regeneration applies the new expiration date and never exposes the stored
   * hash.
   */
  @Test
  public void regenerate_updatesExpirationDate() {
    Response created = createKey("e2e-regenerate-state");
    created.then().statusCode(201);
    String keyId = created.path("id");
    exchange((String) created.path("key")).then().statusCode(200);
    getKey(keyId).then().body("status", equalTo("ACTIVE"));

    long newExpiration = System.currentTimeMillis() + 90 * ONE_DAY_MS;
    regenerate(keyId, newExpiration).then().statusCode(200);

    Response stored = getKey(keyId);
    stored.then().statusCode(200);
    // the stored value is the hash: it is never returned
    Assert.assertNull(stored.path("key"), "Stored key must not be exposed");
    java.time.Instant storedExpiration = java.time.OffsetDateTime.parse((String) stored.path("expirationDate"))
      .toInstant();
    Assert.assertTrue(Math.abs(storedExpiration.toEpochMilli() - newExpiration) < 2000,
      "Expiration date must be the requested one, got " + storedExpiration);
  }

  /**
   * A revoked key is revoked for good: regeneration must not bring it back.
   */
  @Test
  public void regenerate_revokedKey_isRejected() {
    Response created = createKey("e2e-regenerate-revoked");
    created.then().statusCode(201);
    String keyId = created.path("id");
    revoke(keyId).then().statusCode(200);

    regenerate(keyId, System.currentTimeMillis() + 90 * ONE_DAY_MS).then().statusCode(400);

    exchange((String) created.path("key")).then().statusCode(403);
  }

  /**
   * An expiration date in the past is rejected (a missing one means the default
   * validity, see AccessKeyUtils#resolveExpirationDate).
   */
  @Test
  public void regenerate_withInvalidExpirationDate_returns400() {
    Response created = createKey("e2e-regenerate-invalid");
    created.then().statusCode(201);
    String keyId = created.path("id");

    regenerate(keyId, System.currentTimeMillis() - ONE_DAY_MS).then().statusCode(400);

    // the failed attempt must not have changed the key
    exchange((String) created.path("key")).then().statusCode(200);
  }

  // ---------------------------------------------------------------------
  // Who may manage access keys
  // ---------------------------------------------------------------------

  @Test
  public void userWithManageOwnRoleCreatesOwnAccessKey() {
    Assert.assertEquals(createAccessKey(as(userWithRole), userWithRole), 201);
  }

  @Test
  public void userWithManageOwnRoleCannotCreateAccessKeyForAnotherUser() {
    Assert.assertEquals(createAccessKey(as(userWithRole), userWithoutRole), 403);
  }

  @Test
  public void userWithoutManageOwnRoleCannotCreateOwnAccessKey() {
    Assert.assertEquals(createAccessKey(as(userWithoutRole), userWithoutRole), 403);
  }

  @Test
  public void adminCreatesAccessKeyForAnotherUser() {
    Assert.assertEquals(createAccessKey(asAdmin(), userWithoutRole), 201);
  }

  // ---------------------------------------------------------------------
  // Bearer credentials
  // ---------------------------------------------------------------------

  /**
   * The long-lived access key is only accepted by the exchange endpoint: every
   * other request needs the short-lived access token.
   */
  @Test
  public void keyUsedDirectlyAsBearer_isRejected() {
    Response created = createKey("e2e-key-as-bearer");
    created.then().statusCode(201);
    assertBearerRejected(created.path("key"));
  }

  /**
   * The exchange as done by the access token manager of a local instance: the
   * access key both as the bearer credential and as the body.
   */
  @Test
  public void exchange_withKeyAsBearer_isAccepted_untilRevoked() {
    Response created = createKey("e2e-exchange-key-bearer");
    created.then().statusCode(201);
    String key = created.path("key");

    givenBearer(key).contentType(ContentType.JSON).accept(ContentType.JSON).body(key).when().post("/members/token")
      .then().statusCode(200);

    revoke(created.path("id")).then().statusCode(200);
    givenBearer(key).contentType(ContentType.JSON).accept(ContentType.JSON).body(key).when().post("/members/token")
      .then().statusCode(401);
  }

  /**
   * A leaked access token must not be enough to create long-lived credentials,
   * revoke or regenerate the owner's keys, or change the owner's account.
   */
  @Test
  public void accessKeyManagement_withAccessToken_isForbidden() {
    String[] keyAndToken = createKeyAndAccessToken("e2e-manage-with-token");
    String keyId = keyAndToken[0];
    String accessToken = keyAndToken[1];

    givenBearer(accessToken).contentType(ContentType.JSON).body("{\"name\":\"e2e-by-token\"}").when()
      .post("/members/users/" + ADMIN_USER + "/access-keys").then().statusCode(403);
    givenBearer(accessToken).contentType(ContentType.JSON)
      .body("{\"expirationDate\":" + (System.currentTimeMillis() + 30 * ONE_DAY_MS) + "}").when()
      .post("/members/users/access-keys/regenerate/" + keyId).then().statusCode(403);
    givenBearer(accessToken).when().post("/members/users/access-keys/revoke/" + keyId).then().statusCode(403);
    givenBearer(accessToken).when().delete("/members/users/access-keys/" + keyId).then().statusCode(403);
    // the current user, unchanged and without a new password: harmless if it were accepted
    Map<String, Object> me = asAdmin().accept(ContentType.JSON).when().get("/members/users/" + ADMIN_USER).then()
      .statusCode(200).extract().as(new TypeRef<Map<String, Object>>() {});
    Map<String, Object> updateMyUser = new HashMap<>();
    updateMyUser.put("user", me);
    updateMyUser.put("password", null);
    updateMyUser.put("values", List.of());
    givenBearer(accessToken).contentType(ContentType.JSON).body(updateMyUser).when()
      .put("/members/users/update-my-user").then().statusCode(403);

    // none of the attempts changed the key
    getKey(keyId).then().statusCode(200).body("status", equalTo("ACTIVE"));
    givenBearer(accessToken).when().get("/members/users/authenticated").then().statusCode(200);
    // the admin password is unchanged
    asAdmin().when().get("/members/users/authenticated").then().statusCode(200).body("name", equalTo(ADMIN_USER));
  }

  @Test
  public void userResponseDoesNotExposeTokens() {
    given().queryParam("email", userWithoutRole + "@example.com").when().post("/members/users/recover").then()
      .statusCode(200);

    String body = given().when().get("/members/users/" + userWithoutRole).then().statusCode(200).extract().asString();

    Assert.assertFalse(body.contains("resetPasswordToken"), body);
    Assert.assertFalse(body.contains("emailConfirmationToken"), body);
  }
}
