/**
 * The contents of this file are subject to the license and copyright
 * detailed in the LICENSE file at the root of the source
 * tree and available online at
 *
 * https://github.com/keeps/roda
 */
package org.roda.tests.api.members;

import static io.restassured.RestAssured.given;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.UUID;

import org.roda.tests.api.AbstractApiTest;
import org.testng.Assert;
import org.testng.annotations.AfterClass;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

import io.restassured.RestAssured;
import io.restassured.config.HeaderConfig;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;

@Test(groups = {"e2e", "members"})
public class AccessKeyApiTest extends AbstractApiTest {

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
    String credentials = Base64.getEncoder().encodeToString((name + ":" + PASSWORD).getBytes(StandardCharsets.UTF_8));
    return given()
      .config(RestAssured.config().headerConfig(HeaderConfig.headerConfig().overwriteHeadersWithName("Authorization")))
      .header("Authorization", "Basic " + credentials);
  }

  private static int createAccessKey(RequestSpecification requester, String owner) {
    return requester.contentType(ContentType.JSON).body("{\"name\":\"e2e\"}").when()
      .post("/members/users/" + owner + "/access-keys").then().extract().statusCode();
  }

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
    Assert.assertEquals(createAccessKey(given(), userWithoutRole), 201);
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
