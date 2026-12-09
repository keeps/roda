/**
 * The contents of this file are subject to the license and copyright
 * detailed in the LICENSE file at the root of the source
 * tree and available online at
 *
 * https://github.com/keeps/roda
 */
package org.roda.core.transactions;

import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import org.mockito.Mockito;
import org.roda.core.config.ConfigurationManager;
import org.roda.core.data.common.RodaConstants;
import org.roda.core.data.exceptions.RODAException;
import org.roda.core.storage.fs.FSUtils;
import org.roda.core.storage.fs.FileStorageService;
import org.roda.core.transaction.RODATransactionManager;
import org.roda.core.transaction.TransactionContextFactory;
import org.roda.core.transaction.TransactionLogService;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

@Test(groups = {RodaConstants.TEST_GROUP_ALL, RodaConstants.TEST_GROUP_DEV, RodaConstants.TEST_GROUP_TRAVIS})
public class RODATransactionManagerCleanupTest {
  private Path originalStagingStoragePath;
  private Path stagingStoragePath;
  private TransactionLogService transactionLogService;
  private RODATransactionManager transactionManager;

  @BeforeMethod
  public void setUp() throws IOException {
    ConfigurationManager configurationManager = ConfigurationManager.getInstance();
    originalStagingStoragePath = configurationManager.getStagingStoragePath();
    stagingStoragePath = Files.createTempDirectory("staging-storage");
    configurationManager.setStagingStoragePath(stagingStoragePath);

    transactionLogService = Mockito.mock(TransactionLogService.class);
    transactionManager = new RODATransactionManager(transactionLogService,
      Mockito.mock(TransactionContextFactory.class));
  }

  @AfterMethod(alwaysRun = true)
  public void tearDown() {
    ConfigurationManager.getInstance().setStagingStoragePath(originalStagingStoragePath);
    FSUtils.deletePathQuietly(stagingStoragePath);
  }

  @Test
  public void testCleanCommittedTransactionRemovesItsStagingFolders() throws RODAException, IOException {
    UUID transactionId = UUID.randomUUID();
    UUID otherTransactionId = UUID.randomUUID();
    String id = transactionId.toString();

    Path transactionPath = createFile(stagingStoragePath.resolve(id).resolve("aip").resolve("file.txt"));
    Path historyPath = createFile(
      stagingStoragePath.resolve(id + FileStorageService.HISTORY_SUFFIX).resolve("data").resolve("file.txt"));
    Path trashPath = createFile(
      stagingStoragePath.resolve(RodaConstants.TRASH_CONTAINER).resolve(id).resolve("aip").resolve("file.txt"));
    Path otherTransactionPath = createFile(
      stagingStoragePath.resolve(otherTransactionId.toString()).resolve("aip").resolve("file.txt"));
    Path otherTrashPath = createFile(stagingStoragePath.resolve(RodaConstants.TRASH_CONTAINER)
      .resolve(otherTransactionId.toString()).resolve("file.txt"));

    transactionManager.cleanCommittedTransactions(transactionId);

    assertFalse(Files.exists(stagingStoragePath.resolve(id)), transactionPath.toString());
    assertFalse(Files.exists(stagingStoragePath.resolve(id + FileStorageService.HISTORY_SUFFIX)),
      historyPath.toString());
    assertFalse(Files.exists(stagingStoragePath.resolve(RodaConstants.TRASH_CONTAINER).resolve(id)),
      trashPath.toString());
    assertTrue(Files.exists(otherTransactionPath));
    assertTrue(Files.exists(otherTrashPath));
    Mockito.verify(transactionLogService).cleanUp(transactionId);
  }

  @Test
  public void testCleanCommittedTransactionWithoutStagingFolders() throws RODAException {
    UUID transactionId = UUID.randomUUID();

    transactionManager.cleanCommittedTransactions(transactionId);

    Mockito.verify(transactionLogService).cleanUp(transactionId);
  }

  private Path createFile(Path file) throws IOException {
    Files.createDirectories(file.getParent());
    return Files.createFile(file);
  }
}
