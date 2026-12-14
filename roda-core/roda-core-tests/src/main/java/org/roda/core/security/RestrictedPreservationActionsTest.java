/**
 * The contents of this file are subject to the license and copyright
 * detailed in the LICENSE file at the root of the source
 * tree and available online at
 *
 * https://github.com/keeps/roda
 */
package org.roda.core.security;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import java.io.InputStream;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.apache.commons.configuration2.CompositeConfiguration;
import org.apache.commons.configuration2.PropertiesConfiguration;
import org.apache.commons.configuration2.io.FileHandler;
import org.apache.commons.lang3.StringUtils;
import org.mockito.MockedStatic;
import org.mockito.invocation.InvocationOnMock;
import org.roda.core.RodaCoreFactory;
import org.roda.core.data.common.RodaConstants;
import org.roda.core.data.v2.IsRODAObject;
import org.roda.core.data.v2.disposal.rule.DisposalRule;
import org.roda.core.data.v2.ip.AIP;
import org.roda.core.data.v2.ip.DIP;
import org.roda.core.data.v2.ip.Permissions;
import org.roda.core.data.v2.ip.Permissions.PermissionType;
import org.roda.core.data.v2.notifications.Notification;
import org.roda.core.data.v2.user.User;
import org.roda.core.entity.transaction.OperationType;
import org.roda.core.model.LiteRODAObjectFactory;
import org.roda.core.model.ModelService;
import org.roda.core.plugins.orchestrate.JobsHelper;
import org.roda.core.transaction.TransactionPermissionGuard;
import org.testng.Assert;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;


@Test(groups = {RodaConstants.TEST_GROUP_ALL, RodaConstants.TEST_GROUP_DEV, RodaConstants.TEST_GROUP_TRAVIS})
public class RestrictedPreservationActionsTest {
  private static final String PREMIS_SKELETON = "org.roda.core.plugins.base.characterization.PremisSkeletonPlugin";
  private static final String ANTIVIRUS = "org.roda.core.plugins.base.antivirus.AntivirusPlugin";
  private static final List<String> DEFAULT_CONFIGURATIONS = List.of("config/roda-core.properties",
    "config/roda-roles.properties", "config/roda-permissions.properties");

  private MockedStatic<RodaCoreFactory> rodaCoreFactory;
  private ModelService model;

  @BeforeMethod
  public void setUp() throws Exception {
    CompositeConfiguration configuration = new CompositeConfiguration();
    for (String file : DEFAULT_CONFIGURATIONS) {
      PropertiesConfiguration properties = new PropertiesConfiguration();
      try (InputStream stream = getClass().getClassLoader().getResourceAsStream(file)) {
        new FileHandler(properties).load(stream);
      }
      configuration.addConfiguration(properties);
    }

    rodaCoreFactory = mockStatic(RodaCoreFactory.class);
    rodaCoreFactory.when(() -> RodaCoreFactory.getRodaConfigurationAsList(any(String[].class)))
      .thenAnswer(invocation -> Arrays.stream(configuration.getStringArray(key(invocation)))
        .filter(StringUtils::isNotBlank).collect(Collectors.toList()));
    rodaCoreFactory.when(() -> RodaCoreFactory.getRodaConfigurationAsString(any(String[].class)))
      .thenAnswer(invocation -> configuration.getString(key(invocation)));

    model = mock(ModelService.class);
  }

  @AfterMethod
  public void tearDown() {
    rodaCoreFactory.close();
  }

  private static String key(InvocationOnMock invocation) {
    return Arrays.stream(invocation.getArguments()).map(String.class::cast).collect(Collectors.joining("."));
  }

  private static User user(String name, String... roles) {
    User user = new User(name);
    user.setAllRoles(Set.of(roles));
    return user;
  }

  private static String lite(Class<? extends IsRODAObject> objectClass, String id) {
    return LiteRODAObjectFactory.get(objectClass, id).orElseThrow().getInfo();
  }

  @Test
  public void testOnlyUsersWithActionsAndNoJobManageAreRestricted() {
    Assert.assertFalse(JobsHelper.isRestricted(user(RodaConstants.ADMIN, "job.create.file_information")));
    Assert.assertFalse(JobsHelper.isRestricted(user("manager", "job.manage", "job.create.file_information")));
    Assert.assertFalse(JobsHelper.isRestricted(user("reader", "job.read")));
    Assert.assertTrue(JobsHelper.isRestricted(user("joana", "job.read", "job.create.file_information")));
  }

  @Test
  public void testAliasesMapToTheirPluginsAndPermissions() {
    Assert.assertEquals(JobsHelper.aliasOf(PREMIS_SKELETON), "file_information");
    Assert.assertEquals(JobsHelper.pluginOf("virus_check"), ANTIVIRUS);
    Assert.assertEquals(JobsHelper.roleOf("format_identification"), "job.create.format_identification");
    Assert.assertEquals(JobsHelper.requiredPermission("fixity_check"), PermissionType.UPDATE);
    Assert.assertNull(JobsHelper.aliasOf("org.roda.core.plugins.base.maintenance.reindex.ReindexAIPPlugin"));
    Assert.assertNull(JobsHelper.aliasOf(null));
    Assert.assertNull(JobsHelper.requiredPermission("not_an_action"));
  }

  @Test
  public void testGuardAllowsWritesOnlyOnAIPsWithUpdate() throws Exception {
    User joana = user("joana", "job.read", "job.create.file_information");
    Permissions permissions = new Permissions();
    permissions.setUserPermissions(joana.getName(), EnumSet.of(PermissionType.READ, PermissionType.UPDATE));
    AIP allowed = new AIP();
    allowed.setId("aip-allowed");
    allowed.setPermissions(permissions);
    AIP denied = new AIP();
    denied.setId("aip-denied");
    denied.setPermissions(new Permissions());
    when(model.retrieveAIP(allowed.getId())).thenReturn(allowed);
    when(model.retrieveAIP(denied.getId())).thenReturn(denied);

    TransactionPermissionGuard guard = new TransactionPermissionGuard(joana, model);
    guard.checkWrite(lite(AIP.class, allowed.getId()), OperationType.UPDATE);
    Assert.assertThrows(IllegalStateException.class,
      () -> guard.checkWrite(lite(AIP.class, denied.getId()), OperationType.UPDATE));
  }

  @Test
  public void testGuardRefusesNewAIPsAndClassesOutsideTheActions() {
    TransactionPermissionGuard guard = new TransactionPermissionGuard(user("joana", "job.read"), model);
    Assert.assertThrows(IllegalStateException.class,
      () -> guard.checkWrite(lite(AIP.class, "new-aip"), OperationType.CREATE));
    Assert.assertThrows(IllegalStateException.class,
      () -> guard.checkWrite(lite(DIP.class, "dip"), OperationType.UPDATE));
    Assert.assertThrows(IllegalStateException.class,
      () -> guard.checkWrite(lite(DisposalRule.class, "rule"), OperationType.CREATE));
    Assert.assertThrows(IllegalStateException.class,
      () -> guard.checkWrite(lite(Notification.class, "notification"), OperationType.CREATE));
  }
}
