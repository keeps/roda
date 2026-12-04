/**
 * The contents of this file are subject to the license and copyright
 * detailed in the LICENSE file at the root of the source
 * tree and available online at
 *
 * https://github.com/keeps/roda
 */
package org.roda.core.index;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.roda.core.RodaCoreFactory;
import org.roda.core.TestsHelper;
import org.roda.core.data.common.RodaConstants;
import org.roda.core.data.exceptions.RODAException;
import org.roda.core.data.v2.ip.DIP;
import org.roda.core.data.v2.ip.DIPFile;
import org.roda.core.model.ModelService;
import org.roda.core.security.LdapUtilityTestHelper;
import org.roda.core.storage.StringContentPayload;
import org.roda.core.storage.fs.FSUtils;
import org.roda.core.util.IdUtils;
import org.testng.AssertJUnit;
import org.testng.annotations.AfterClass;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

@Test(groups = {RodaConstants.TEST_GROUP_ALL, RodaConstants.TEST_GROUP_TRAVIS})
public class DIPFileIndexTest {
  private static final List<String> NESTED_PATH = Arrays.asList("a", "b");
  private static final String CONTENT = "content";

  private static Path basePath;
  private static ModelService model;
  private static IndexService index;
  private static LdapUtilityTestHelper ldapUtilityTestHelper;

  @BeforeClass
  public static void setUp() throws Exception {
    basePath = TestsHelper.createBaseTempDir(DIPFileIndexTest.class, true);
    ldapUtilityTestHelper = new LdapUtilityTestHelper();

    boolean deploySolr = true;
    boolean deployLdap = true;
    boolean deployFolderMonitor = false;
    boolean deployOrchestrator = false;
    boolean deployPluginManager = false;
    boolean deployDefaultResources = false;
    RodaCoreFactory.instantiateTest(deploySolr, deployLdap, deployFolderMonitor, deployOrchestrator,
      deployPluginManager, deployDefaultResources, false, ldapUtilityTestHelper.getLdapUtility());

    model = RodaCoreFactory.getModelService();
    index = RodaCoreFactory.getIndexService();
  }

  @AfterClass
  public static void tearDown() throws Exception {
    IndexTestUtils.resetIndex();
    ldapUtilityTestHelper.shutdown();
    RodaCoreFactory.shutdown();
    FSUtils.deletePath(basePath);
  }

  @Test
  public void testCreateDIPFileIndexesAncestorFolders() throws RODAException {
    DIP dip = createDIP();

    model.createDIPFile(dip.getId(), NESTED_PATH, "file.txt", CONTENT.length(), new StringContentPayload(CONTENT),
      true);
    index.commit(DIPFile.class);

    assertNestedFileIndexed(dip.getId(), "file.txt");
  }

  @Test
  public void testUpdateDIPFileIndexesAncestorFolders() throws RODAException {
    DIP dip = createDIP();

    model.createDIPFile(dip.getId(), NESTED_PATH, "file.txt", CONTENT.length(), new StringContentPayload(CONTENT),
      false);
    model.updateDIPFile(dip.getId(), NESTED_PATH, "file.txt", "file2.txt", CONTENT.length(),
      new StringContentPayload(CONTENT), false, true);
    index.commit(DIPFile.class);

    assertNestedFileIndexed(dip.getId(), "file2.txt");
  }

  private DIP createDIP() throws RODAException {
    DIP dip = new DIP();
    dip.setId(IdUtils.createUUID());
    dip.setTitle("DIP");
    dip.setType(RodaConstants.DIP_TYPE_CONVERSION);
    return model.createDIP(dip, true);
  }

  private void assertNestedFileIndexed(String dipId, String fileId) throws RODAException {
    DIPFile folderA = assertIndexed(dipId, Collections.emptyList(), "a", true);
    DIPFile folderB = assertIndexed(dipId, List.of("a"), "b", true);
    DIPFile file = assertIndexed(dipId, NESTED_PATH, fileId, false);
    AssertJUnit.assertEquals(List.of(folderA.getUUID(), folderB.getUUID()), file.getAncestorsUUIDs());
  }

  private DIPFile assertIndexed(String dipId, List<String> path, String id, boolean isDirectory) throws RODAException {
    DIPFile file = index.retrieve(DIPFile.class, IdUtils.getDIPFileId(dipId, path, id), new ArrayList<>());
    AssertJUnit.assertEquals(id, file.getId());
    AssertJUnit.assertEquals(isDirectory, file.isDirectory());
    return file;
  }
}
